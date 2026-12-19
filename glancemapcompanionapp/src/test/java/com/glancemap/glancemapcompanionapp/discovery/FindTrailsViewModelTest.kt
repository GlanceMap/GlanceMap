package com.glancemap.glancemapcompanionapp.discovery

import com.glancemap.trailcore.geo.GeoPoint
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class FindTrailsViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val provider = FakeTrailProvider()
    private val library = mutableMapOf<String, String>()
    private val libraryChanges = MutableSharedFlow<Unit>()
    private var online = true
    private var saveFails = false

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun aSmallMoveSortsTheListAgainWithoutARequest() =
        runTest(dispatcher) {
            provider.found = listOf(found("west", 6.98), found("east", 7.02))
            val model = viewModel()
            model.showArea(view(longitude = 6.99))
            runCurrent()
            assertEquals(listOf("west", "east"), model.listed())

            model.showArea(view(longitude = 7.005))
            assertEquals(listOf("east", "west"), model.listed())
            assertEquals(1, provider.searches.size)

            model.showArea(view(longitude = 7.2))
            assertTrue(model.results.value.loading)
            runCurrent()
            assertEquals(2, provider.searches.size)
        }

    @Test
    fun aMoveDuringASearchKeepsItAndShowsTheLatestArea() =
        runTest(dispatcher) {
            val answer = CompletableDeferred<Unit>()
            provider.found = listOf(found("west", 6.98), found("east", 7.02))
            provider.onDiscover = { answer.await() }
            val model = viewModel()
            model.showArea(view(longitude = 6.99))
            runCurrent()
            model.showArea(view(longitude = 7.005))
            runCurrent()
            answer.complete(Unit)
            runCurrent()

            assertEquals(1, provider.searches.size)
            assertEquals(listOf("east", "west"), model.listed())
        }

    @Test
    fun zoomingInAsksAgainOnlyWhereTheAreaHadMoreTrailsThanListed() =
        runTest(dispatcher) {
            val closer = TrailMapView(GeoPoint(46.0, 7.0), 3000.0)
            provider.found = listOf(found("a", 7.0))
            val model = viewModel()
            model.showArea(view(longitude = 7.0))
            runCurrent()
            model.showArea(closer)
            runCurrent()
            assertEquals(1, provider.searches.size)

            provider.complete = false
            model.showArea(view(longitude = 7.5))
            runCurrent()
            model.showArea(closer.copy(center = GeoPoint(46.0, 7.5)))
            runCurrent()
            assertEquals(3, provider.searches.size)
        }

    @Test
    fun aFailureWaitsForTheHikerInsteadOfAskingAtEveryMove() =
        runTest(dispatcher) {
            provider.onDiscover = { throw IOException("fixture") }
            val model = viewModel()
            model.showArea(view(7.0))
            runCurrent()
            model.showArea(view(7.5))
            runCurrent()
            assertEquals(FindTrailsProblem.SERVICE, model.results.value.problem)
            assertEquals(1, provider.searches.size)

            provider.onDiscover = {}
            model.retry()
            runCurrent()
            assertNull(model.results.value.problem)
            assertEquals(
                7.5,
                provider.searches
                    .last()
                    .center.longitude,
                0.0,
            )
        }

    @Test
    fun offlineAndTooLargeAreasAskForNothing() =
        runTest(dispatcher) {
            online = false
            val model = viewModel()
            model.showArea(view(7.0))
            assertEquals(FindTrailsProblem.OFFLINE, model.results.value.problem)
            model.openTrail(testTrail("a"), null)
            assertEquals(OpenTrailProblem.OFFLINE, model.open.value?.problem)

            online = true
            model.showArea(TrailMapView(GeoPoint(46.0, 7.0), 40_000.0))
            runCurrent()
            assertTrue(model.results.value.tooLarge)
            assertTrue(provider.searches.isEmpty())

            model.showArea(view(7.0))
            runCurrent()
            assertEquals(1, provider.searches.size)
        }

    @Test
    fun rowsLoadAtMostTwoAtOnceAndSkipLongDistanceTrails() =
        runTest(dispatcher) {
            val answer = CompletableDeferred<Unit>()
            provider.onDetail = {
                answer.await()
                it.copy(geometry = flatLine(null), geometryComplete = true)
            }
            val model = viewModel()
            val rows = listOf("a", "b", "c").map { async { model.loadSummary(testTrail(it)) } }
            val passed = launch { model.loadSummary(testTrail("passed")) }
            testScheduler.advanceTimeBy(300)
            passed.cancel()
            testScheduler.advanceTimeBy(300)
            runCurrent()
            assertEquals(2, provider.details.size)

            answer.complete(Unit)
            rows.forEach { it.await() }
            model.loadSummary(testTrail("far").copy(longDistance = true))
            assertEquals(setOf("a", "b", "c"), model.summaries.value.keys)
            assertEquals(3, provider.details.size)
        }

    @Test
    fun aSavedTrailIsKnownUntilItLeavesTheLibrary() =
        runTest(dispatcher) {
            val model = viewModel()
            model.openTrail(testTrail("a"), 10.0)
            runCurrent()
            model.saveTrail()
            model.saveTrail()
            runCurrent()
            assertEquals(mapOf("a" to "route-a"), model.savedRoutes.value)
            assertFalse(model.open.value!!.saving)

            library.clear()
            libraryChanges.emit(Unit)
            runCurrent()
            assertTrue(model.savedRoutes.value.isEmpty())
        }

    @Test
    fun aFailedSaveCanBeTriedAgain() =
        runTest(dispatcher) {
            saveFails = true
            val model = viewModel()
            model.openTrail(testTrail("a"), null)
            runCurrent()
            model.saveTrail()
            runCurrent()
            assertTrue(model.open.value!!.saveFailed)

            saveFails = false
            model.saveTrail()
            runCurrent()
            assertFalse(model.open.value!!.saveFailed)
            assertEquals(setOf("a"), model.savedRoutes.value.keys)
        }

    @Test
    fun aTrailClosedWhileLoadingStaysClosedAndATooLongOneSaysSo() =
        runTest(dispatcher) {
            val model = viewModel()
            model.openTrail(testTrail("a"), null)
            model.closeTrail()
            runCurrent()
            assertNull(model.open.value)

            provider.onDetail = { throw TrailDiscoveryException(TrailDiscoveryFailure.RESPONSE_TOO_LARGE) }
            model.openTrail(testTrail("b"), null)
            runCurrent()
            assertEquals(OpenTrailProblem.TOO_LONG, model.open.value?.problem)
        }

    private fun FindTrailsViewModel.listed() = results.value.trails.map { it.trail.id }

    private fun view(longitude: Double) = TrailMapView(GeoPoint(46.0, longitude), 5000.0)

    /** A north-south line at [longitude]. */
    private fun found(
        id: String,
        longitude: Double,
    ) = FoundTrail(testTrail(id), listOf(listOf(GeoPoint(45.9, longitude), GeoPoint(46.1, longitude))))

    private fun TestScope.viewModel(): FindTrailsViewModel {
        val model =
            FindTrailsViewModel(
                FindTrailsDependencies(
                    repository = TrailDiscoveryRepository(provider, dispatcher),
                    isOnline = { online },
                    savedRoutes = { library.toMap() },
                    libraryChanges = libraryChanges,
                    save = { trail ->
                        if (saveFails) throw IOException("fixture")
                        library[trail.id] = "route-${trail.id}"
                    },
                ),
            )
        runCurrent()
        return model
    }
}
