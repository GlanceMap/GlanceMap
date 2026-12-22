package com.glancemap.glancemapwearos.core.service.location.processing

import com.glancemap.glancemapwearos.core.service.location.activity.LocationActivityTracker
import com.glancemap.glancemapwearos.core.service.location.policy.LocationSourceMode
import com.glancemap.glancemapwearos.core.service.location.telemetry.LocationServiceTelemetry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LocationCandidateProcessorTest {
    private val processor =
        LocationCandidateProcessor(
            activityTracker = LocationActivityTracker(movementHistoryDurationMs = 35_000L),
            telemetry =
                LocationServiceTelemetry(
                    tag = "LocationCandidateProcessorTest",
                    summaryIntervalMs = 60_000L,
                ),
            jitterThresholdMoving = 2f,
            jitterThresholdStationary = 8f,
            burstEarlyStopAccuracyM = 20f,
            watchGpsBurstEarlyStopAccuracyM = 130f,
        )

    @Test
    fun autoFusedBurstUsesStrictEarlyStopAccuracy() {
        assertFalse(
            processor.shouldEndBurstEarly(
                isInHighAccuracyBurst = true,
                sourceMode = LocationSourceMode.AUTO_FUSED,
                accuracyM = 125f,
                ageMs = 10L,
                burstEarlyStopMaxAgeMs = 6_000L,
            ),
        )
    }

    @Test
    fun watchGpsBurstAllowsKnownOnePlusAccuracyFloor() {
        assertTrue(
            processor.shouldEndBurstEarly(
                isInHighAccuracyBurst = true,
                sourceMode = LocationSourceMode.WATCH_GPS,
                accuracyM = 125f,
                ageMs = 10L,
                burstEarlyStopMaxAgeMs = 6_000L,
            ),
        )
    }

    @Test
    fun watchGpsBurstStillRejectsTooInaccurateFixForEarlyStop() {
        assertFalse(
            processor.shouldEndBurstEarly(
                isInHighAccuracyBurst = true,
                sourceMode = LocationSourceMode.WATCH_GPS,
                accuracyM = 131f,
                ageMs = 10L,
                burstEarlyStopMaxAgeMs = 6_000L,
            ),
        )
    }

    @Test
    fun deferredJumpWithinFifteenSecondsKeepsTheAccuracyOnlyRadius() {
        // Unchanged rule: two 7 m fixes 10 s apart confirm within 7 + 7 + 20 m, whatever the speed.
        assertEquals(34f, confirmRadius(pendingAgeMs = 10_000L, speedMps = 5f)!!, DELTA_M)
        assertEquals(30f, confirmRadius(pendingAgeMs = 15_000L, accuracyM = 3f)!!, DELTA_M)
    }

    @Test
    fun sparseScreenOffFixesCanConfirmADeferredJump() {
        // Samsung SM-L350 hike at 20 s screen-off timing (2026-11-26): deferred fixes 20 s apart
        // were 25-31 m from each other while walking, but the 15 s window never let them confirm.
        val radius = confirmRadius(pendingAgeMs = 20_256L, accuracyM = 7.1f, speedMps = 0f)!!
        assertEquals(34.2f + 30.384f, radius, DELTA_M)
        assertTrue(31.3f <= radius)
    }

    @Test
    fun sparseConfirmationScalesWithReportedSpeed() {
        // Cycling at 5 m/s for 20 s covers 100 m, beyond the walking base speed.
        assertEquals(34f + 100f, confirmRadius(pendingAgeMs = 20_000L, speedMps = 5f)!!, DELTA_M)
    }

    @Test
    fun sparseConfirmationStillRejectsADistantOutlier() {
        // A second fix 150 m from the deferred one after 20 s at walking pace does not confirm it.
        assertTrue(150f > confirmRadius(pendingAgeMs = 20_000L, speedMps = 1.3f)!!)
    }

    @Test
    fun deferredJumpOlderThanTwoMinutesCannotBeConfirmed() {
        assertTrue(confirmRadius(pendingAgeMs = 120_000L) != null)
        assertNull(confirmRadius(pendingAgeMs = 120_001L))
    }

    private fun confirmRadius(
        pendingAgeMs: Long,
        accuracyM: Float = 7f,
        speedMps: Float = 0f,
    ): Float? =
        pendingJumpConfirmRadiusM(
            pendingAgeMs = pendingAgeMs,
            pendingAccuracyM = accuracyM,
            candidateAccuracyM = accuracyM,
            pendingSpeedMps = speedMps,
            candidateSpeedMps = 0f,
        )

    private companion object {
        const val DELTA_M = 0.01f
    }
}
