package com.glancemap.glancemapwearos.presentation.features.navigate.activehike

import com.glancemap.glancemapwearos.data.repository.SettingsRepository
import com.glancemap.glancemapwearos.presentation.features.recording.TraceRecordingUiState
import com.glancemap.glancemapwearos.presentation.features.recording.dashboard.RecordingDashboardStatisticsCache
import com.glancemap.glancemapwearos.presentation.features.recording.toRecordingPresentationState
import com.glancemap.shared.transfer.ActiveHikePhase
import com.glancemap.shared.transfer.ActiveHikeRecordingState
import com.glancemap.shared.transfer.ActiveHikeSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WatchActiveHikeDashboardTest {
    @Test
    fun `the phone gets the watch pages in watch order`() {
        val dashboard = idle.withWatchDashboard(settings, null, RecordingDashboardStatisticsCache(), NOW).dashboard

        assertEquals(
            listOf(
                settings.recordingSlots.take(4),
                settings.recordingSlots.drop(4),
            ),
            dashboard?.recordingPages,
        )
        assertEquals(listOf(settings.guidanceSlots), dashboard?.guidancePages)
        assertNull(dashboard?.recording)
        assertTrue(dashboard?.recordingValues.orEmpty().isEmpty())
    }

    @Test
    fun `a running recording sends the value behind each tile`() {
        val dashboard = withRecording(recording).dashboard

        assertEquals(ActiveHikeRecordingState.RUNNING, dashboard?.recording)
        assertEquals(SettingsRepository.ACTIVITY_PROFILE_HIKE, dashboard?.activityProfile)
        assertEquals(1_200.0, dashboard?.recordingValues?.get(SettingsRepository.RECORDING_METRIC_DISTANCE)?.value)
        assertEquals(
            900.0,
            dashboard?.recordingValues?.get(SettingsRepository.RECORDING_METRIC_DURATION)?.value,
        )
    }

    @Test
    fun `a tile the watch shows as empty has no value`() {
        val values =
            withRecording(
                recording.copy(distanceSource = SettingsRepository.RECORDING_SOURCE_DISABLED),
            ).dashboard?.recordingValues

        val distance = values?.get(SettingsRepository.RECORDING_METRIC_DISTANCE)
        assertNull(distance?.value)
        assertFalse(distance?.bluetooth ?: true)
        assertNull(values?.get(SettingsRepository.RECORDING_METRIC_HEART_RATE)?.value)
    }

    @Test
    fun `a running recording sends every metric the watch records, not only the dashboard tiles`() {
        val values = withRecording(recording).dashboard?.recordingValues.orEmpty()

        assertEquals(settings.recordingSlots, values.keys.take(settings.recordingSlots.size))
        assertTrue(SettingsRepository.RECORDING_METRIC_CALORIES in values)
        assertTrue(SettingsRepository.RECORDING_METRIC_CURRENT_ELEVATION in values)
        assertTrue(SettingsRepository.RECORDING_METRIC_MAX_HEART_RATE in values)
    }

    @Test
    fun `the recording's sensor readings reach the phone, which the presentation state would drop`() {
        val withSensors = recording.copy(heartRateBpm = 62, barometricPressureHpa = 1_016.3)

        val values = withRecording(withSensors).dashboard?.recordingValues.orEmpty()
        val presented = withRecording(withSensors.toRecordingPresentationState()).dashboard?.recordingValues.orEmpty()

        assertEquals(62.0, values[SettingsRepository.RECORDING_METRIC_HEART_RATE]?.value)
        assertEquals(62.0, values[SettingsRepository.RECORDING_METRIC_MAX_HEART_RATE]?.value)
        assertEquals(1_016.3, values[SettingsRepository.RECORDING_METRIC_BAROMETRIC_PRESSURE]?.value)
        // Why the publisher sends the view model's full uiState, as a request's reply does.
        assertNull(presented[SettingsRepository.RECORDING_METRIC_HEART_RATE]?.value)
        assertNull(presented[SettingsRepository.RECORDING_METRIC_BAROMETRIC_PRESSURE]?.value)
    }

    @Test
    fun `a bike recording leaves out the metrics a bike dashboard cannot show`() {
        val ids = phoneRecordingMetricIds(emptyList(), SettingsRepository.ACTIVITY_PROFILE_BIKE)

        assertFalse(SettingsRepository.RECORDING_METRIC_STEPS in ids)
        assertFalse(SettingsRepository.RECORDING_METRIC_CURRENT_PACE in ids)
        assertTrue(SettingsRepository.RECORDING_METRIC_POWER in ids)
        assertTrue(SettingsRepository.RECORDING_METRIC_CALORIES in ids)
    }

    @Test
    fun `a paused recording is reported as paused`() {
        val paused = recording.copy(paused = true, pausedAtMillis = NOW)

        assertEquals(ActiveHikeRecordingState.PAUSED, withRecording(paused).dashboard?.recording)
    }

    private fun withRecording(state: TraceRecordingUiState): ActiveHikeSnapshot {
        val cache = RecordingDashboardStatisticsCache()
        return idle.withWatchDashboard(settings, state, cache, NOW)
    }

    private companion object {
        const val NOW = 10_000_000L
        val settings =
            WatchDashboardSettings(
                recordingSlots =
                    listOf(
                        SettingsRepository.RECORDING_METRIC_DISTANCE,
                        SettingsRepository.RECORDING_METRIC_ELEVATION_GAIN,
                        SettingsRepository.RECORDING_METRIC_ELEVATION_LOSS,
                        SettingsRepository.RECORDING_METRIC_DURATION,
                        SettingsRepository.RECORDING_METRIC_HEART_RATE,
                    ),
                guidanceSlots = SettingsRepository.DEFAULT_TURN_BY_TURN_DASHBOARD_METRICS,
                userWeightKg = SettingsRepository.DEFAULT_USER_WEIGHT_KG,
                backpackWeightKg = SettingsRepository.DEFAULT_BACKPACK_WEIGHT_KG,
                bikeWeightKg = SettingsRepository.DEFAULT_BIKE_WEIGHT_KG,
            )
        val recording =
            TraceRecordingUiState(active = true, distanceMeters = 1_200.0, startedAtMillis = NOW - 900_000L)
        val idle =
            ActiveHikeSnapshot(
                phase = ActiveHikePhase.IDLE,
                routeId = null,
                routeTitle = null,
                distanceFromStartMeters = null,
                distanceRemainingMeters = null,
                progressFraction = null,
                estimatedRemainingSeconds = null,
                remainingAscentMeters = null,
                remainingDescentMeters = null,
                offRoute = false,
                recordedAtEpochMillis = NOW,
            )
    }
}
