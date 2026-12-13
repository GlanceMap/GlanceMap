package com.glancemap.glancemapwearos.data.repository

import org.junit.Assert.assertEquals
import org.junit.Test

class GpsUsageProfilesTest {
    private val adaptive = SettingsRepository.GPS_INTERVAL_ADAPTIVE_SCREEN_OFF_SECONDS

    @Test
    fun bestTraceIsTheDefaultAndUsesOneSecondEverywhere() {
        assertEquals(SettingsRepository.GPS_USAGE_PROFILE_BEST_TRACE, SettingsRepository.DEFAULT_GPS_USAGE_PROFILE)
        for (activity in listOf(SettingsRepository.ACTIVITY_PROFILE_HIKE, SettingsRepository.ACTIVITY_PROFILE_BIKE)) {
            assertEquals(
                GpsUsageTiming(1, 1, 1, adaptive),
                gpsUsageTiming(SettingsRepository.GPS_USAGE_PROFILE_BEST_TRACE, activity),
            )
        }
    }

    @Test
    fun longBatteryKeepsScreenOnLiveAndSlowsScreenOffRecording() {
        assertEquals(
            GpsUsageTiming(1, 20, 1, adaptive),
            gpsUsageTiming(SettingsRepository.GPS_USAGE_PROFILE_LONG_BATTERY, SettingsRepository.ACTIVITY_PROFILE_HIKE),
        )
        assertEquals(
            GpsUsageTiming(1, 10, 1, adaptive),
            gpsUsageTiming(SettingsRepository.GPS_USAGE_PROFILE_LONG_BATTERY, SettingsRepository.ACTIVITY_PROFILE_BIKE),
        )
    }

    @Test
    fun droppedBalancedMapsToBestTrace() {
        assertEquals(
            gpsUsageTiming(SettingsRepository.GPS_USAGE_PROFILE_BEST_TRACE, SettingsRepository.ACTIVITY_PROFILE_HIKE),
            gpsUsageTiming(SettingsRepository.GPS_USAGE_PROFILE_BALANCED, SettingsRepository.ACTIVITY_PROFILE_HIKE),
        )
    }

    @Test
    fun oldBalancedTimingIsNoLongerAProfile() {
        val profile =
            inferGpsUsageProfile(
                activityProfile = SettingsRepository.ACTIVITY_PROFILE_HIKE,
                timing = GpsUsageTiming(3, 10, 3, adaptive),
            )

        assertEquals(SettingsRepository.GPS_USAGE_PROFILE_CUSTOM, profile)
    }

    @Test
    fun unmatchedAdvancedTimingIsCustom() {
        val profile =
            inferGpsUsageProfile(
                activityProfile = SettingsRepository.ACTIVITY_PROFILE_HIKE,
                timing =
                    GpsUsageTiming(
                        recordingScreenOnSeconds = 2,
                        recordingScreenOffSeconds = 7,
                        turnByTurnScreenOnSeconds = 2,
                        turnByTurnScreenOffSeconds = 8,
                    ),
            )

        assertEquals(SettingsRepository.GPS_USAGE_PROFILE_CUSTOM, profile)
    }
}
