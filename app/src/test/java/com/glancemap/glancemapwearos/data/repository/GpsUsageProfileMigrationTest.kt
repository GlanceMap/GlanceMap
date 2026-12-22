package com.glancemap.glancemapwearos.data.repository

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.mutablePreferencesOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GpsUsageProfileMigrationTest {
    private val adaptive = SettingsRepository.GPS_INTERVAL_ADAPTIVE_SCREEN_OFF_SECONDS

    @Test
    fun savedBalancedMovesToBestTrace() {
        val prefs = storedTiming(SettingsRepository.GPS_USAGE_PROFILE_BALANCED, GpsUsageTiming(3, 10, 3, adaptive))

        migrateGpsUsageProfilePreferences(prefs)

        assertProfile(prefs, SettingsRepository.GPS_USAGE_PROFILE_BEST_TRACE, GpsUsageTiming(1, 1, 1, adaptive))
    }

    @Test
    fun savedBikeBalancedMovesToBestTrace() {
        val prefs = storedTiming(SettingsRepository.GPS_USAGE_PROFILE_BALANCED, GpsUsageTiming(1, 5, 1, adaptive))
        prefs[GpsUsagePreferenceKeys.ACTIVITY_PROFILE] = SettingsRepository.ACTIVITY_PROFILE_BIKE

        migrateGpsUsageProfilePreferences(prefs)

        assertProfile(prefs, SettingsRepository.GPS_USAGE_PROFILE_BEST_TRACE, GpsUsageTiming(1, 1, 1, adaptive))
    }

    @Test
    fun savedBestTraceGetsOneSecondScreenOff() {
        val prefs = storedTiming(SettingsRepository.GPS_USAGE_PROFILE_BEST_TRACE, GpsUsageTiming(1, 3, 1, adaptive))

        migrateGpsUsageProfilePreferences(prefs)

        assertProfile(prefs, SettingsRepository.GPS_USAGE_PROFILE_BEST_TRACE, GpsUsageTiming(1, 1, 1, adaptive))
    }

    @Test
    fun savedLongBatteryGetsOneSecondScreenOn() {
        val prefs =
            storedTiming(SettingsRepository.GPS_USAGE_PROFILE_LONG_BATTERY, GpsUsageTiming(5, 20, 5, adaptive))

        migrateGpsUsageProfilePreferences(prefs)

        assertProfile(prefs, SettingsRepository.GPS_USAGE_PROFILE_LONG_BATTERY, GpsUsageTiming(1, 20, 1, adaptive))
    }

    @Test
    fun untouchedSettingsGetBestTrace() {
        val prefs = mutablePreferencesOf()

        migrateGpsUsageProfilePreferences(prefs)

        assertProfile(prefs, SettingsRepository.GPS_USAGE_PROFILE_BEST_TRACE, GpsUsageTiming(1, 1, 1, adaptive))
    }

    @Test
    fun unnamedOldLongBatteryTimingIsRecognised() {
        val prefs = storedTiming(profile = null, timing = GpsUsageTiming(5, 20, 5, adaptive))

        migrateGpsUsageProfilePreferences(prefs)

        assertProfile(prefs, SettingsRepository.GPS_USAGE_PROFILE_LONG_BATTERY, GpsUsageTiming(1, 20, 1, adaptive))
    }

    @Test
    fun customTimingsStayAndUnsetRowsKeepOldDefaults() {
        val prefs = mutablePreferencesOf()
        prefs[GpsUsagePreferenceKeys.PROFILE] = SettingsRepository.GPS_USAGE_PROFILE_CUSTOM
        prefs[GpsUsagePreferenceKeys.RECORDING_SCREEN_OFF_SECONDS] = 30

        migrateGpsUsageProfilePreferences(prefs)

        assertProfile(prefs, SettingsRepository.GPS_USAGE_PROFILE_CUSTOM, GpsUsageTiming(3, 30, 3, adaptive))
    }

    @Test
    fun oldScreenOffGuidanceOffStaysOff() {
        val prefs = mutablePreferencesOf(GpsUsagePreferenceKeys.TURN_BY_TURN_GPS_IN_AMBIENT_MODE to false)

        migrateGpsUsageProfilePreferences(prefs)

        assertProfile(
            prefs,
            SettingsRepository.GPS_USAGE_PROFILE_CUSTOM,
            GpsUsageTiming(3, 10, 3, SettingsRepository.RECORDING_SAMPLE_INTERVAL_DISABLED_SECONDS),
        )
        assertEquals(false, prefs[GpsUsagePreferenceKeys.TURN_BY_TURN_GPS_IN_AMBIENT_MODE])
    }

    @Test
    fun oldScreenOffGuidanceOnGetsBestTrace() {
        val prefs = mutablePreferencesOf(GpsUsagePreferenceKeys.TURN_BY_TURN_GPS_IN_AMBIENT_MODE to true)

        migrateGpsUsageProfilePreferences(prefs)

        assertProfile(prefs, SettingsRepository.GPS_USAGE_PROFILE_BEST_TRACE, GpsUsageTiming(1, 1, 1, adaptive))
    }

    @Test
    fun unnamedUnknownTimingBecomesCustomUnchanged() {
        val prefs = storedTiming(profile = null, timing = GpsUsageTiming(2, 7, 2, 8))

        migrateGpsUsageProfilePreferences(prefs)

        assertProfile(prefs, SettingsRepository.GPS_USAGE_PROFILE_CUSTOM, GpsUsageTiming(2, 7, 2, 8))
    }

    @Test
    fun dataMigrationRunsOnce() =
        runTest {
            assertTrue(GpsUsageProfileDataMigration.shouldMigrate(emptyPreferences()))
            val migrated = GpsUsageProfileDataMigration.migrate(emptyPreferences())
            assertEquals(GPS_USAGE_PROFILE_SCHEMA_VERSION, migrated[GpsUsagePreferenceKeys.SCHEMA_VERSION])
            assertFalse(GpsUsageProfileDataMigration.shouldMigrate(migrated))
        }

    private fun storedTiming(
        profile: String?,
        timing: GpsUsageTiming,
    ): MutablePreferences =
        mutablePreferencesOf().apply {
            profile?.let { this[GpsUsagePreferenceKeys.PROFILE] = it }
            writeGpsUsageTiming(timing)
        }

    private fun assertProfile(
        prefs: MutablePreferences,
        profile: String,
        timing: GpsUsageTiming,
    ) {
        assertEquals(profile, prefs[GpsUsagePreferenceKeys.PROFILE])
        assertEquals(timing.recordingScreenOnSeconds, prefs[GpsUsagePreferenceKeys.RECORDING_SCREEN_ON_SECONDS])
        assertEquals(timing.recordingScreenOffSeconds, prefs[GpsUsagePreferenceKeys.RECORDING_SCREEN_OFF_SECONDS])
        assertEquals(timing.turnByTurnScreenOnSeconds, prefs[GpsUsagePreferenceKeys.TURN_BY_TURN_SCREEN_ON_SECONDS])
        assertEquals(timing.turnByTurnScreenOffSeconds, prefs[GpsUsagePreferenceKeys.TURN_BY_TURN_SCREEN_OFF_SECONDS])
        assertEquals(GPS_USAGE_PROFILE_SCHEMA_VERSION, prefs[GpsUsagePreferenceKeys.SCHEMA_VERSION])
    }
}
