package com.glancemap.glancemapcompanionapp.map.diagnostics

import com.glancemap.glancemapcompanionapp.map.location.PhoneMapLocation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneMapMotionTelemetryTest {
    @Suppress("LongParameterList") // Test fixture: each case overrides only the field it is about.
    private fun fix(
        at: Long = 10_000L,
        lat: Double = 46.0,
        speed: Float? = 1.3f,
        bearing: Float? = 90f,
        speedAccuracy: Float? = 0.5f,
        bearingAccuracy: Float? = 20f,
        accuracy: Float? = 8f,
    ) = PhoneMapLocation(
        latitude = lat,
        longitude = 7.0,
        accuracyMeters = accuracy,
        fixElapsedRealtimeMillis = at,
        speedMetersPerSecond = speed,
        bearingDegrees = bearing,
        speedAccuracyMetersPerSecond = speedAccuracy,
        bearingAccuracyDegrees = bearingAccuracy,
    )

    private fun block(location: PhoneMapLocation): PhoneMarkerMotionBlock? {
        val trusted = true
        return phoneMarkerMotionBlock(location, accuracyTrusted = trusted, fresh = trusted)
    }

    @Test
    fun phoneGateNamesTheFirstFailingCheck() {
        assertNull(block(fix()))
        assertEquals(PhoneMarkerMotionBlock.ACCURACY, phoneMarkerMotionBlock(fix(), false, true))
        assertEquals(PhoneMarkerMotionBlock.STALE, phoneMarkerMotionBlock(fix(), true, false))
        assertEquals(PhoneMarkerMotionBlock.NO_SPEED, block(fix(speed = null)))
        assertEquals(PhoneMarkerMotionBlock.SLOW, block(fix(speed = 0.3f)))
        assertEquals(PhoneMarkerMotionBlock.TOO_FAST, block(fix(speed = 86f)))
        assertEquals(PhoneMarkerMotionBlock.NO_BEARING, block(fix(bearing = null)))
        assertEquals(PhoneMarkerMotionBlock.SPEED_ACCURACY, block(fix(speedAccuracy = 1.3f)))
        assertEquals(PhoneMarkerMotionBlock.BEARING_ACCURACY, block(fix(bearingAccuracy = 46f)))
    }

    @Test
    fun nanAccuraciesStillBlockAsBefore() {
        assertEquals(PhoneMarkerMotionBlock.SPEED_ACCURACY, block(fix(speedAccuracy = Float.NaN)))
        assertEquals(PhoneMarkerMotionBlock.BEARING_ACCURACY, block(fix(bearingAccuracy = Float.NaN)))
    }

    @Test
    fun watchKeepsASpeedThePhoneRejectsForItsAccuracy() {
        val walking = fix(speed = 1.2f, speedAccuracy = 1.4f)
        assertEquals(PhoneMarkerMotionBlock.SPEED_ACCURACY, block(walking))
        assertTrue(watchWouldPredictPhoneFix(walking, previous = null))
    }

    @Test
    fun watchDerivesWalkingMotionFromThePreviousFix() {
        val previous = fix(at = 10_000L, lat = 46.0)
        // About 3.3 m north in 2.5 s, with no usable speed or bearing from the GPS.
        val next = fix(at = 12_500L, lat = 46.00003, speed = null, bearing = null, speedAccuracy = null)
        assertEquals(PhoneMarkerMotionBlock.NO_SPEED, block(next))
        assertTrue(watchWouldPredictPhoneFix(next, previous))
        assertFalse(watchWouldPredictPhoneFix(next, previous = null))
    }

    @Test
    fun watchDoesNotPredictPoorOrStillFixes() {
        assertFalse(watchWouldPredictPhoneFix(fix(accuracy = 40f), null))
        assertFalse(watchWouldPredictPhoneFix(fix(speed = 0.1f, speedAccuracy = 0.1f), null))
    }

    @Test
    fun windowLineCountsFixesBlocksAndJumps() {
        val window = PhoneMarkerMotionWindow()
        val first = fix(at = 10_000L)
        val second = fix(at = 12_000L, lat = 46.00002, speedAccuracy = 1.4f)
        window.record(PhoneMarkerMotionSample(first, null, null, blended = false, offsetMeters = null))
        window.record(
            PhoneMarkerMotionSample(second, first, PhoneMarkerMotionBlock.SPEED_ACCURACY, true, 2.4),
        )
        window.record(
            PhoneMarkerMotionSample(
                fix(at = 15_000L),
                second,
                null,
                blended = false,
                offsetMeters = 62.0,
                horizonExpired = true,
                effectiveIntervalMillis = 3_000L,
            ),
        )
        val line = window.line(10_000L)

        assertTrue(line.startsWith("event=marker_motion_summary window_ms=10000 fixes=3 moving=2 "))
        assertTrue(line.contains(" blocked_speed_accuracy=1 "))
        assertTrue(line.contains(" blended=1 jumps=1 max_jump_m=62 max_blend_m=2 "))
        assertTrue(line.contains(" fix_interval_avg_ms=2500 fix_interval_max_ms=3000 "))
        assertTrue(line.contains(" horizon_expired=1 effective_interval_avg_ms=3000 "))
        assertTrue(line.endsWith(" accuracy_avg=8"))
    }

    @Test
    fun emptyWindowReportsNoAverages() {
        val window = PhoneMarkerMotionWindow()
        assertTrue(window.isEmpty)
        val line = window.line(0L)
        assertTrue(line.contains("fix_interval_avg_ms=na fix_interval_max_ms=na horizon_expired=0 "))
        assertTrue(line.contains(" effective_interval_avg_ms=na speed_avg=na "))
    }
}
