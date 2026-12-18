package com.glancemap.glancemapwearos.presentation.features.recording

import com.glancemap.glancemapwearos.data.repository.SettingsRepository
import com.glancemap.glancemapwearos.presentation.features.recording.sensors.RecordingSensorMetrics
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mapsforge.core.model.LatLong

private const val BIKE = SettingsRepository.ACTIVITY_PROFILE_BIKE
private const val HIKE = SettingsRepository.ACTIVITY_PROFILE_HIKE
private val ORIGIN = LatLong(49.78, 9.95)

class RecordingAutoPauseMotionDetectorTest {
    private var profile = BIKE
    private val detector =
        RecordingAutoPauseMotionDetector(
            activityProfile = { profile },
            knownWatchGpsAccuracyFloorActive = { false },
            screenState = { "INTERACTIVE" },
        )

    private fun point(
        accuracy: Float? = 5f,
        speed: Float? = 0.1f,
        northMeters: Double = 0.0,
        timeMillis: Long = 1_000L,
    ): RecordedTracePoint =
        RecordedTracePoint(
            latLong = LatLong(ORIGIN.latitude + northMeters / 111_195.0, ORIGIN.longitude),
            elevationMeters = null,
            timeMillis = timeMillis,
            accuracyMeters = accuracy,
            speedMps = speed,
        )

    private fun observeStop(
        elapsedMs: Long,
        live: RecordedTracePoint = point(timeMillis = elapsedMs),
    ): Long? =
        detector.observeStop(
            state = TraceRecordingUiState(activityProfile = profile),
            livePoint = live,
            previousPoint = point(),
            nowElapsedMs = elapsedMs,
            expectedIntervalMs = 10_000L,
            locationQuality = RecordedLocationQuality(),
            sensor = RecordingSensorMetrics(),
            healthOwnedKinds = emptySet(),
        )

    @Test
    fun thresholdsFollowTheActivityProfile() {
        profile = BIKE
        assertEquals(20_000L, detector.stopDurationMs())
        assertEquals(5_000L, detector.resumeDurationMs())
        assertEquals(1.8f, detector.resumeSpeedMps(), 0f)
        profile = HIKE
        assertEquals(45_000L, detector.stopDurationMs())
        assertEquals(8_000L, detector.resumeDurationMs())
        assertEquals(0.8f, detector.resumeSpeedMps(), 0f)
    }

    @Test
    fun reliableFixUsesTheProfileAccuracyLimit() {
        profile = BIKE
        assertTrue(detector.hasReliableFix(point(accuracy = 30f)))
        assertFalse(detector.hasReliableFix(point(accuracy = 31f)))
        assertFalse(detector.hasReliableFix(point(accuracy = null)))
        profile = HIKE
        assertTrue(detector.hasReliableFix(point(accuracy = 25f)))
        assertFalse(detector.hasReliableFix(point(accuracy = 26f)))
    }

    @Test
    fun movingNeedsResumeSpeedOrAnAccuracyScaledDistance() {
        profile = HIKE
        assertTrue(detector.isMoving(point(speed = 0.8f), point()))
        assertFalse(detector.isMoving(point(speed = 0.5f, northMeters = 10.0), point()))
        assertTrue(detector.isMoving(point(speed = null, northMeters = 16.0), point()))
        // 20 m accuracy widens the hiking resume distance from 15 m to 30 m.
        assertFalse(detector.isMoving(point(accuracy = 20f, speed = null, northMeters = 20.0), point()))
    }

    @Test
    fun stationaryBikeFixesAccumulateTheStopDuration() {
        profile = BIKE
        assertEquals(0L, observeStop(100_000L))
        assertEquals(10_000L, observeStop(110_000L))
        assertEquals(20_000L, observeStop(120_000L))
    }

    @Test
    fun movingFixRestartsTheStopDuration() {
        profile = BIKE
        observeStop(100_000L)
        observeStop(110_000L)
        assertNull(observeStop(120_000L, point(speed = 3f, timeMillis = 120_000L)))
        assertEquals(0L, observeStop(130_000L))
    }

    @Test
    fun unusableFixBreaksTheStopWindow() {
        profile = BIKE
        observeStop(100_000L)
        observeStop(110_000L)
        detector.observeUnusableFix(115_000L, 10_000L)
        assertEquals(0L, observeStop(120_000L))
    }

    @Test
    fun resetForgetsTheStopCandidate() {
        profile = BIKE
        observeStop(100_000L)
        observeStop(110_000L)
        detector.reset()
        assertEquals(0L, observeStop(120_000L))
    }
}
