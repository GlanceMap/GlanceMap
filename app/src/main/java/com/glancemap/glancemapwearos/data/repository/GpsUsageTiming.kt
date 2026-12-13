package com.glancemap.glancemapwearos.data.repository

internal data class GpsUsageTiming(
    val recordingScreenOnSeconds: Int,
    val recordingScreenOffSeconds: Int,
    val turnByTurnScreenOnSeconds: Int,
    val turnByTurnScreenOffSeconds: Int,
)

/**
 * Profile timings. Screen on is always 1 s. Best trace is the default and matches the
 * `DEFAULT_*` interval constants. Long battery's screen-off values wait for battery run C
 * (`docs/location/gps-profiles-design.md`). Balanced (or any unknown value) maps to Best trace.
 */
internal fun gpsUsageTiming(
    usageProfile: String,
    activityProfile: String,
): GpsUsageTiming {
    val bike = activityProfile == SettingsRepository.ACTIVITY_PROFILE_BIKE
    return when (usageProfile) {
        SettingsRepository.GPS_USAGE_PROFILE_LONG_BATTERY ->
            GpsUsageTiming(
                recordingScreenOnSeconds = 1,
                recordingScreenOffSeconds = if (bike) 10 else 20,
                turnByTurnScreenOnSeconds = 1,
                turnByTurnScreenOffSeconds = SettingsRepository.GPS_INTERVAL_ADAPTIVE_SCREEN_OFF_SECONDS,
            )

        else ->
            GpsUsageTiming(
                recordingScreenOnSeconds =
                    if (bike) {
                        SettingsRepository.DEFAULT_BIKE_RECORDING_SAMPLE_INTERVAL_SECONDS
                    } else {
                        SettingsRepository.DEFAULT_RECORDING_SAMPLE_INTERVAL_SECONDS
                    },
                recordingScreenOffSeconds =
                    if (bike) {
                        SettingsRepository.DEFAULT_BIKE_RECORDING_SCREEN_OFF_SAMPLE_INTERVAL_SECONDS
                    } else {
                        SettingsRepository.DEFAULT_RECORDING_SCREEN_OFF_SAMPLE_INTERVAL_SECONDS
                    },
                turnByTurnScreenOnSeconds =
                    if (bike) {
                        SettingsRepository.DEFAULT_BIKE_TURN_BY_TURN_GPS_INTERVAL_SECONDS
                    } else {
                        SettingsRepository.DEFAULT_TURN_BY_TURN_GPS_INTERVAL_SECONDS
                    },
                turnByTurnScreenOffSeconds = SettingsRepository.DEFAULT_TURN_BY_TURN_SCREEN_OFF_GPS_INTERVAL_SECONDS,
            )
    }
}

internal fun inferGpsUsageProfile(
    activityProfile: String,
    timing: GpsUsageTiming,
): String =
    listOf(
        SettingsRepository.GPS_USAGE_PROFILE_BEST_TRACE,
        SettingsRepository.GPS_USAGE_PROFILE_LONG_BATTERY,
    ).firstOrNull { profile -> gpsUsageTiming(profile, activityProfile) == timing }
        ?: SettingsRepository.GPS_USAGE_PROFILE_CUSTOM
