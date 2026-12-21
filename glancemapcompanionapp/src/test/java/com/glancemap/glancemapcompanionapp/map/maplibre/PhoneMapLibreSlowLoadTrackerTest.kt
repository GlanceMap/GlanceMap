package com.glancemap.glancemapcompanionapp.map.maplibre

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneMapLibreSlowLoadTrackerTest {
    private val tracker = PhoneMapLibreSlowLoadTracker()

    @Test
    fun aQuickStyleLoadNeverShowsTheIndicator() {
        tracker.onStyleLoadStarted(nowMs = 0L)
        assertFalse(tracker.isSlow(nowMs = 900L))
        tracker.onMapFullyRendered()

        assertFalse(tracker.isSlow(nowMs = 5_000L))
    }

    @Test
    fun aStyleStillLoadingAfterASecondIsSlowUntilTheMapIsFullyDrawn() {
        tracker.onStyleLoadStarted(nowMs = 0L)

        assertTrue(tracker.isSlow(nowMs = 1_000L))
        tracker.onMapFullyRendered()
        assertFalse(tracker.isSlow(nowMs = 1_250L))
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

        assertFalse(tracker.isSlow(nowMs = 2_000L))
    }

    @Test
    fun oneLongFrameIsSlowEvenAfterTheMapWasDrawn() {
        tracker.onFrameStarted(nowMs = 10_000L)
        assertFalse(tracker.isSlow(nowMs = 10_500L))

        assertTrue(tracker.isSlow(nowMs = 11_000L))
        tracker.onFrameFinished()
        assertFalse(tracker.isSlow(nowMs = 11_250L))
    }

    @Test
    fun aFrameKeepsTheTimeItStartedWhenStartIsReportedTwice() {
        tracker.onFrameStarted(nowMs = 0L)
        tracker.onFrameStarted(nowMs = 900L)

        assertTrue(tracker.isSlow(nowMs = 1_000L))
    }
}
