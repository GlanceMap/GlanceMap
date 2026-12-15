package com.glancemap.glancemapcompanionapp.map.camera

import com.glancemap.glancemapcompanionapp.map.location.PhoneMapLocation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneMapVehicleMotionTest {
    /** Metres per degree of longitude at 45° latitude. */
    private val metresPerDegree = 78_715.0

    private fun fix(
        time: Long,
        metresEast: Double = 0.0,
        speed: Float? = 30f,
    ) = PhoneMapLocation(
        latitude = 45.0,
        longitude = metresEast / metresPerDegree,
        accuracyMeters = 5f,
        fixElapsedRealtimeMillis = time,
        speedMetersPerSecond = speed,
        bearingDegrees = 90f,
    )

    private fun PhoneMapLocation.metresEast(): Double = longitude * metresPerDegree

    @Test
    fun effectiveIntervalFollowsSlowerDeliveryWithinBounds() {
        assertEquals(2_000L, phoneMotionEffectiveIntervalMillis(2_000L, emptyList()))
        assertEquals(2_000L, phoneMotionEffectiveIntervalMillis(2_000L, listOf(1_000L, 1_200L)))
        assertEquals(4_000L, phoneMotionEffectiveIntervalMillis(2_000L, listOf(3_000L, 5_000L)))
        assertEquals(8_000L, phoneMotionEffectiveIntervalMillis(2_000L, listOf(14_000L)))
        assertEquals(10_000L, phoneMotionEffectiveIntervalMillis(10_000L, listOf(14_000L)))
        assertTrue(isPhoneMotionCadenceInterval(15_000L))
        assertFalse(isPhoneMotionCadenceInterval(15_001L))
        assertFalse(isPhoneMotionCadenceInterval(0L))
    }

    @Test
    fun walkingKeepsEarlierLimitsAndSpeedRaisesThem() {
        assertEquals(50.0, phoneMotionBlendLimitMeters(1.4f, 3_000L), 0.0)
        assertEquals(135.0, phoneMotionBlendLimitMeters(30f, 3_000L), 1e-9)
        assertEquals(600.0, phoneMotionBlendLimitMeters(80f, 12_000L), 0.0)
        assertEquals(4f, phoneMotionCatchUpVelocityMps(1.4f), 0f)
        assertEquals(30f, phoneMotionCatchUpVelocityMps(30f), 0f)
        assertEquals(1_200L, phoneMotionCorrectionDurationMillis(4.9f, 5_000L))
        assertEquals(1_500L, phoneMotionCorrectionDurationMillis(30f, 2_000L))
        assertEquals(2_400L, phoneMotionCorrectionDurationMillis(30f, 8_000L))
        assertEquals(1_200L, phoneMotionCorrectionDurationMillis(30f, 1_000L))
    }

    @Test
    fun frameIntervalSpeedsUpOnlyWhileFollowingAtSpeed() {
        assertEquals(250L, phoneMotionFrameIntervalMillis(following = false, speedMps = 30f))
        assertEquals(100L, phoneMotionFrameIntervalMillis(following = true, speedMps = 1.4f))
        assertEquals(33L, phoneMotionFrameIntervalMillis(following = true, speedMps = 5f))
    }

    @Test
    fun carAndTrainSpeedsMoveTheMarkerAhead() {
        for (speed in listOf(30f, 80f)) {
            val motion = PhoneMapVisualMotion()
            motion.update(fix(1_000L, speed = speed), 1_000L, 2_000L)
            assertTrue(motion.needsFrames(2_000L))
            assertEquals(speed, motion.currentSpeedMps, 0f)
            assertTrue(motion.sample(2_000L)!!.metresEast() > speed * 0.8)
        }
        val tooFast = PhoneMapVisualMotion()
        tooFast.update(fix(1_000L, speed = 90f), 1_000L, 2_000L)
        assertFalse(tooFast.needsFrames(2_000L))
        assertEquals(0f, tooFast.currentSpeedMps, 0f)
    }

    @Test
    fun aFastFixFarFromTheDrawnMarkerGlidesInsteadOfJumping() {
        val motion = PhoneMapVisualMotion()
        motion.update(fix(1_000L), 1_000L, 2_000L)
        val drawn = motion.sample(3_000L)!!.metresEast()
        // 120 m ahead of the drawn marker, beyond the old 50 m limit; the speed raises the limit.
        val shown = motion.update(fix(3_000L, metresEast = drawn + 120.0), 3_000L, 2_000L)!!.metresEast()
        assertEquals(drawn, shown, 1.0)
        assertTrue(motion.sample(5_000L)!!.metresEast() > drawn + 100.0)
    }

    @Test
    fun slowerDeliveryKeepsTheMarkerMovingUntilTheNextFix() {
        val motion = PhoneMapVisualMotion()
        var position = 0.0
        for (time in listOf(1_000L, 6_000L, 11_000L)) {
            motion.update(fix(time, metresEast = position, speed = 2f), time, 2_000L)
            position += 10.0
        }
        // Fixes every 5 s: the horizon is 7.5 s rather than the 3 s a 2 s request gives.
        assertTrue(motion.needsFrames(11_000L + 6_000L))
        assertFalse(motion.needsFrames(11_000L + 8_000L))
    }
}
