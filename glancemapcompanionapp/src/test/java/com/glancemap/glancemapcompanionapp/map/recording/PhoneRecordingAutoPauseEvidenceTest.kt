package com.glancemap.glancemapcompanionapp.map.recording

import com.glancemap.glancemapcompanionapp.map.settings.PhoneActivityProfile
import com.glancemap.trailcore.recording.RecordingSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneRecordingAutoPauseEvidenceTest {
    @Test
    fun stopReasonsFollowTheOrderOfTheStationaryCheck() {
        assertEquals(PhoneAutoPauseStopReason.STATIONARY, reason(distance = 8.0, anchor = 8.0, speed = 0.3f))
        assertEquals(PhoneAutoPauseStopReason.STATIONARY, reason(distance = 2.0, anchor = 2.0, speed = null))
        assertEquals(PhoneAutoPauseStopReason.OUTSIDE_RADIUS, reason(distance = 22.0, anchor = 30.0, speed = 2f))
        assertEquals(PhoneAutoPauseStopReason.ANCHOR_DRIFT, reason(distance = 2.0, anchor = 9.0, speed = 2f))
        assertEquals(PhoneAutoPauseStopReason.MOVING_SPEED, reason(distance = 2.0, anchor = 2.0, speed = 0.4f))
        assertEquals(PhoneAutoPauseStopReason.OUTSIDE_RADIUS, reason(distance = Double.NaN, anchor = 0.0, speed = 0f))
    }

    @Test
    fun evidenceIsReportedFirstThenEvery30SecondsAndOnConfirmation() {
        val evidence = PhoneAutoPauseStopEvidence()
        val outside = PhoneAutoPauseStopCheck(PhoneAutoPauseStopReason.OUTSIDE_RADIUS, distanceMeters = 22.1)

        val first = evidence.observe(1_000L, outside, stopWindowMillis = null)
        val quiet = (2_000L..30_000L step 1_000L).mapNotNull { evidence.observe(it, outside, null) }
        val periodic = evidence.observe(31_000L, outside, null)
        val confirmed =
            evidence.observe(
                32_000L,
                PhoneAutoPauseStopCheck(PhoneAutoPauseStopReason.STATIONARY),
                stopWindowMillis = 45_000L,
                confirming = true,
            )

        assertNotNull(first)
        assertTrue("distance_m=22.1" in checkNotNull(first))
        assertEquals(emptyList<String>(), quiet)
        assertTrue("reasons=OUTSIDE_RADIUS:30 " in checkNotNull(periodic))
        assertTrue("window_s=45 " in checkNotNull(confirmed) && "confirming=true" in confirmed)
    }

    @Test
    fun aRestartedStopWindowIsReportedAfter10Seconds() {
        val evidence = PhoneAutoPauseStopEvidence()
        val still = PhoneAutoPauseStopCheck(PhoneAutoPauseStopReason.STATIONARY)
        val moved = PhoneAutoPauseStopCheck(PhoneAutoPauseStopReason.ANCHOR_DRIFT)
        evidence.observe(1_000L, still, stopWindowMillis = 0L)
        evidence.observe(6_000L, still, stopWindowMillis = 5_000L)

        val early = evidence.observe(8_000L, moved, stopWindowMillis = null)
        evidence.observe(9_000L, still, stopWindowMillis = 0L)
        evidence.observe(12_000L, still, stopWindowMillis = 3_000L)
        val restart = evidence.observe(13_000L, moved, stopWindowMillis = null)

        assertNull(early)
        assertTrue("restarts=2 " in checkNotNull(restart) && "longest_window_s=5 " in restart)
    }

    @Test
    fun aRunningRecordingTakesOnlyAutoPauseAndProgressVibration() {
        val running =
            PhoneRecordingSettings(
                gpsUsageProfile = RecordingSettings.GPS_USAGE_PROFILE_BEST_TRACE,
                screenOnIntervalSeconds = 2,
                hikeSmoothingMode = RecordingSettings.RECORDING_TRACK_SMOOTHING_OFF,
                elevationSource = RecordingSettings.RECORDING_ELEVATION_SOURCE_GPS,
            )
        val edited =
            PhoneRecordingSettings(
                hikeAutoPauseMode = RecordingSettings.RECORDING_AUTO_PAUSE_ALWAYS,
                bikeAutoPauseMode = RecordingSettings.RECORDING_AUTO_PAUSE_ALWAYS,
                screenOnIntervalSeconds = 10,
                hikeSmoothingMode = RecordingSettings.RECORDING_TRACK_SMOOTHING_STRONG,
                elevationSource = RecordingSettings.RECORDING_ELEVATION_SOURCE_DEM,
            ).withProgressVibrationEnabled(distanceEnabled = true, timeEnabled = true)
                .copy(progressDistanceMeters = 2_000, progressTimeMinutes = 30)

        val live = running.withLiveRecordingSettings(edited)

        assertEquals(
            running.copy(
                hikeAutoPauseMode = RecordingSettings.RECORDING_AUTO_PAUSE_ALWAYS,
                bikeAutoPauseMode = RecordingSettings.RECORDING_AUTO_PAUSE_ALWAYS,
                progressVibrationMode = edited.progressVibrationMode,
                progressDistanceMeters = 2_000,
                progressTimeMinutes = 30,
            ),
            live,
        )
    }

    @Test
    fun theSettingsSummaryNamesTheProfilesAutoPause() {
        val settings = PhoneRecordingSettings(bikeAutoPauseMode = RecordingSettings.RECORDING_AUTO_PAUSE_ALWAYS)

        val hike = settings.diagnosticSummary(PhoneActivityProfile.HIKE)
        val bike = settings.diagnosticSummary(PhoneActivityProfile.BIKE)
        val section = settings.reportSection(source = "test", profile = null)

        assertTrue("auto_pause=${RecordingSettings.RECORDING_AUTO_PAUSE_OFF} " in hike)
        assertTrue("auto_pause=${RecordingSettings.RECORDING_AUTO_PAUSE_ALWAYS} " in bike)
        assertTrue(section.startsWith("Recording settings\n"))
        assertTrue("Bike auto-pause: ${RecordingSettings.RECORDING_AUTO_PAUSE_ALWAYS}" in section)
    }

    private fun reason(
        distance: Double,
        anchor: Double,
        speed: Float?,
    ) = phoneAutoPauseStopReason(distance, anchor, radiusMeters = 8.0, speedMps = speed, stopSpeedMps = 0.3f)
}
