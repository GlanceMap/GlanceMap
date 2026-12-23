package com.glancemap.glancemapcompanionapp.map.settings

import com.glancemap.glancemapcompanionapp.map.render.PhoneOnlineMapSource
import com.glancemap.glancemapcompanionapp.map.render.countryCode
import com.glancemap.glancemapcompanionapp.testing.InMemorySharedPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneCountryOnlineMapsTest {
    private val done = InMemorySharedPreferences()
    private val settings = PhoneMapSettingsPreferences(InMemorySharedPreferences())
    private val french =
        listOf(
            PhoneOnlineMapSource.PLAN_IGN_V2,
            PhoneOnlineMapSource.IGN_ORTHOPHOTO,
            PhoneOnlineMapSource.IGN_TOPO_1950,
        )

    @Test
    fun theCountrysMapsAreOnAndFirstAndTheOthersAreUnchanged() {
        addCountryMapsOnce(done, settings, "fr")

        val loaded = settings.load()
        assertEquals(DEFAULT_HIDDEN_ONLINE_MAP_SOURCES - french.toSet(), loaded.hiddenOnlineSources)
        assertEquals(french + (PhoneOnlineMapSource.entries - french.toSet()), loaded.onlineSourceOrder)
    }

    @Test
    fun theUsersChoiceStandsAfterwards() {
        addCountryMapsOnce(done, settings, "FR")
        val chosen =
            settings.save(
                settings.load().copy(
                    hiddenOnlineSources = DEFAULT_HIDDEN_ONLINE_MAP_SOURCES,
                    onlineSourceOrder = PhoneOnlineMapSource.entries,
                ),
            )

        listOf("FR", "CH").forEach { addCountryMapsOnce(done, settings, it) }

        assertEquals(chosen, settings.load())
    }

    @Test
    fun aCountryWithoutItsOwnMapsKeepsTheDefaults() {
        addCountryMapsOnce(done, settings, "BE")
        assertEquals(DEFAULT_HIDDEN_ONLINE_MAP_SOURCES, settings.load().hiddenOnlineSources)
        assertEquals(PhoneOnlineMapSource.entries, settings.load().onlineSourceOrder)
    }

    @Test
    fun anUnknownCountryIsTriedAgainNextTime() {
        listOf(null, "").forEach { addCountryMapsOnce(done, settings, it) }
        addCountryMapsOnce(done, settings, "FR")
        assertEquals(french, settings.load().onlineSourceOrder.take(french.size))
    }

    @Test
    fun everyCountryWithNationalMapsHasAnEntry() {
        PhoneOnlineMapSource.entries.mapNotNull { it.countryCode }.toSet().forEach { country ->
            val maps = onlineMapsOfCountry(country)
            assertTrue(country, maps.isNotEmpty())
            assertTrue(country, maps.all { it.countryCode == country || it == PhoneOnlineMapSource.BKG_TOPPLUS_OPEN })
        }
    }
}
