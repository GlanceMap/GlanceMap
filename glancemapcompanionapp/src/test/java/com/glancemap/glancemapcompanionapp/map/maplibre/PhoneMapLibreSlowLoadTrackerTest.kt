package com.glancemap.glancemapcompanionapp.map.maplibre

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneMapLibreSlowLoadTrackerTest {
    private val tracker = PhoneMapLibreSlowLoadTracker()

    @Test
    fun aQuickStyleLoadNeverShowsTheIndicator() {
        tracker.onStyleLoadStarted(nowMs = 0L)
        assertFalse(tracker.isSlow(nowMs = 1_900L))
        tracker.onMapFullyRendered()

        assertFalse(tracker.isSlow(nowMs = 5_000L))
    }

    @Test
    fun aStyleStillLoadingAfterTwoSecondsIsSlowUntilTheMapIsFullyDrawn() {
        tracker.onStyleLoadStarted(nowMs = 0L)

        assertTrue(tracker.isSlow(nowMs = 2_000L))
        tracker.onMapFullyRendered()
        assertFalse(tracker.isSlow(nowMs = 2_250L))
    }

    @Test
    fun theFirstTileOfTheMapEndsTheWaitWhileTheRestStillLoads() {
        tracker.onStyleLoadStarted(nowMs = 0L)
        assertTrue(tracker.isSlow(nowMs = 2_500L))

        tracker.onTileReady("open_topo_map")

        assertFalse(tracker.isSlow(nowMs = 2_750L))
    }

    @Test
    fun tracksOverlaysAndReliefDoNotCountAsTheMap() {
        tracker.onStyleLoadStarted(nowMs = 0L)

        listOf("companion-gpx-track", "phone-overlay-names", "online-terrain-dem", "mbtiles-contours-a")
            .forEach(tracker::onTileReady)

        assertTrue(tracker.isSlow(nowMs = 2_000L))
    }

    @Test
    fun aStyleLoadThatNeverFinishesStopsCountingAfterAMinute() {
        tracker.onStyleLoadStarted(nowMs = 0L)

        assertTrue(tracker.isSlow(nowMs = 59_999L))
        assertFalse(tracker.isSlow(nowMs = 60_000L))
    }

    @Test
    fun aFailedLoadHidesTheIndicator() {
        tracker.onStyleLoadStarted(nowMs = 0L)
        tracker.onLoadFailed()

        assertFalse(tracker.isSlow(nowMs = 3_000L))
    }

    @Test
    fun oneLongFrameIsSlowEvenAfterTheMapWasDrawn() {
        tracker.onFrameStarted(nowMs = 10_000L)
        assertFalse(tracker.isSlow(nowMs = 11_500L))

        assertTrue(tracker.isSlow(nowMs = 12_000L))
        tracker.onFrameFinished()
        assertFalse(tracker.isSlow(nowMs = 12_250L))
    }

    @Test
    fun aFrameKeepsTheTimeItStartedWhenStartIsReportedTwice() {
        tracker.onFrameStarted(nowMs = 0L)
        tracker.onFrameStarted(nowMs = 900L)

        assertTrue(tracker.isSlow(nowMs = 2_000L))
    }
}
