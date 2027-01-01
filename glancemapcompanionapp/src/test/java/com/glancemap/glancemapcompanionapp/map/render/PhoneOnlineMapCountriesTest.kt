package com.glancemap.glancemapcompanionapp.map.render

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class PhoneOnlineMapCountriesTest {
    @Test
    fun worldwideMapsComeFirstThenCountriesInAlphabeticalOrder() {
        val groups = phoneOnlineMapGroups(PhoneOnlineMapSource.entries, Locale.ENGLISH)

        assertEquals(null, groups.first().countryName)
        val countries = groups.drop(1).map { it.countryName }
        assertEquals(11, countries.size)
        assertEquals("Australia", countries.first())
        assertEquals("United States", countries.last())
        assertEquals(countries.sortedBy { it }, countries)
        assertEquals(PhoneOnlineMapSource.entries.toList(), groups.flatMap { it.sources })
    }

    @Test
    fun countriesAreNamedAndSortedInTheAppsLanguage() {
        val german = phoneOnlineMapGroups(PhoneOnlineMapSource.entries, Locale.GERMAN).mapNotNull { it.countryName }

        assertEquals(listOf("Australien", "Deutschland", "Frankreich", "Italien"), german.take(4))
        assertEquals("Österreich", german[6])
    }

    @Test
    fun nationalMapsAreAlphabeticalInsideEachCountry() {
        phoneOnlineMapGroups(PhoneOnlineMapSource.entries, Locale.ENGLISH).drop(1).forEach { group ->
            // "(Austria)" and the like only repeat the heading.
            val labels =
                group.sources
                    .filter { PhoneMapRendererCatalog.isOnlineSourceAvailable(it) }
                    .map { PhoneMapRendererCatalog.onlineSourceLabel(it).substringBefore(" (").lowercase() }
            assertEquals(labels.sorted(), labels)
        }
    }

    @Test
    fun topPlusOpenIsAWorldwideMap() {
        val worldwide = phoneOnlineMapGroups(PhoneOnlineMapSource.entries, Locale.ENGLISH).first()

        assertTrue(PhoneOnlineMapSource.BKG_TOPPLUS_OPEN in worldwide.sources)
        assertEquals(PhoneOnlineMapSource.OPEN_TOPO, worldwide.sources.first())
    }

    @Test
    fun aGroupKeepsTheUsersOwnOrder() {
        val order =
            listOf(PhoneOnlineMapSource.CYCLOSM, PhoneOnlineMapSource.USGS_TOPO, PhoneOnlineMapSource.USGS_IMAGERY)

        val groups = phoneOnlineMapGroups(order, Locale.ENGLISH)

        assertEquals(listOf(PhoneOnlineMapSource.CYCLOSM), groups[0].sources)
        assertEquals(listOf(PhoneOnlineMapSource.USGS_TOPO, PhoneOnlineMapSource.USGS_IMAGERY), groups[1].sources)
    }

    @Test
    fun theCountryOfTheFirstMapIsOnTop() {
        val first = PhoneOnlineMapSource.USGS_TOPO
        val order = listOf(first) + (PhoneOnlineMapSource.entries - first)

        val names = phoneOnlineMapGroups(order, Locale.ENGLISH).map { it.countryName }

        assertEquals(listOf("United States", null, "Australia"), names.take(3))
    }
}
