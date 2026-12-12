package com.glancemap.glancemapcompanionapp.map.gestures

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneMapZoomHoldTest {
    @Test
    fun holdStartsSlowAndReachesFullSpeedAfterTheRamp() {
        val frameMs = 16.0
        val start = phoneMapZoomHoldStep(heldMs = 0.0, frameMs = frameMs)
        val full = phoneMapZoomHoldStep(heldMs = PHONE_MAP_ZOOM_HOLD_RAMP_MS, frameMs = frameMs)

        assertEquals(
            PHONE_MAP_ZOOM_HOLD_LEVELS_PER_SECOND * PHONE_MAP_ZOOM_HOLD_START_SPEED_FRACTION * 0.016,
            start,
            1e-9,
        )
        assertEquals(PHONE_MAP_ZOOM_HOLD_LEVELS_PER_SECOND * 0.016, full, 1e-9)
        assertEquals(full, phoneMapZoomHoldStep(heldMs = 5_000.0, frameMs = frameMs), 1e-9)
    }

    @Test
    fun aLateFrameDoesNotJumpTheMap() {
        val capped = phoneMapZoomHoldStep(heldMs = 1_000.0, frameMs = PHONE_MAP_ZOOM_HOLD_MAX_FRAME_MS)

        assertEquals(capped, phoneMapZoomHoldStep(heldMs = 1_000.0, frameMs = 2_000.0), 1e-9)
        assertEquals(0.0, phoneMapZoomHoldStep(heldMs = 1_000.0, frameMs = -5.0), 1e-9)
    }

    @Test
    fun aSecondAtFullSpeedMovesTheConfiguredLevels() {
        var held = PHONE_MAP_ZOOM_HOLD_RAMP_MS
        var levels = 0.0
        repeat(60) {
            held += 1_000.0 / 60
            levels += phoneMapZoomHoldStep(held, 1_000.0 / 60)
        }

        assertEquals(PHONE_MAP_ZOOM_HOLD_LEVELS_PER_SECOND, levels, 1e-9)
    }

    @Test
    fun buttonsFallBackToStepsUntilAMapListens() =
        runTest {
            val hold = PhoneMapZoomHold()
            assertFalse(hold.hasRenderer)

            val listener = launch { hold.direction.collect {} }
            testScheduler.runCurrent()
            assertTrue(hold.hasRenderer)

            hold.start(-1)
            assertEquals(-1, hold.direction.first())
            hold.stop()
            assertEquals(0, hold.direction.first())

            listener.cancel()
            testScheduler.runCurrent()
            assertFalse(hold.hasRenderer)
        }
}
