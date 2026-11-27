package com.glancemap.glancemapwearos.presentation.features.recording.dashboard

import com.glancemap.glancemapwearos.data.repository.SettingsRepository
import com.glancemap.shared.transfer.ActiveHikeMetricValue

/**
 * The value behind one watch dashboard tile, unformatted for the phone: metres, seconds, metres per
 * second (pace tiles carry their speed), bpm, steps, cadence, watts, hPa or kcal.
 *
 * It is null whenever the watch tile shows "--" (no reading, or a source turned off), and keeps the
 * tile's Bluetooth mark, so the phone shows the same thing as the watch.
 */
internal fun recordingMetricPhoneValue(
    metricId: String,
    snapshot: RecordingDashboardSnapshot,
): ActiveHikeMetricValue {
    val shown = formattedRecordingMetric(metricId, snapshot, isMetric = true)
    val value =
        recordingMetricRawValue(metricId, snapshot)
            ?.takeIf { shown.value != NO_VALUE && it.isFinite() }
    return ActiveHikeMetricValue(value = value, bluetooth = value != null && shown.bluetooth)
}

@Suppress("CyclomaticComplexMethod") // One branch per metric id, as in formattedRecordingMetric.
private fun recordingMetricRawValue(
    metricId: String,
    snapshot: RecordingDashboardSnapshot,
): Double? =
    with(snapshot) {
        when (metricId) {
            SettingsRepository.RECORDING_METRIC_DISTANCE -> distanceMeters
            SettingsRepository.RECORDING_METRIC_TOTAL_TIME -> totalDurationSeconds
            SettingsRepository.RECORDING_METRIC_DURATION -> durationSeconds
            SettingsRepository.RECORDING_METRIC_ELEVATION_GAIN -> elevationGainMeters
            SettingsRepository.RECORDING_METRIC_ELEVATION_LOSS -> elevationLossMeters
            SettingsRepository.RECORDING_METRIC_CURRENT_ELEVATION -> currentElevationMeters
            SettingsRepository.RECORDING_METRIC_CURRENT_SPEED,
            SettingsRepository.RECORDING_METRIC_CURRENT_PACE,
            -> currentSpeedMps?.toDouble()
            SettingsRepository.RECORDING_METRIC_AVERAGE_SPEED,
            SettingsRepository.RECORDING_METRIC_AVERAGE_PACE,
            -> averageSpeedMps
            SettingsRepository.RECORDING_METRIC_MAX_SPEED,
            SettingsRepository.RECORDING_METRIC_MAX_PACE,
            -> fastestSpeedMps
            SettingsRepository.RECORDING_METRIC_HEART_RATE -> heartRateBpm?.toDouble()
            SettingsRepository.RECORDING_METRIC_MAX_HEART_RATE -> maxHeartRateBpm?.toDouble()
            SettingsRepository.RECORDING_METRIC_STEPS -> stepCount?.toDouble()
            SettingsRepository.RECORDING_METRIC_CADENCE -> cadenceSpm?.toDouble()
            SettingsRepository.RECORDING_METRIC_AVERAGE_CADENCE -> averageCadenceSpm?.toDouble()
            SettingsRepository.RECORDING_METRIC_MAX_CADENCE -> maxCadenceSpm?.toDouble()
            SettingsRepository.RECORDING_METRIC_POWER -> powerWatts?.toDouble()
            SettingsRepository.RECORDING_METRIC_AVERAGE_POWER -> averagePowerWatts?.toDouble()
            SettingsRepository.RECORDING_METRIC_MAX_POWER -> maxPowerWatts?.toDouble()
            SettingsRepository.RECORDING_METRIC_BAROMETRIC_PRESSURE -> barometricPressureHpa
            SettingsRepository.RECORDING_METRIC_CALORIES -> calorieEstimate.grossKcal
            SettingsRepository.RECORDING_METRIC_ACTIVE_CALORIES -> calorieEstimate.activeKcal
            SettingsRepository.RECORDING_METRIC_RESTING_CALORIES -> calorieEstimate.restingKcal
            else -> null
        }
    }

private const val NO_VALUE = "--"
