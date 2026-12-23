package com.glancemap.glancemapcompanionapp.map.settings

import com.glancemap.glancemapcompanionapp.map.render.PhoneOnlineMapRegion
import com.glancemap.glancemapcompanionapp.map.render.PhoneOnlineMapSource
import com.glancemap.glancemapcompanionapp.map.render.countryCode
import com.glancemap.glancemapcompanionapp.testing.InMemorySharedPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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
    private val bavarian = listOf(PhoneOnlineMapSource.BAYERN_TOPO, PhoneOnlineMapSource.BAYERN_ORTHOPHOTO)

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
    fun aRegionsMapsAreOnAndFirstWithoutTouchingTheOthers() {
        addCountryMapsOnce(done, settings, "DE")
        val before = settings.load()

        val added = settings.save(checkNotNull(addRegionalMapsOnce(done, before, PhoneOnlineMapRegion.BAVARIA)))

        assertEquals(before.hiddenOnlineSources - bavarian.toSet(), added.hiddenOnlineSources)
        assertEquals(bavarian + (before.onlineSourceOrder - bavarian.toSet()), added.onlineSourceOrder)
        assertEquals(added, settings.load())
    }

    @Test
    fun aRegionalMapTheUserSwitchedOffStaysOff() {
        addRegionalMapsOnce(done, settings.load(), PhoneOnlineMapRegion.BAVARIA)
        val off = settings.load().copy(hiddenOnlineSources = DEFAULT_HIDDEN_ONLINE_MAP_SOURCES)

        assertNull(addRegionalMapsOnce(done, off, PhoneOnlineMapRegion.BAVARIA))
        // Another region still gets its own first time.
        assertNotNull(addRegionalMapsOnce(done, off, PhoneOnlineMapRegion.SOUTH_TYROL))
    }

    @Test
    fun regionalMapsThatAreAlreadyOnKeepTheirPlace() {
        val on = settings.load().let { it.copy(hiddenOnlineSources = it.hiddenOnlineSources - bavarian.toSet()) }
        assertNull(addRegionalMapsOnce(done, on, PhoneOnlineMapRegion.BAVARIA))
    }

    @Test
    fun everyNationalOrRegionalMapHasACountryOrARegion() {
        val regional = PhoneOnlineMapRegion.entries.flatMap { it.maps }
        val countries = PhoneOnlineMapSource.entries.mapNotNull { it.countryCode }.toSet()
        countries.forEach { country ->
            val maps = onlineMapsOfCountry(country)
            assertTrue(country, maps.isNotEmpty() || regional.any { it.countryCode == country })
            assertTrue(country, maps.none(regional::contains))
            assertTrue(country, maps.all { it.countryCode == country || it == PhoneOnlineMapSource.BKG_TOPPLUS_OPEN })
        }
    }
}
