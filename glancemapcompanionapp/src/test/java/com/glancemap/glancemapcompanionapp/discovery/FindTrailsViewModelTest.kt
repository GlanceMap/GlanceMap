package com.glancemap.glancemapcompanionapp.discovery

import com.glancemap.glancemapcompanionapp.hike.PhoneHikeTripRequest
import com.glancemap.glancemapcompanionapp.routes.RouteLibraryRoute
import com.glancemap.glancemapcompanionapp.routes.RouteLibrarySummary
import com.glancemap.glancemapcompanionapp.testing.InMemorySharedPreferences
import com.glancemap.trailcore.geo.GeoPoint
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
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
import java.time.LocalDate

@OptIn(ExperimentalCoroutinesApi::class)
class FindTrailsViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val provider = FakeTrailProvider()
    private val library = mutableMapOf<String, String>()
    private val libraryChanges = MutableSharedFlow<Unit>()
    private val downloaded = MutableStateFlow(emptySet<TrailOrigin>())
    private var online = true
    private var saveFails = false
    private var saves = 0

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
            val rows = listOf("a", "b", "c").map { async { model.summaries.loadRow(testTrail(it)) } }
            val passed = launch { model.summaries.loadRow(testTrail("passed")) }
            testScheduler.advanceTimeBy(300)
            passed.cancel()
            testScheduler.advanceTimeBy(300)
            runCurrent()
            assertEquals(2, provider.details.size)

            answer.complete(Unit)
            rows.forEach { it.await() }
            model.summaries.loadRow(testTrail("far").copy(longDistance = true))
            assertEquals(setOf("a", "b", "c"), model.summaries.values.value.keys)
            assertEquals(3, provider.details.size)
            assertTrue(provider.details.all { (_, heights) -> heights })

            // Without heights to be had, going back to a row does not ask for them again.
            model.summaries.loadRow(testTrail("a"))
            assertEquals(3, provider.details.size)
        }

    @Test
    fun aLoopFilterOnlyReadsTheTrailsTheSearchLeftOpen() =
        runTest(dispatcher) {
            val here = GeoPoint(46.0, 7.0)
            val loop = found("loop", 7.0).copy(ends = TrailEnds(here, here, isLoop = true))
            val oneWay = found("one way", 7.01).copy(ends = TrailEnds(here, GeoPoint(46.1, 7.0), isLoop = false))
            provider.found = listOf(loop, oneWay, found("cut", 7.02))
            provider.onDetail = { it.copy(geometry = flatLine(null), geometryComplete = true, hasGaps = true) }
            val model = viewModel()
            model.showArea(view(7.0))
            model.filtering.change(TrailFilters(loop = true))
            runCurrent()

            assertEquals(listOf("cut" to false), provider.details)
            val shown = model.filtering.shown.value
            assertEquals(listOf("loop"), shown.matching.map { it.trail.id })
            // In pieces, so nobody can tell: it is shown apart, not dropped.
            assertEquals(listOf("cut"), shown.unknown.map { it.trail.id })
            // What was read still says where it starts, for its sign on the map.
            assertEquals(
                listOf("loop", "cut"),
                model.onMap.state.value.trails
                    .filter { it.ends != null }
                    .map { it.trail.id },
            )
        }

    @Test
    fun aSourceSwitchedOffIsNoLongerAskedAndTheChoiceStays() =
        runTest(dispatcher) {
            provider.found = listOf(found("a", 7.0))
            val model = viewModel()
            model.showArea(view(7.0))
            runCurrent()
            val both = setOf(TrailOrigin.OPEN_STREET_MAP, TrailOrigin.SWITZERLAND)
            assertEquals(both, model.results.value.origins)
            assertEquals(both, provider.searches.last().origins)

            model.filtering.change(TrailFilters(sourcesOff = setOf(TrailOrigin.OPEN_STREET_MAP)))
            runCurrent()
            assertEquals(2, provider.searches.size)
            assertEquals(setOf(TrailOrigin.SWITZERLAND), provider.searches.last().origins)
            assertEquals(both, model.results.value.origins)

            // Outside Switzerland only the other one has trails.
            model.showArea(TrailMapView(GeoPoint(47.27, 11.39), 5000.0))
            runCurrent()
            assertEquals(setOf(TrailOrigin.OPEN_STREET_MAP), provider.searches.last().origins)
            assertEquals(setOf(TrailOrigin.OPEN_STREET_MAP), model.results.value.origins)
        }

    @Test
    fun aSourceThatFailedIsLeftAloneUntilTheHikerRetries() =
        runTest(dispatcher) {
            provider.found = listOf(found("a", 7.0))
            provider.failed = setOf(TrailOrigin.SWITZERLAND)
            val model = viewModel()
            model.showArea(view(7.0))
            runCurrent()
            assertEquals(listOf("a"), model.listed())
            assertEquals(setOf(TrailOrigin.SWITZERLAND), model.results.value.failed)

            provider.failed = emptySet()
            model.showArea(view(7.3))
            runCurrent()
            assertEquals(setOf(TrailOrigin.OPEN_STREET_MAP), provider.searches.last().origins)
            assertEquals(setOf(TrailOrigin.SWITZERLAND), model.results.value.failed)

            model.retry()
            runCurrent()
            assertTrue(TrailOrigin.SWITZERLAND in provider.searches.last().origins)
            assertTrue(
                model.results.value.failed
                    .isEmpty(),
            )
        }

    @Test
    fun whenTheOnlySourceLeftFailsTheFiltersStayInReach() =
        runTest(dispatcher) {
            val model = viewModel()
            model.filtering.change(TrailFilters(sourcesOff = setOf(TrailOrigin.OPEN_STREET_MAP)))
            provider.onDiscover = { throw IOException("fixture") }
            model.showArea(view(7.0))
            runCurrent()
            assertNull(model.results.value.problem)
            assertEquals(setOf(TrailOrigin.SWITZERLAND), model.results.value.failed)
            val asked = provider.searches.size
            model.showArea(view(7.3))
            runCurrent()
            assertEquals(asked, provider.searches.size)
        }

    @Test
    fun aSourceToDownloadIsOfferedFirstAndAskedOnceItIsThere() =
        runTest(dispatcher) {
            val model = viewModel()
            model.showArea(MUNICH)
            runCurrent()
            assertEquals(setOf(TrailOrigin.BAVARIA), model.results.value.offers)
            assertEquals(setOf(TrailOrigin.OPEN_STREET_MAP), model.results.value.origins)
            assertEquals(setOf(TrailOrigin.OPEN_STREET_MAP), provider.searches.last().origins)

            downloaded.value = setOf(TrailOrigin.BAVARIA)
            runCurrent()
            assertTrue(TrailOrigin.BAVARIA in provider.searches.last().origins)
            assertTrue(
                model.results.value.offers
                    .isEmpty(),
            )

            // Nowhere near Bavaria.
            model.showArea(view(7.0))
            runCurrent()
            assertFalse(TrailOrigin.BAVARIA in provider.searches.last().origins)
            assertFalse(TrailOrigin.BAVARIA in model.results.value.offers + model.results.value.origins)
        }

    @Test
    fun aDownloadThatEndsWhileThePanelIsClosedAsksNothingUntilItOpens() =
        runTest(dispatcher) {
            val model = viewModel()
            model.showArea(MUNICH)
            runCurrent()
            model.stopSearch()
            downloaded.value = setOf(TrailOrigin.BAVARIA)
            runCurrent()
            assertEquals(1, provider.searches.size)

            model.showArea(MUNICH)
            runCurrent()
            assertTrue(TrailOrigin.BAVARIA in provider.searches.last().origins)
        }

    @Test
    fun offlineTheDownloadedTrailsAreFoundAndTheOthersAreNamed() =
        runTest(dispatcher) {
            online = false
            downloaded.value = setOf(TrailOrigin.BAVARIA)
            val here = listOf(MUNICH.center, GeoPoint(48.15, 11.58))
            provider.found = listOf(FoundTrail(testTrail("a"), listOf(here)))
            val model = viewModel()
            model.showArea(MUNICH)
            runCurrent()
            assertEquals(setOf(TrailOrigin.BAVARIA), provider.searches.single().origins)
            assertEquals(listOf("a"), model.listed())
            assertEquals(setOf(TrailOrigin.OPEN_STREET_MAP), model.results.value.failed)

            val trail = testTrail("a")
            model.openTrail(trail.copy(source = trail.source.copy(origin = TrailOrigin.BAVARIA)), null)
            runCurrent()
            assertNull(model.open.value?.problem)
        }

    @Test
    fun pickedTrailsStayUntilTheHikerGoesBackOrTheyLeaveTheList() =
        runTest(dispatcher) {
            provider.found = listOf(found("a", 7.0), found("b", 7.0), found("c", 7.01))
            val model = viewModel()
            model.showArea(view(7.0))
            runCurrent()

            fun picked() =
                model.onMap.state.value.picked
                    .map { it.trail.id }
            model.onMap.pick(
                model.onMap.state.value.trails
                    .take(2),
            )
            runCurrent()
            assertEquals(listOf("a", "b"), picked())
            assertTrue(model.onMap.leavePick())
            runCurrent()
            assertTrue(picked().isEmpty())
            assertFalse(model.onMap.leavePick())

            model.onMap.pick(
                model.onMap.state.value.trails
                    .take(1),
            )
            runCurrent()
            provider.found = listOf(found("far", 7.5))
            model.showArea(view(7.5))
            runCurrent()
            provider.found = listOf(found("a", 7.0))
            model.showArea(view(7.0))
            runCurrent()
            assertTrue(picked().isEmpty())
        }

    @Test
    fun aSavedTrailIsKnownUntilItLeavesTheLibrary() =
        runTest(dispatcher) {
            val model = viewModel()
            model.openTrail(testTrail("a"), 10.0)
            runCurrent()
            model.library.save()
            model.library.save()
            runCurrent()
            assertEquals(mapOf("a" to "route-a"), model.library.saved.value)
            assertFalse(model.open.value!!.saving)

            library.clear()
            libraryChanges.emit(Unit)
            runCurrent()
            assertTrue(
                model.library.saved.value
                    .isEmpty(),
            )
        }

    @Test
    fun aFailedSaveCanBeTriedAgain() =
        runTest(dispatcher) {
            saveFails = true
            val model = viewModel()
            model.openTrail(testTrail("a"), null)
            runCurrent()
            model.library.save()
            runCurrent()
            assertTrue(model.open.value!!.saveFailed)

            saveFails = false
            model.library.save()
            runCurrent()
            assertFalse(model.open.value!!.saveFailed)
            assertEquals(setOf("a"), model.library.saved.value.keys)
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

    @Test
    fun aFilterReadsEachListedTrailOnceAndOnlyAsFarAsItNeeds() =
        runTest(dispatcher) {
            provider.found = listOf(found("a", 7.0), found("b", 7.01), found("c", 7.02))
            val model = viewModel()
            model.showArea(view(7.0))
            runCurrent()
            assertTrue(provider.details.isEmpty())

            // Each trail is about 1.1 km long.
            provider.onDetail = { it.copy(geometry = flatLine(null), geometryComplete = true) }
            model.filtering.change(TrailFilters(distanceMeters = TrailRange(max = 5_000.0)))
            runCurrent()
            assertEquals(listOf("a" to false, "b" to false, "c" to false), provider.details)
            assertEquals(listOf("a", "b", "c"), model.shownTrails())

            // Too short for this one, so their heights are not worth asking for.
            model.filtering.change(
                TrailFilters(distanceMeters = TrailRange(min = 5_000.0), seconds = TrailRange(max = 3_600.0)),
            )
            runCurrent()
            assertTrue(model.shownTrails().isEmpty())
            assertEquals(3, provider.details.size)

            provider.onDetail = { it.copy(geometry = flatLine(500.0), geometryComplete = true) }
            model.filtering.change(TrailFilters(seconds = TrailRange(max = 3_600.0)))
            runCurrent()
            assertEquals(listOf("a", "b", "c"), model.shownTrails())
            assertEquals(listOf("a" to true, "b" to true, "c" to true), provider.details.drop(3))
        }

    @Test
    fun aTrailThatCannotBeReadIsKeptApartAndAskedAgainOnlyLater() =
        runTest(dispatcher) {
            provider.found = listOf(found("a", 7.0))
            provider.onDetail = { throw IOException("fixture") }
            val model = viewModel()
            model.filtering.change(TrailFilters(distanceMeters = TrailRange(max = 5_000.0)))
            model.showArea(view(7.0))
            runCurrent()
            val shown = model.filtering.shown.value
            assertEquals(0, shown.pending)
            assertEquals(listOf("a"), shown.unknown.map { it.trail.id })
            assertEquals(1, provider.details.size)

            provider.onDetail = { it.copy(geometry = flatLine(500.0), geometryComplete = true) }
            model.stopSearch()
            runCurrent()
            assertEquals(1, provider.details.size)
            model.showArea(view(7.0))
            runCurrent()
            assertEquals(
                listOf("a"),
                model.filtering.shown.value.matching
                    .map { it.trail.id },
            )
        }

    @Test
    fun openingATrailSavesItFirstAndPlanningItKeepsTheTrip() =
        runTest(dispatcher) {
            val model = viewModel()
            model.openTrail(testTrail("a"), null)
            runCurrent()
            model.library.hike()
            runCurrent()

            val hike = model.library.hike.value!!
            assertEquals("route-a", hike.route.id)
            assertNull(hike.trip)
            assertEquals(1, saves)

            model.library.hikeOpened()
            val trip = PhoneHikeTripRequest("Lake walk", days = 3, LocalDate.of(2026, 12, 26))
            model.library.hike(trip)
            runCurrent()
            assertEquals(
                trip,
                model.library.hike.value!!
                    .trip,
            )
            assertEquals(1, saves)
        }

    @Test
    fun aTrailLeftWhileItIsSavedIsKeptButNotOpened() =
        runTest(dispatcher) {
            val model = viewModel()
            model.openTrail(testTrail("a"), null)
            runCurrent()
            model.library.hike()
            model.closeTrail()
            runCurrent()

            assertNull(model.library.hike.value)
            assertEquals(setOf("a"), model.library.saved.value.keys)
        }

    private fun FindTrailsViewModel.shownTrails() =
        filtering.shown.value.listed
            .map { it.trail.id }

    private fun FindTrailsViewModel.listed() = results.value.trails.map { it.trail.id }

    private fun view(longitude: Double) = TrailMapView(GeoPoint(46.0, longitude), 5000.0)

    /** A north-south line at [longitude]. */
    private fun found(
        id: String,
        longitude: Double,
    ) = FoundTrail(testTrail(id), listOf(listOf(GeoPoint(45.9, longitude), GeoPoint(46.1, longitude))))

    private fun libraryRoute(id: String): RouteLibraryRoute {
        val summary = RouteLibrarySummary(1_100.0, 0.0, 0.0, 900.0, 0, 1_100.0, 0.0)
        return RouteLibraryRoute(id, id, "$id.gpx", 1L, summary)
    }

    private fun TestScope.viewModel(): FindTrailsViewModel {
        val model =
            FindTrailsViewModel(
                FindTrailsDependencies(
                    repository = TrailDiscoveryRepository(provider, dispatcher),
                    isOnline = { online },
                    library =
                        TrailLibraryAccess(
                            savedRoutes = { library.toMap() },
                            changes = libraryChanges,
                            save = { trail ->
                                if (saveFails) throw IOException("fixture")
                                saves++
                                library[trail.id] = "route-${trail.id}"
                            },
                            route = { id -> libraryRoute(id).takeIf { id in library.values } },
                        ),
                    filters = TrailFilterPreferences(InMemorySharedPreferences()),
                    downloaded = downloaded,
                ),
            )
        runCurrent()
        return model
    }

    private companion object {
        val MUNICH = TrailMapView(GeoPoint(48.14, 11.58), 5000.0)
    }
}
