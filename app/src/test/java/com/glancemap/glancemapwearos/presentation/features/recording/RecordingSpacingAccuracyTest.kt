package com.glancemap.glancemapwearos.presentation.features.recording

import com.glancemap.glancemapwearos.data.repository.SettingsRepository
import org.junit.Assert.assertEquals
import org.junit.Test
import org.mapsforge.core.model.LatLong
import kotlin.math.cos

class RecordingSpacingAccuracyTest {
    @Test
    fun strongPlaceholderFixUsesTheMeasuredSpacingAccuracy() {
        assertEquals(8f, spacing(satellitesUsed = 25)!!, DELTA)
        assertEquals(8f, spacing(satellitesUsed = 40)!!, DELTA)
    }

    @Test
    fun weakOrUnknownPlaceholderFixKeepsTheAssumedAccuracy() {
        assertEquals(18f, spacing(satellitesUsed = 24)!!, DELTA)
        assertEquals(18f, spacing(satellitesUsed = null)!!, DELTA)
    }

    @Test
    fun reportedAccuracyIsNeverReplaced() {
        // A watch or phone reporting a real accuracy keeps it, whatever the satellite count.
        assertEquals(
            12f,
            resolveRecordingSpacingAccuracyMeters(
                filterAccuracyMeters = 12f,
                accuracyInterpretation = RECORDING_ACCURACY_INTERPRETATION_RAW,
                satellitesUsed = 35,
            )!!,
            DELTA,
        )
    }

    @Test
    fun strongOnePlusFixesWalkingAreSavedSooner() {
        // OnePlus OPWWE251 walk at 1 s (2026-12-01): 1.56 m/s, 25+ satellites. With the assumed
        // 18 m the radius is 6.3 m and a 3.5 m step is held back; with 8 m it is 2.8 m.
        val previous = tracePoint(x = 0.0)
        val candidate = walkingSample(x = 3.5, spacingAccuracyMeters = 8f)

        val strong =
            RecordingMovementConfidenceGate().evaluate(
                previous = previous,
                candidate = candidate,
                activityProfile = HIKE,
                previousFilterAccuracyMeters = 18f,
                previousSpacingAccuracyMeters = 8f,
            )
        val assumed =
            RecordingMovementConfidenceGate().evaluate(
                previous = previous,
                candidate = candidate.copy(spacingAccuracyMeters = 18f),
                activityProfile = HIKE,
                previousFilterAccuracyMeters = 18f,
            )

        assertEquals(RecordingMotionReason.REPORTED_MOTION, strong.reason)
        assertEquals(2.8, strong.evidence.stationaryRadiusMeters!!, 0.01)
        assertEquals(RecordingMotionReason.STATIONARY_JITTER, assumed.reason)
        assertEquals(6.3, assumed.evidence.stationaryRadiusMeters!!, 0.01)
    }

    @Test
    fun oneWeakFixOnEitherSideKeepsTheWiderRadius() {
        val result =
            RecordingMovementConfidenceGate().evaluate(
                previous = tracePoint(x = 0.0),
                candidate = walkingSample(x = 3.5, spacingAccuracyMeters = 8f),
                activityProfile = HIKE,
                previousFilterAccuracyMeters = 18f,
                previousSpacingAccuracyMeters = 18f,
            )

        assertEquals(RecordingMotionReason.STATIONARY_JITTER, result.reason)
    }

    @Test
    fun stepStillnessStillUsesTheAssumedAccuracy() {
        // Steps unchanged and slow: the step-stillness rule keeps reading the 18 m filter
        // accuracy, so a strong satellite count does not weaken stop detection.
        val previous = tracePoint(x = 0.0, stepCount = 100)
        val candidate =
            walkingSample(x = 4.0, spacingAccuracyMeters = 8f).copy(stepCount = 100, speedMps = 0.3f)

        val result =
            RecordingMovementConfidenceGate().evaluate(
                previous = previous,
                candidate = candidate,
                activityProfile = HIKE,
                previousFilterAccuracyMeters = 18f,
                previousSpacingAccuracyMeters = 8f,
            )

        assertEquals(RecordingMotionReason.STEP_STILLNESS, result.reason)
    }

    private fun spacing(satellitesUsed: Int?): Float? =
        resolveRecordingSpacingAccuracyMeters(
            filterAccuracyMeters = 18f,
            accuracyInterpretation = RECORDING_ACCURACY_INTERPRETATION_SUSPECT_CONSTANT_WATCH_GPS,
            satellitesUsed = satellitesUsed,
        )

    private fun tracePoint(
        x: Double,
        stepCount: Int? = null,
    ) = RecordedTracePoint(
        latLong = latLongFromMeters(x),
        elevationMeters = null,
        timeMillis = 0L,
        accuracyMeters = 125f,
        speedMps = 1.56f,
        stepCount = stepCount,
    )

    private fun walkingSample(
        x: Double,
        spacingAccuracyMeters: Float,
    ) = RecordingMotionSample(
        latLong = latLongFromMeters(x),
        elapsedRealtimeMillis = 2_000L,
        accuracyMeters = 18f,
        speedMps = 1.56f,
        speedAccuracyMps = null,
        stepCount = null,
        cadenceSpm = null,
        trustReportedSpeedWithoutAccuracy = true,
        spacingAccuracyMeters = spacingAccuracyMeters,
    )

    private fun latLongFromMeters(x: Double): LatLong =
        LatLong(
            ORIGIN.latitude,
            ORIGIN.longitude + Math.toDegrees(x / (EARTH_RADIUS_M * cos(Math.toRadians(ORIGIN.latitude)))),
        )

    private companion object {
        val ORIGIN = LatLong(45.0, 6.0)
        const val HIKE = SettingsRepository.ACTIVITY_PROFILE_HIKE
        const val EARTH_RADIUS_M = 6_371_000.0
        const val DELTA = 0.001f
    }
}
