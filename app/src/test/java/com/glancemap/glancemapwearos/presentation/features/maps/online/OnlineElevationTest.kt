package com.glancemap.glancemapwearos.presentation.features.maps.online

import com.glancemap.glancemapwearos.core.maps.DemSource
import com.glancemap.trailcore.dem.HgtResolution
import com.glancemap.trailcore.dem.MapterhornHgtPlan
import com.glancemap.trailcore.dem.mapterhornTileAt
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mapsforge.core.model.BoundingBox
import org.mapsforge.core.model.LatLong
import java.io.FileNotFoundException
import java.io.IOException
import kotlin.math.abs

@OptIn(ExperimentalCoroutinesApi::class)
class OnlineElevationTest {
    private val areas = FakeAreas()
    private val need = MutableStateFlow(ElevationNeed.VIEW)
    private val source = MutableStateFlow(DemSource.MAPSFORGE_DEM3)
    private var added = 0

    @Test
    fun theAreaAtTheCentreComesFirst() {
        assertEquals(
            listOf("N45E007", "N45E006"),
            elevationAreasInView(BoundingBox(45.8, 6.9, 45.95, 7.2), LatLong(45.9, 7.05)),
        )
        assertEquals(listOf("S01W001"), elevationAreasInView(BoundingBox(-0.6, -0.6, -0.4, -0.4), LatLong(-0.5, -0.5)))
    }

    @Test
    fun aViewOverManyAreasFetchesNothing() {
        assertEquals(emptyList<String>(), elevationAreasInView(BoundingBox(44.0, 5.0, 47.0, 9.0), LatLong(45.5, 7.0)))
    }

    @Test
    fun fetchesTheAreaInViewOnceAndReportsWhenItIsReady() =
        runTest(UnconfinedTestDispatcher()) {
            val elevation = createElevation()
            elevation.showChamonix()
            assertFalse(elevation.centerReady.value)

            advanceTimeBy(1_500)
            elevation.onViewChanged(BoundingBox(45.80, 6.80, 45.90, 6.90), LatLong(45.85, 6.85))
            advanceTimeBy(1_500)

            assertEquals(listOf("N45E006"), areas.fetched)
            assertEquals(1, added)
            assertTrue(elevation.centerReady.value)
            assertEquals(OnlineElevationStatus.Idle, elevation.status.value)
        }

    @Test
    fun fetchesNothingWhileNoFeatureNeedsIt() =
        runTest(UnconfinedTestDispatcher()) {
            need.value = ElevationNeed.NONE
            val elevation = createElevation()
            elevation.showChamonix()
            advanceTimeBy(5_000)
            assertEquals(emptyList<String>(), areas.fetched)
            assertTrue(elevation.centerReady.value)

            need.value = ElevationNeed.VIEW
            advanceTimeBy(1_500)
            assertEquals(listOf("N45E006"), areas.fetched)
        }

    @Test
    fun aFailedAreaIsTriedAgainAfterAMinute() =
        runTest(UnconfinedTestDispatcher()) {
            areas.failure = IOException("No internet")
            val elevation = createElevation()
            elevation.showChamonix()
            advanceTimeBy(30_000)
            assertEquals(OnlineElevationStatus.Failed, elevation.status.value)
            assertEquals(1, areas.fetched.size)

            areas.failure = null
            advanceTimeBy(35_000)
            assertEquals(2, areas.fetched.size)
            assertTrue(elevation.centerReady.value)
        }

    @Test
    fun anAreaOfSeaIsNotAFailure() =
        runTest(UnconfinedTestDispatcher()) {
            areas.failure = FileNotFoundException("no land")
            val elevation = createElevation()
            elevation.showChamonix()
            advanceTimeBy(120_000)

            assertEquals(1, areas.fetched.size)
            assertEquals(OnlineElevationStatus.Idle, elevation.status.value)
        }

    @Test
    fun keepsTheEdgesForTheAreasAroundAndDropsThemAfterFiveMinutes() =
        runTest(UnconfinedTestDispatcher()) {
            val elevation = createElevation()
            elevation.showChamonix()
            advanceTimeBy(1_500)
            val south = listOf("N44E005", "N44E006", "N44E007")
            val north = listOf("N46E005", "N46E006", "N46E007")
            assertEquals(south + listOf("N45E005", "N45E007") + north, areas.nextAreas)
            advanceTimeBy(4 * 60_000)
            assertEquals(0, areas.dropped)

            // The map moves on while the edges are still there, and the wait starts again.
            elevation.onViewChanged(BoundingBox(45.90, 7.10, 45.95, 7.20), LatLong(45.92, 7.15))
            advanceTimeBy(4 * 60_000)
            assertEquals(listOf("N45E006", "N45E007"), areas.fetched)
            assertEquals(0, areas.dropped)

            advanceTimeBy(2 * 60_000)
            assertEquals(1, areas.dropped)
        }

    @Test
    fun theRestOfTheViewIsAmongTheNextAreas() =
        runTest(UnconfinedTestDispatcher()) {
            // Four areas in a row: the first is not around the last.
            createElevation().onViewChanged(BoundingBox(45.1, 5.1, 45.9, 8.9), LatLong(45.5, 5.5))
            advanceTimeBy(1_500)

            assertEquals(listOf("N45E005", "N45E006", "N45E007", "N45E008"), areas.fetched)
            assertTrue(areas.nextAreas.containsAll(areas.fetched.dropLast(1)))
            assertFalse(areas.fetched.last() in areas.nextAreas)
        }

    @Test
    fun aSessionThatNeedsNoElevationRemovesWhatAnEarlierOneLeft() =
        runTest(UnconfinedTestDispatcher()) {
            need.value = ElevationNeed.NONE
            createElevation()
            advanceTimeBy(6 * 60_000)

            assertEquals(1, areas.dropped)
        }

    @Test
    fun severalAreasShareOneCountThatNeverGoesBack() =
        runTest(UnconfinedTestDispatcher()) {
            areas.tileMs = 100
            val elevation = createElevation()
            val shown = mutableListOf<OnlineElevationStatus>()
            backgroundScope.launch { elevation.status.collect { shown += it } }
            elevation.onViewChanged(BoundingBox(45.90, 6.95, 45.95, 7.05), LatLong(45.92, 6.99))
            advanceTimeBy(1_250)
            // The centre crosses into the other area, which starts the work again with that one.
            elevation.onViewChanged(BoundingBox(45.90, 6.96, 45.95, 7.06), LatLong(45.92, 7.01))
            advanceTimeBy(5_000)

            val percents = shown.filterIsInstance<OnlineElevationStatus.Loading>().map { it.percent }
            assertEquals(percents.sorted(), percents)
            assertEquals(100, percents.last())
            // The note does not go away in between.
            assertEquals(
                listOf(OnlineElevationStatus.Idle, OnlineElevationStatus.Idle),
                shown.filter { it == OnlineElevationStatus.Idle },
            )
            assertEquals(listOf("N45E006", "N45E007", "N45E006"), areas.fetched)
        }

    @Test
    fun liveElevationAloneNeedsOnlyTheAreaAtTheCentre() =
        runTest(UnconfinedTestDispatcher()) {
            need.value = ElevationNeed.CENTER
            createElevation().onViewChanged(BoundingBox(45.90, 6.95, 45.95, 7.05), LatLong(45.92, 6.99))
            advanceTimeBy(5_000)

            assertEquals(listOf("N45E006"), areas.fetched)
        }

    @Test
    fun theHeightAndTheEndOfTheNoteDoNotWaitForTheWholeArea() =
        runTest(UnconfinedTestDispatcher()) {
            need.value = ElevationNeed.CENTER
            areas.tileMs = 1_000
            val elevation = createElevation()
            elevation.showChamonix()
            advanceTimeBy(1_500)
            assertEquals(OnlineElevationStatus.Loading(0), elevation.status.value)
            assertNull(elevation.heightWhileLoading(45.92, 6.87))

            areas.height = 1035.0
            advanceTimeBy(1_000)
            assertEquals(1035.0, elevation.heightWhileLoading(45.92, 6.87))
            assertEquals(OnlineElevationStatus.Idle, elevation.status.value)
            assertEquals(0, added)

            advanceTimeBy(10_000)
            assertEquals(1, added)
            assertNull(elevation.heightWhileLoading(45.92, 6.87))
        }

    @Test
    fun theTileAtTheCentreIsDownloadedFirst() {
        val tiles = MapterhornHgtPlan.of("N45E006", HgtResolution.STANDARD)!!.tiles
        val center = LatLong(45.92, 6.87)
        val first = nearestTile(tiles, center)
        assertEquals(mapterhornTileAt(45.92, 6.87, 10), first)
        val second = nearestTile(tiles - first, center)
        assertEquals(1, abs(second.x - first.x) + abs(second.y - first.y))
    }

    private fun OnlineElevation.showChamonix() {
        onViewChanged(BoundingBox(45.90, 6.85, 45.95, 6.90), LatLong(45.92, 6.87))
    }

    private fun TestScope.createElevation(): OnlineElevation {
        val onAreaAdded: suspend () -> Unit = { added++ }
        return OnlineElevation(areas, need, source, backgroundScope, onAreaAdded)
    }

    private class FakeAreas : ElevationAreas {
        val fetched = mutableListOf<String>()
        var nextAreas = emptyList<String>()
        var dropped = 0
        var failure: IOException? = null
        var height: Double? = null

        /** Time for each quarter of an area; 0 fetches it at once. */
        var tileMs = 0L
        private val settled = mutableSetOf<String>()

        override suspend fun isSettled(
            area: String,
            source: DemSource,
        ) = area in settled

        override suspend fun fetch(
            area: String,
            source: DemSource,
            nextAreas: List<String>,
            center: () -> LatLong,
            onProgress: (Int) -> Unit,
        ) {
            fetched += area
            this.nextAreas = nextAreas
            if (tileMs > 0L) {
                (1..4).forEach {
                    delay(tileMs)
                    onProgress(it * 25)
                }
            }
            val error = failure
            if (error == null || error is FileNotFoundException) settled += area
            error?.let { throw it }
        }

        override fun heightWhileFetching(
            point: LatLong,
            source: DemSource,
        ) = height

        override suspend fun dropSharedTiles() {
            dropped++
        }
    }
}
