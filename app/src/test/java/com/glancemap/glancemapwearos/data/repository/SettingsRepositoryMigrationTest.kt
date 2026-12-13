package com.glancemap.glancemapwearos.data.repository

import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.mutablePreferencesOf
import com.glancemap.glancemapwearos.data.repository.SettingsRepositoryImpl.Companion.gpsUsageTimingFromPreferences
import com.glancemap.glancemapwearos.data.repository.SettingsRepositoryImpl.Companion.recordingProgressVibrationSettingsFor
import com.glancemap.glancemapwearos.data.repository.SettingsRepositoryImpl.Companion.sanitizeRecordingAutoPauseMode
import com.glancemap.glancemapwearos.data.repository.SettingsRepositoryImpl.Companion.sanitizeTurnByTurnScreenOffGpsIntervalSeconds
import com.glancemap.glancemapwearos.data.repository.SettingsRepositoryImpl.PrefKeys
import com.glancemap.trailcore.recording.RecordingSettings
import org.junit.Assert.assertEquals
import org.junit.Test

private const val TBT_SCREEN_OFF_DEFAULT = SettingsRepository.DEFAULT_TURN_BY_TURN_SCREEN_OFF_GPS_INTERVAL_SECONDS
private const val DISABLED = SettingsRepository.RECORDING_SAMPLE_INTERVAL_DISABLED_SECONDS
private const val ADAPTIVE = SettingsRepository.GPS_INTERVAL_ADAPTIVE_SCREEN_OFF_SECONDS
private const val SAME_AS_SCREEN_ON = SettingsRepository.GPS_INTERVAL_SAME_AS_SCREEN_ON_SECONDS
private const val HIKE = SettingsRepository.ACTIVITY_PROFILE_HIKE
private const val BIKE = SettingsRepository.ACTIVITY_PROFILE_BIKE

/**
 * Pins how stored settings from older app versions are read today. These functions run on every
 * settings read, so a change here silently changes what existing watches do after an update.
 */
class SettingsRepositoryMigrationTest {
    @Test
    fun turnByTurnScreenOffKeepsAnyExplicitModernCadenceOverTheLegacyBoolean() {
        val modernValues =
            listOf(
                DISABLED,
                ADAPTIVE,
                SAME_AS_SCREEN_ON,
                1,
                60,
                90,
                120,
            )
        modernValues.forEach { seconds ->
            listOf(true, false).forEach { legacyEnabled ->
                val prefs =
                    mutablePreferencesOf(
                        PrefKeys.TURN_BY_TURN_SCREEN_OFF_GPS_INTERVAL_SECONDS to seconds,
                        PrefKeys.TURN_BY_TURN_GPS_IN_AMBIENT_MODE to legacyEnabled,
                    )
                assertEquals("seconds=$seconds legacy=$legacyEnabled", seconds, screenOff(prefs))
            }
        }
    }

    @Test
    fun turnByTurnScreenOffMigratesTheLegacyBooleanWhenNoValidModernCadenceIsStored() {
        assertEquals(
            ADAPTIVE,
            screenOff(mutablePreferencesOf(PrefKeys.TURN_BY_TURN_GPS_IN_AMBIENT_MODE to true)),
        )
        assertEquals(
            DISABLED,
            screenOff(mutablePreferencesOf(PrefKeys.TURN_BY_TURN_GPS_IN_AMBIENT_MODE to false)),
        )
        // A stored cadence the app no longer offers is ignored in favour of the legacy boolean.
        listOf(61, -3, 121, Int.MAX_VALUE).forEach { unsupported ->
            val prefs =
                mutablePreferencesOf(
                    PrefKeys.TURN_BY_TURN_SCREEN_OFF_GPS_INTERVAL_SECONDS to unsupported,
                    PrefKeys.TURN_BY_TURN_GPS_IN_AMBIENT_MODE to false,
                )
            assertEquals(
                "unsupported=$unsupported",
                DISABLED,
                screenOff(prefs),
            )
        }
    }

    @Test
    fun turnByTurnScreenOffFallsBackToTheAdaptiveDefaultWithoutAnyStoredValue() {
        assertEquals(TBT_SCREEN_OFF_DEFAULT, screenOff(emptyPreferences()))
        assertEquals(
            TBT_SCREEN_OFF_DEFAULT,
            screenOff(mutablePreferencesOf(PrefKeys.TURN_BY_TURN_SCREEN_OFF_GPS_INTERVAL_SECONDS to 61)),
        )
        assertEquals(
            ADAPTIVE,
            TBT_SCREEN_OFF_DEFAULT,
        )
    }

    @Test
    fun gpsUsageTimingHonoursTheLegacyTurnByTurnBoolean() {
        val legacyOff = mutablePreferencesOf(PrefKeys.TURN_BY_TURN_GPS_IN_AMBIENT_MODE to false)
        val legacyOn = mutablePreferencesOf(PrefKeys.TURN_BY_TURN_GPS_IN_AMBIENT_MODE to true)
        val modernWins =
            mutablePreferencesOf(
                PrefKeys.TURN_BY_TURN_GPS_IN_AMBIENT_MODE to false,
                PrefKeys.TURN_BY_TURN_SCREEN_OFF_GPS_INTERVAL_SECONDS to ADAPTIVE,
            )

        listOf(legacyOff, legacyOn, modernWins, emptyPreferences()).forEach { prefs ->
            assertEquals(screenOff(prefs), gpsUsageTimingFromPreferences(prefs, HIKE).turnByTurnScreenOffSeconds)
        }
        assertEquals(DISABLED, gpsUsageTimingFromPreferences(legacyOff, HIKE).turnByTurnScreenOffSeconds)
        // No preset disables screen-off turn-by-turn GPS, so the old "off" choice reads as Custom.
        assertEquals(
            SettingsRepository.GPS_USAGE_PROFILE_CUSTOM,
            inferGpsUsageProfile(HIKE, gpsUsageTimingFromPreferences(legacyOff, HIKE)),
        )
    }

    @Test
    fun gpsUsageTimingUsesProfileDefaultsForMissingOrUnsupportedValues() {
        listOf(HIKE, BIKE).forEach { profile ->
            val balanced = gpsUsageTiming(RecordingSettings.GPS_USAGE_PROFILE_BALANCED, profile)
            val unsupported =
                mutablePreferencesOf(
                    PrefKeys.RECORDING_SAMPLE_INTERVAL_SECONDS to 0,
                    PrefKeys.RECORDING_SCREEN_OFF_SAMPLE_INTERVAL_SECONDS to 61,
                    PrefKeys.TURN_BY_TURN_GPS_INTERVAL_SECONDS to 200,
                )
            listOf(emptyPreferences(), unsupported).forEach { prefs ->
                val timing = gpsUsageTimingFromPreferences(prefs, profile)
                assertEquals(balanced.recordingScreenOnSeconds, timing.recordingScreenOnSeconds)
                assertEquals(balanced.recordingScreenOffSeconds, timing.recordingScreenOffSeconds)
                assertEquals(balanced.turnByTurnScreenOnSeconds, timing.turnByTurnScreenOnSeconds)
            }
        }
        val explicit =
            mutablePreferencesOf(
                PrefKeys.RECORDING_SAMPLE_INTERVAL_SECONDS to 7,
                PrefKeys.RECORDING_SCREEN_OFF_SAMPLE_INTERVAL_SECONDS to SAME_AS_SCREEN_ON,
                PrefKeys.TURN_BY_TURN_GPS_INTERVAL_SECONDS to DISABLED,
            )
        val timing = gpsUsageTimingFromPreferences(explicit, HIKE)
        assertEquals(7, timing.recordingScreenOnSeconds)
        assertEquals(SAME_AS_SCREEN_ON, timing.recordingScreenOffSeconds)
        assertEquals(DISABLED, timing.turnByTurnScreenOnSeconds)
    }

    @Test
    fun autoPauseModeMigratesTheSharedLegacyModePerProfile() {
        val hike = HIKE
        val bike = BIKE
        val off = SettingsRepository.RECORDING_AUTO_PAUSE_OFF
        val always = SettingsRepository.RECORDING_AUTO_PAUSE_ALWAYS
        val bikeOnly = SettingsRepository.RECORDING_AUTO_PAUSE_BIKE_ONLY

        assertEquals(always, sanitizeRecordingAutoPauseMode(null, bikeOnly, bike))
        assertEquals(off, sanitizeRecordingAutoPauseMode(null, bikeOnly, hike))
        assertEquals(always, sanitizeRecordingAutoPauseMode(null, always, hike))
        assertEquals(always, sanitizeRecordingAutoPauseMode(null, always, bike))
        assertEquals(off, sanitizeRecordingAutoPauseMode(null, off, bike))
        assertEquals(off, sanitizeRecordingAutoPauseMode(null, null, bike))
        assertEquals(off, sanitizeRecordingAutoPauseMode(null, "garbage", bike))
    }

    @Test
    fun autoPauseModeStoredPerProfileWinsEvenWhenUnsupported() {
        val bike = BIKE
        val off = SettingsRepository.RECORDING_AUTO_PAUSE_OFF
        val always = SettingsRepository.RECORDING_AUTO_PAUSE_ALWAYS

        assertEquals(off, sanitizeRecordingAutoPauseMode(off, always, bike))
        assertEquals(always, sanitizeRecordingAutoPauseMode(always, off, bike))
        // An unsupported per-profile value becomes the default; the legacy mode is not consulted.
        assertEquals(off, sanitizeRecordingAutoPauseMode("garbage", always, bike))
        // BIKE_ONLY is migrated only from the shared legacy key; stored per profile it reads as OFF.
        assertEquals(
            off,
            sanitizeRecordingAutoPauseMode(SettingsRepository.RECORDING_AUTO_PAUSE_BIKE_ONLY, always, bike),
        )
    }

    @Test
    fun progressVibrationMigratesEachLegacyModeToSeparateSettings() {
        val expected =
            mapOf(
                SettingsRepository.RECORDING_PROGRESS_VIBRATION_DISTANCE_500_METERS to
                    RecordingProgressVibrationSettings(distanceEnabled = true, distanceMeters = 500),
                SettingsRepository.RECORDING_PROGRESS_VIBRATION_DISTANCE_1_KILOMETER to
                    RecordingProgressVibrationSettings(distanceEnabled = true, distanceMeters = 1_000),
                SettingsRepository.RECORDING_PROGRESS_VIBRATION_DISTANCE_2_KILOMETERS to
                    RecordingProgressVibrationSettings(distanceEnabled = true, distanceMeters = 2_000),
                SettingsRepository.RECORDING_PROGRESS_VIBRATION_DISTANCE_5_KILOMETERS to
                    RecordingProgressVibrationSettings(distanceEnabled = true, distanceMeters = 5_000),
                SettingsRepository.RECORDING_PROGRESS_VIBRATION_TIME_15_MINUTES to
                    RecordingProgressVibrationSettings(timeEnabled = true, timeMinutes = 15),
                SettingsRepository.RECORDING_PROGRESS_VIBRATION_TIME_30_MINUTES to
                    RecordingProgressVibrationSettings(timeEnabled = true, timeMinutes = 30),
                SettingsRepository.RECORDING_PROGRESS_VIBRATION_TIME_60_MINUTES to
                    RecordingProgressVibrationSettings(timeEnabled = true, timeMinutes = 60),
                SettingsRepository.RECORDING_PROGRESS_VIBRATION_OFF to RecordingProgressVibrationSettings(),
                "garbage" to RecordingProgressVibrationSettings(),
            )
        expected.forEach { (legacyMode, settings) ->
            val hikePrefs = mutablePreferencesOf(PrefKeys.RECORDING_PROGRESS_VIBRATION_MODE_HIKE to legacyMode)
            assertEquals(legacyMode, settings, vibration(hikePrefs, HIKE))
            // Each profile reads only its own legacy key.
            assertEquals(
                RecordingProgressVibrationSettings(),
                vibration(hikePrefs, BIKE),
            )
        }
        assertEquals(RecordingProgressVibrationSettings(), vibration(emptyPreferences(), HIKE))
    }

    @Test
    fun progressVibrationModernFieldsOverrideTheLegacyModeOneByOne() {
        val prefs =
            mutablePreferencesOf(
                PrefKeys.RECORDING_PROGRESS_VIBRATION_MODE_BIKE to
                    SettingsRepository.RECORDING_PROGRESS_VIBRATION_DISTANCE_2_KILOMETERS,
                PrefKeys.RECORDING_PROGRESS_VIBRATION_TIME_ENABLED_BIKE to true,
                PrefKeys.RECORDING_PROGRESS_VIBRATION_TIME_MINUTES_BIKE to 45,
            )

        assertEquals(
            RecordingProgressVibrationSettings(
                distanceEnabled = true,
                distanceMeters = 2_000,
                timeEnabled = true,
                timeMinutes = 45,
            ),
            vibration(prefs, BIKE),
        )
    }

    @Test
    fun progressVibrationSnapsStoredIntervalsIntoTheOfferedRange() {
        val cases =
            listOf(
                // distance meters to time minutes, then the expected snapped pair
                Triple(0, 0, 50 to 1),
                Triple(-500, -5, 50 to 1),
                Triple(1_250, 12, 1_000 to 10),
                Triple(1_251, 13, 1_500 to 15),
                Triple(99_999, 999, 10_000 to 120),
            )
        cases.forEach { (meters, minutes, expected) ->
            val prefs =
                mutablePreferencesOf(
                    PrefKeys.RECORDING_PROGRESS_VIBRATION_DISTANCE_METERS_HIKE to meters,
                    PrefKeys.RECORDING_PROGRESS_VIBRATION_TIME_MINUTES_HIKE to minutes,
                )
            val settings = vibration(prefs, HIKE)
            assertEquals("meters=$meters minutes=$minutes", expected, settings.distanceMeters to settings.timeMinutes)
        }
    }

    private fun screenOff(prefs: Preferences): Int = sanitizeTurnByTurnScreenOffGpsIntervalSeconds(prefs)

    private fun vibration(
        prefs: Preferences,
        profile: String,
    ): RecordingProgressVibrationSettings = recordingProgressVibrationSettingsFor(prefs, profile)
}
