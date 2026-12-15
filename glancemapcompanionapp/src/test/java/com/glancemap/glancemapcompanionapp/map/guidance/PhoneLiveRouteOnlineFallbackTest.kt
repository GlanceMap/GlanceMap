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
    fun `turning online routing off in settings offers it again`() {
        preferences().setOnlineRoutingEnabled(true)
        preferences().setOnlineRoutingEnabled(false)

        val fallback = PhoneLiveRouteOnlineFallback(preferences())
        assertFalse(fallback.active)
        assertTrue(fallback.canOffer)
    }

    @Test
    fun `turning it on from live routing turns it on for GPX creation too`() {
        PhoneLiveRouteOnlineFallback(preferences()).enable()

        assertTrue(preferences().isOnlineRoutingEnabled())
    }

    @Test
    fun `a phone that never chose stays off, a hand-picked online or live fallback stays on`() {
        assertFalse(preferences().isOnlineRoutingEnabled())

        val handPicked = InMemorySharedPreferences()
        handPicked.edit().putBoolean("online_routing_enabled", true).apply()
        assertTrue(PhoneGeneralSettingsPreferences(handPicked) { true }.isOnlineRoutingEnabled())

        val liveFallback = InMemorySharedPreferences()
        liveFallback.edit().putBoolean("live_route_online_fallback_enabled", true).apply()
        assertTrue(PhoneGeneralSettingsPreferences(liveFallback) { true }.isOnlineRoutingEnabled())

        val liveWithoutOnline = InMemorySharedPreferences()
        liveWithoutOnline
            .edit()
            .putBoolean("online_routing_enabled", false)
            .putBoolean("live_route_online_fallback_enabled", true)
            .apply()
        assertFalse(PhoneGeneralSettingsPreferences(liveWithoutOnline) { true }.isOnlineRoutingEnabled())
    }
}
