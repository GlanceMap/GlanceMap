package com.glancemap.glancemapwearos.data.repository

import androidx.datastore.core.DataMigration
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey

/** Settings keys shared by [SettingsRepositoryImpl] and the GPS profile migration. */
internal object GpsUsagePreferenceKeys {
    val PROFILE = stringPreferencesKey("gps_usage_profile")
    val RECORDING_SCREEN_ON_SECONDS = intPreferencesKey("recording_sample_interval_seconds")
    val RECORDING_SCREEN_OFF_SECONDS = intPreferencesKey("recording_screen_off_sample_interval_seconds")
    val TURN_BY_TURN_SCREEN_ON_SECONDS = intPreferencesKey("turn_by_turn_gps_interval_seconds")
    val TURN_BY_TURN_SCREEN_OFF_SECONDS = intPreferencesKey("turn_by_turn_screen_off_gps_interval_seconds")
    val TURN_BY_TURN_GPS_IN_AMBIENT_MODE = booleanPreferencesKey("turn_by_turn_gps_in_ambient_mode")
    val ACTIVITY_PROFILE = stringPreferencesKey("activity_profile")
    val SCHEMA_VERSION = intPreferencesKey("gps_usage_profile_schema_version")
}

/** Version 2: Balanced dropped, Best trace (1 s / 1 s) is the default, screen on is 1 s. */
internal const val GPS_USAGE_PROFILE_SCHEMA_VERSION = 2

/**
 * One-time move from the version 1 profiles (Balanced default 3/10 s hike, 1/5 s bike; Best
 * trace 1/3 s; Long battery 5/20 s hike, 3/10 s bike) to version 2.
 *
 * - A saved or inferred Balanced or Best trace choice gets Best trace; Long battery gets the new
 *   Long battery timing.
 * - Custom timings stay as they are; unset rows are written with their version 1 defaults so the
 *   new defaults do not change a Custom setup.
 */
internal fun migrateGpsUsageProfilePreferences(preferences: MutablePreferences) {
    val activityProfile = preferences[GpsUsagePreferenceKeys.ACTIVITY_PROFILE].orEmpty()
    val legacyTiming = legacyGpsUsageTimingFromPreferences(preferences, activityProfile)
    val targetProfile =
        when (preferences[GpsUsagePreferenceKeys.PROFILE]) {
            SettingsRepository.GPS_USAGE_PROFILE_CUSTOM -> null
            SettingsRepository.GPS_USAGE_PROFILE_BALANCED,
            SettingsRepository.GPS_USAGE_PROFILE_BEST_TRACE,
            -> SettingsRepository.GPS_USAGE_PROFILE_BEST_TRACE
            SettingsRepository.GPS_USAGE_PROFILE_LONG_BATTERY -> SettingsRepository.GPS_USAGE_PROFILE_LONG_BATTERY
            else -> inferLegacyGpsUsageProfile(legacyTiming, activityProfile)
        }
    if (targetProfile != null) {
        preferences.writeGpsUsageTiming(gpsUsageTiming(targetProfile, activityProfile))
        preferences[GpsUsagePreferenceKeys.PROFILE] = targetProfile
    } else {
        preferences.writeGpsUsageTiming(legacyTiming)
        preferences[GpsUsagePreferenceKeys.PROFILE] = SettingsRepository.GPS_USAGE_PROFILE_CUSTOM
    }
    preferences[GpsUsagePreferenceKeys.SCHEMA_VERSION] = GPS_USAGE_PROFILE_SCHEMA_VERSION
}

internal object GpsUsageProfileDataMigration : DataMigration<Preferences> {
    override suspend fun shouldMigrate(currentData: Preferences): Boolean {
        val storedVersion = currentData[GpsUsagePreferenceKeys.SCHEMA_VERSION] ?: 0
        return storedVersion < GPS_USAGE_PROFILE_SCHEMA_VERSION
    }

    override suspend fun migrate(currentData: Preferences): Preferences {
        val preferences = currentData.toMutablePreferences()
        migrateGpsUsageProfilePreferences(preferences)
        return preferences.toPreferences()
    }

    override suspend fun cleanUp() = Unit
}

/** Writes the four timing rows the same way choosing a profile does. */
internal fun MutablePreferences.writeGpsUsageTiming(timing: GpsUsageTiming) {
    this[GpsUsagePreferenceKeys.RECORDING_SCREEN_ON_SECONDS] = timing.recordingScreenOnSeconds
    this[GpsUsagePreferenceKeys.RECORDING_SCREEN_OFF_SECONDS] = timing.recordingScreenOffSeconds
    this[GpsUsagePreferenceKeys.TURN_BY_TURN_SCREEN_ON_SECONDS] = timing.turnByTurnScreenOnSeconds
    this[GpsUsagePreferenceKeys.TURN_BY_TURN_SCREEN_OFF_SECONDS] = timing.turnByTurnScreenOffSeconds
    this[GpsUsagePreferenceKeys.TURN_BY_TURN_GPS_IN_AMBIENT_MODE] =
        timing.turnByTurnScreenOffSeconds != SettingsRepository.RECORDING_SAMPLE_INTERVAL_DISABLED_SECONDS
}

private fun legacyGpsUsageTimingFromPreferences(
    preferences: Preferences,
    activityProfile: String,
): GpsUsageTiming {
    val defaults = legacyGpsUsageTiming(SettingsRepository.GPS_USAGE_PROFILE_BALANCED, activityProfile)
    return GpsUsageTiming(
        recordingScreenOnSeconds =
            preferences[GpsUsagePreferenceKeys.RECORDING_SCREEN_ON_SECONDS] ?: defaults.recordingScreenOnSeconds,
        recordingScreenOffSeconds =
            preferences[GpsUsagePreferenceKeys.RECORDING_SCREEN_OFF_SECONDS] ?: defaults.recordingScreenOffSeconds,
        turnByTurnScreenOnSeconds =
            preferences[GpsUsagePreferenceKeys.TURN_BY_TURN_SCREEN_ON_SECONDS] ?: defaults.turnByTurnScreenOnSeconds,
        // Also reads the older on/off boolean, so a saved "off" stays off as a Custom timing.
        turnByTurnScreenOffSeconds = sanitizeTurnByTurnScreenOffGpsIntervalSeconds(preferences),
    )
}

private fun inferLegacyGpsUsageProfile(
    timing: GpsUsageTiming,
    activityProfile: String,
): String? =
    when (timing) {
        legacyGpsUsageTiming(SettingsRepository.GPS_USAGE_PROFILE_BALANCED, activityProfile),
        legacyGpsUsageTiming(SettingsRepository.GPS_USAGE_PROFILE_BEST_TRACE, activityProfile),
        -> SettingsRepository.GPS_USAGE_PROFILE_BEST_TRACE
        legacyGpsUsageTiming(SettingsRepository.GPS_USAGE_PROFILE_LONG_BATTERY, activityProfile) ->
            SettingsRepository.GPS_USAGE_PROFILE_LONG_BATTERY
        else -> null
    }

/** Version 1 profile timings, kept only to recognise saved settings. */
private fun legacyGpsUsageTiming(
    usageProfile: String,
    activityProfile: String,
): GpsUsageTiming {
    val bike = activityProfile == SettingsRepository.ACTIVITY_PROFILE_BIKE
    val adaptive = SettingsRepository.GPS_INTERVAL_ADAPTIVE_SCREEN_OFF_SECONDS
    return when (usageProfile) {
        SettingsRepository.GPS_USAGE_PROFILE_BEST_TRACE -> GpsUsageTiming(1, 3, 1, adaptive)
        SettingsRepository.GPS_USAGE_PROFILE_LONG_BATTERY ->
            if (bike) GpsUsageTiming(3, 10, 3, adaptive) else GpsUsageTiming(5, 20, 5, adaptive)
        else -> if (bike) GpsUsageTiming(1, 5, 1, adaptive) else GpsUsageTiming(3, 10, 3, adaptive)
    }
}
