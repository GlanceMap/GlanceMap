package com.glancemap.glancemapcompanionapp.map.recording

import com.glancemap.glancemapcompanionapp.map.settings.PhoneActivityProfile
import com.glancemap.glancemapcompanionapp.map.settings.PhoneGeneralSettings
import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.recording.RecordingHeartRateSummary
import com.glancemap.trailcore.recording.RecordingHybridElevationFilter
import com.glancemap.trailcore.recording.RecordingPoint
import com.glancemap.trailcore.recording.RecordingSessionLifecycle
import com.glancemap.trailcore.recording.RecordingSessionLifecycleState
import com.glancemap.trailcore.recording.RecordingSessionPhase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneRecordingHeartRateTrackerTest {
    @Test
    fun strapReadingsWhileRecordingGiveATimeWeightedAverageAndMaximum() {
        val tracker = PhoneRecordingHeartRateTracker()
        tracker.onSession(recording(), 0L)

        (0L until 60_000L step 1_000L).forEach { at -> tracker.onSample(120, at, at) }
        (60_000L until 180_000L step 1_000L).forEach { at -> tracker.onSample(180, at, at) }

        assertEquals(RecordingHeartRateSummary(160, 180, 180_000L), tracker.summary(GENERATION, 180_000L))
        val live = tracker.live(180_000L)
        assertEquals(GENERATION, live.generation)
        assertEquals(160, live.averageBpm)
        assertEquals(180, live.maxBpm)
    }

    @Test
    fun pauseClosesTheWindowAtThePauseTimeAndIgnoresReadingsUntilResume() {
        val tracker = PhoneRecordingHeartRateTracker()
        tracker.onSession(recording(), 0L)
        tracker.onSample(100, 0L, 0L)
        tracker.onSample(100, 10_000L, 10_000L)
        tracker.onSession(recording().copy(phase = RecordingSessionPhase.PAUSED, pausedAtMillis = 15_000L), 16_000L)
        tracker.onSample(200, 20_000L, 20_000L)
        assertNull(tracker.freshBpm(GENERATION, 20_000L))

        tracker.onSession(recording(), 60_000L)
        tracker.onSample(140, 60_000L, 60_000L)

        // 15 s at 100 before the pause, then 15 s held at 140 after resume; the paused 200 never counts.
        assertEquals(RecordingHeartRateSummary(120, 140, 30_000L), tracker.summary(GENERATION, 90_000L))
    }

    @Test
    fun readingsBeforeTheRecordingStartsAreIgnored() {
        val tracker = PhoneRecordingHeartRateTracker()
        tracker.onSession(RecordingSessionLifecycleState(generation = GENERATION), 0L)
        tracker.onSample(150, 0L, 0L)

        assertNull(tracker.summary(GENERATION, 10_000L))
        assertNull(tracker.freshBpm(GENERATION, 0L))
    }

    @Test
    fun aNewGenerationStartsFromNothing() {
        val tracker = PhoneRecordingHeartRateTracker()
        tracker.onSession(recording(), 0L)
        tracker.onSample(150, 1_000L, 1_000L)

        tracker.onSession(recording().copy(generation = GENERATION + 1, startedAtMillis = 100_000L), 100_000L)

        assertNull(tracker.summary(GENERATION, 100_000L))
        assertNull(tracker.summary(GENERATION + 1, 100_000L))
        assertNull(tracker.freshBpm(GENERATION + 1, 100_000L))
    }

    @Test
    fun theNextServiceStartsFromNothingEvenWithTheSameGeneration() {
        val tracker = PhoneRecordingHeartRateTracker()
        val first = RecordingSessionLifecycle()
        tracker.onSession(first.start(1_000L), 1_000L)
        tracker.onSample(180, 2_000L, 2_000L)
        val saving = first.beginSave()
        tracker.onSession(saving, 10_000L)
        assertEquals(180, tracker.summary(saving.generation, 10_000L)?.maxBpm)

        // The state flow may skip the idle state between the save and the next start.
        val second = RecordingSessionLifecycle().start(60_000L)
        assertEquals(saving.generation, second.generation)
        tracker.onSession(second, 60_000L)

        assertNull(tracker.summary(second.generation, 60_000L))
        assertNull(tracker.live(60_000L).maxBpm)
        tracker.onSample(100, 60_000L, 60_000L)
        tracker.onSample(100, 70_000L, 70_000L)
        assertEquals(RecordingHeartRateSummary(100, 100, 10_000L), tracker.summary(second.generation, 70_000L))
    }

    @Test
    fun aSuccessfulSaveClearsTheFigures() {
        val tracker = PhoneRecordingHeartRateTracker()
        val lifecycle = RecordingSessionLifecycle()
        tracker.onSession(lifecycle.start(1_000L), 1_000L)
        tracker.onSample(180, 2_000L, 2_000L)
        val generation = lifecycle.beginSave().generation
        tracker.onSession(lifecycle.state, 10_000L)

        tracker.onSession(lifecycle.saveSucceeded(generation), 11_000L)

        assertNull(tracker.live(11_000L).averageBpm)
    }

    @Test
    fun aFailedSaveKeepsTheReadingsOfTheRecordingItReturnsTo() {
        val tracker = PhoneRecordingHeartRateTracker()
        val lifecycle = RecordingSessionLifecycle()
        tracker.onSession(lifecycle.start(1_000L), 1_000L)
        tracker.onSample(180, 1_000L, 1_000L)
        tracker.onSample(180, 10_000L, 10_000L)
        val generation = lifecycle.beginSave().generation
        tracker.onSession(lifecycle.state, 11_000L)

        tracker.onSession(lifecycle.saveFailed(generation), 20_000L)
        tracker.onSample(100, 20_000L, 20_000L)

        assertEquals(RecordingHeartRateSummary(140, 180, 20_000L), tracker.summary(generation, 30_000L))
    }

    @Test
    fun aPointCarriesTheLatestReadingForAtMostFifteenSeconds() {
        val tracker = PhoneRecordingHeartRateTracker()
        tracker.onSession(recording(), 0L)
        tracker.onSample(130, 10_000L, 10_000L)

        assertEquals(130, tracker.freshBpm(GENERATION, 25_000L))
        assertEquals(130, tracker.freshBpm(GENERATION, 9_000L))
        assertNull(tracker.freshBpm(GENERATION, 25_001L))
        assertNull(tracker.freshBpm(GENERATION + 1, 10_000L))

        tracker.onUnavailable()
        assertNull(tracker.freshBpm(GENERATION, 10_000L))
    }

    @Test
    fun theStrapConnectsWhileRecordingOrWhileSettingsChecksIt() {
        val strap = PhoneLinkedHeartRateSensor("AA:BB:CC:DD:EE:FF", "Strap")
        val idle = RecordingSessionLifecycleState()

        assertTrue(phoneHeartRateStrapWanted(strap, recording(), settingsChecks = 0))
        assertTrue(phoneHeartRateStrapWanted(strap, idle, settingsChecks = 1))
        assertFalse(phoneHeartRateStrapWanted(strap, idle, settingsChecks = 0))
        assertFalse(
            phoneHeartRateStrapWanted(
                strap,
                recording().copy(phase = RecordingSessionPhase.PAUSED),
                settingsChecks = 0,
            ),
        )
        assertFalse(phoneHeartRateStrapWanted(null, recording(), settingsChecks = 1))
    }

    @Test
    fun liveStatisticsShowTheStrapOnlyForTheSameRecording() {
        val state = PhoneRecordingUiState(session = recording(), activityProfile = PhoneActivityProfile.HIKE)
        val track = phoneRecordingTrackStatistics(state, PhoneGeneralSettings())
        val strap = PhoneRecordingLiveHeartRate(GENERATION, currentBpm = 150, averageBpm = 140, maxBpm = 170)

        val same = phoneRecordingLiveStatistics(state, track, 10_000L, heartRate = strap)
        val other = phoneRecordingLiveStatistics(state, track, 10_000L, heartRate = strap.copy(generation = 1L))

        assertEquals(140, same.averageHeartRateBpm)
        assertEquals(170, same.maxHeartRateBpm)
        assertNull(other.averageHeartRateBpm)
        assertNull(other.maxHeartRateBpm)
    }

    @Test
    fun theSavedSummaryCarriesTheStrapAverageMaximumAndCoverage() {
        val points =
            listOf(
                point(0.0, 1_000L, heartRateBpm = 130),
                point(0.001, 61_000L, heartRateBpm = 150),
            )
        val input =
            PhoneRecordedTraceSummaryInput(
                state = PhoneRecordingUiState(session = recording(), points = points, distanceMeters = 77.0),
                points = points,
                profile = PhoneActivityProfile.HIKE,
                settings = PhoneRecordingSettings(),
                gpsActiveDurationMillis = 60_000L,
                sessionStepCount = null,
                elevationDiagnostics = RecordingHybridElevationFilter().diagnostics(),
                generalSettings = PhoneGeneralSettings(),
                nowMillis = 61_000L,
                heartRate = RecordingHeartRateSummary(averageBpm = 141, maxBpm = 158, coveredMillis = 45_500L),
            )

        val summary = buildPhoneRecordedTraceSummary(input)
        val withoutStrap = buildPhoneRecordedTraceSummary(input.copy(heartRate = null))

        assertEquals(150, summary.heartRateBpm)
        assertEquals(141, summary.averageHeartRateBpm)
        assertEquals(158, summary.maxHeartRateBpm)
        assertEquals(45.5, summary.heartRateCoveredSeconds!!, 0.0)
        assertNull(withoutStrap.averageHeartRateBpm)
        assertNull(withoutStrap.heartRateCoveredSeconds)
        // The strap never changes the other figures.
        assertEquals(withoutStrap.caloriesGrossKcal, summary.caloriesGrossKcal, 0.0)
        assertEquals(withoutStrap.distanceMeters, summary.distanceMeters, 0.0)
    }

    @Test
    fun onlyHeartRateOrUnknownDevicesCanBeLinked() {
        val unknown = PhoneExternalSensorDevice("", "00:00:00:00:00:01", rssi = -40, kinds = emptySet())
        val heart =
            PhoneExternalSensorDevice("H", "00:00:00:00:00:02", -70, setOf(PhoneExternalSensorKind.HEART_RATE))
        val pod =
            PhoneExternalSensorDevice(
                "P",
                "00:00:00:00:00:03",
                -50,
                setOf(PhoneExternalSensorKind.RUNNING_SPEED_CADENCE),
            )

        assertTrue(heart.canLinkHeartRate)
        assertTrue(unknown.canLinkHeartRate)
        assertFalse(pod.canLinkHeartRate)
    }

    @Test
    fun anAdvertisementWithoutNameOrServicesKeepsTheOnesAlreadySeen() {
        val named =
            PhoneExternalSensorDevice("H", "00:00:00:00:00:02", -70, setOf(PhoneExternalSensorKind.HEART_RATE))

        val bare = PhoneExternalSensorDevice("", named.address, rssi = -40, kinds = emptySet())

        assertEquals(named.copy(rssi = -40), bare.after(named))
        assertEquals(bare, bare.after(null))
    }

    private fun recording() =
        RecordingSessionLifecycleState(
            generation = GENERATION,
            phase = RecordingSessionPhase.RECORDING,
            startedAtMillis = 0L,
        )

    private fun point(
        longitude: Double,
        timestamp: Long,
        heartRateBpm: Int,
    ) = RecordingPoint(
        location = GeoPoint(46.0, longitude),
        elevationMeters = null,
        timeMillis = timestamp,
        accuracyMeters = 5f,
        speedMps = null,
        heartRateBpm = heartRateBpm,
    )

    private companion object {
        const val GENERATION = 7L
    }
}
