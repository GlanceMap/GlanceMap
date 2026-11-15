package com.glancemap.glancemapcompanionapp.map

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneMapZoomFadeTest {
    private fun tracker() = PhoneMapTapTracker(touchSlopPx = 10f, maxDurationMillis = 400L)

    @Test
    fun aShortStillPressIsATap() {
        val tracker = tracker()
        tracker.onDown(100f, 100f, uptimeMillis = 1_000L, pointerCount = 1)
        tracker.onMove(104f, 103f)

        assertTrue(tracker.onUp(uptimeMillis = 1_150L))
    }

    @Test
    fun panningIsNotATap() {
        val tracker = tracker()
        tracker.onDown(100f, 100f, uptimeMillis = 1_000L, pointerCount = 1)
        tracker.onMove(160f, 100f)
        tracker.onMove(101f, 100f)

        assertFalse(tracker.onUp(uptimeMillis = 1_150L))
    }

    @Test
    fun pinchingIsNotATap() {
        val tracker = tracker()
        tracker.onDown(100f, 100f, uptimeMillis = 1_000L, pointerCount = 1)
        tracker.onDown(200f, 200f, uptimeMillis = 1_010L, pointerCount = 2)

        assertFalse(tracker.onUp(uptimeMillis = 1_100L))
    }

    @Test
    fun aLongPressIsNotATap() {
        val tracker = tracker()
        tracker.onDown(100f, 100f, uptimeMillis = 1_000L, pointerCount = 1)

        assertFalse(tracker.onUp(uptimeMillis = 1_600L))
    }

    @Test
    fun alwaysModeStaysFadedEvenWhilePressed() {
        assertEquals(
            PhoneMapZoomFadeDecision.FADED,
            phoneMapZoomFadeDecision(true, PhoneMapZoomButtonsFadeMode.ALWAYS, pressed = true),
        )
        assertEquals(
            PhoneMapZoomFadeDecision.FADED,
            phoneMapZoomFadeDecision(true, PhoneMapZoomButtonsFadeMode.ALWAYS, pressed = false),
        )
    }

    @Test
    fun progressiveModeShowsWhilePressedAndFadesLater() {
        assertEquals(
            PhoneMapZoomFadeDecision.VISIBLE,
            phoneMapZoomFadeDecision(true, PhoneMapZoomButtonsFadeMode.PROGRESSIVE, pressed = true),
        )
        assertEquals(
            PhoneMapZoomFadeDecision.VISIBLE_THEN_FADE,
            phoneMapZoomFadeDecision(true, PhoneMapZoomButtonsFadeMode.PROGRESSIVE, pressed = false),
        )
    }

    @Test
    fun fadingOffAlwaysShowsTheNormalButtons() {
        assertEquals(
            PhoneMapZoomFadeDecision.VISIBLE,
            phoneMapZoomFadeDecision(false, PhoneMapZoomButtonsFadeMode.ALWAYS, pressed = false),
        )
    }
}
