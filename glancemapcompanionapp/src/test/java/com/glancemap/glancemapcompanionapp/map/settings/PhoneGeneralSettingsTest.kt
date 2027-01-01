package com.glancemap.glancemapcompanionapp.map.settings

import com.glancemap.glancemapcompanionapp.testing.InMemorySharedPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneGeneralSettingsTest {
    @Test
    fun defaultsMatchWatchMetricDefault() {
        assertTrue(PhoneGeneralSettings().isMetric)
    }

    @Test
    fun unitsCanSwitchToImperial() {
        assertFalse(PhoneGeneralSettings().copy(isMetric = false).isMetric)
    }

    @Test
    fun profileAndWeightsUseWatchCompatibleDefaultsAndBounds() {
        val defaults = PhoneGeneralSettings()
        assertEquals(PhoneActivityProfile.HIKE, defaults.recordingActivity)
        assertEquals(75f, defaults.userWeightKg, 0f)
        assertEquals(0f, defaults.backpackWeightKg, 0f)
        assertEquals(0f, defaults.luggageWeightKg, 0f)
        assertEquals(12f, defaults.bikeWeightKg, 0f)

        val normalized =
            defaults
                .copy(
                    userWeightKg = 1f,
                    backpackWeightKg = 100f,
                    luggageWeightKg = 100f,
                    bikeWeightKg = -1f,
                ).normalized()
        assertEquals(MIN_PHONE_USER_WEIGHT_KG, normalized.userWeightKg, 0f)
        assertEquals(MAX_PHONE_BACKPACK_WEIGHT_KG, normalized.backpackWeightKg, 0f)
        assertEquals(MAX_PHONE_LUGGAGE_WEIGHT_KG, normalized.luggageWeightKg, 0f)
        assertEquals(MIN_PHONE_BIKE_WEIGHT_KG, normalized.bikeWeightKg, 0f)
    }

    @Test
    fun theOneWeightOfOlderVersionsStaysTheBackpacksSoRidesCountItOnce() {
        val stored = InMemorySharedPreferences()
        stored.edit().putFloat("backpack_weight_kg", 8f).apply()
        val preferences = PhoneGeneralSettingsPreferences(stored) { true }

        val updated = preferences.load()
        assertEquals(8f, updated.backpackWeightKg, 0f)
        assertEquals(0f, updated.luggageWeightKg, 0f)

        preferences.save(updated.copy(luggageWeightKg = 12f))
        assertEquals(8f, preferences.load().backpackWeightKg, 0f)
        assertEquals(12f, preferences.load().luggageWeightKg, 0f)
    }

    @Test
    fun restingEnergyFollowsBodyWeightUntilTheHikerSetsTheirOwn() {
        val defaults = PhoneGeneralSettings(userWeightKg = 70f)
        // 1 kcal per kg per hour over 24 hours, as the day need has always used.
        assertEquals(1_680.0, defaults.estimatedRestingKcal(), 0.5)
        assertEquals(defaults.estimatedRestingKcal(), defaults.restingKcal(), 0.0)

        val own = defaults.copy(restingKcalPerDay = 1_500)
        assertEquals(1_500.0, own.restingKcal(), 0.0)
        assertEquals(MIN_PHONE_RESTING_KCAL, defaults.copy(restingKcalPerDay = 10).normalized().restingKcalPerDay)
        assertEquals(MAX_PHONE_RESTING_KCAL, defaults.copy(restingKcalPerDay = 99_999).normalized().restingKcalPerDay)
    }
}
