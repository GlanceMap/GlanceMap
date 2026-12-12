package com.glancemap.glancemapcompanionapp.map.guidance

import com.glancemap.glancemapcompanionapp.map.settings.PhoneGeneralSettingsPreferences
import com.glancemap.glancemapcompanionapp.testing.InMemorySharedPreferences
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneLiveRouteOnlineFallbackTest {
    private val storage = InMemorySharedPreferences()

    private fun preferences() = PhoneGeneralSettingsPreferences(storage) { true }

    @Test
    fun `a first preview offers the fallback and stays offline`() {
        val fallback = PhoneLiveRouteOnlineFallback(preferences())

        assertFalse(fallback.active)
        assertTrue(fallback.canOffer)
    }

    @Test
    fun `enabling it from the card is remembered by the next preview`() {
        PhoneLiveRouteOnlineFallback(preferences()).enable()

        val next = PhoneLiveRouteOnlineFallback(preferences())
        assertTrue(next.active)
        assertFalse(next.canOffer)
    }

    @Test
    fun `turning it off in settings offers it again`() {
        preferences().setLiveRouteOnlineFallbackEnabled(true)
        preferences().setLiveRouteOnlineFallbackEnabled(false)

        val fallback = PhoneLiveRouteOnlineFallback(preferences())
        assertFalse(fallback.active)
        assertTrue(fallback.canOffer)
    }

    @Test
    fun `without online routing it neither goes online nor asks`() {
        preferences().setOnlineRoutingEnabled(false)
        preferences().setLiveRouteOnlineFallbackEnabled(true)

        val fallback = PhoneLiveRouteOnlineFallback(preferences())
        assertFalse(fallback.active)
        assertFalse(fallback.canOffer)
    }
}
