package com.glancemap.glancemapcompanionapp.map.render

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale

class PhoneOnlineMapCountriesTest {
    @Test
    fun worldwideMapsComeFirstThenCountriesInAlphabeticalOrder() {
        val groups = phoneOnlineMapGroups(PhoneOnlineMapSource.entries, Locale.ENGLISH)

        assertEquals(null, groups.first().countryName)
        val countries = groups.drop(1).map { it.countryName }
        assertEquals(9, countries.size)
        assertEquals("Austria", countries.first())
        assertEquals("United States", countries.last())
        assertEquals(countries.sortedBy { it }, countries)
        assertEquals(PhoneOnlineMapSource.entries.toList(), groups.flatMap { it.sources })
    }

    @Test
    fun countriesAreNamedAndSortedInTheAppsLanguage() {
        val german = phoneOnlineMapGroups(PhoneOnlineMapSource.entries, Locale.GERMAN).mapNotNull { it.countryName }

        assertEquals(listOf("Deutschland", "Frankreich", "Japan"), german.take(3))
        assertEquals("Österreich", german[4])
    }

    @Test
    fun mapsAreAlphabeticalInsideEachGroup() {
        phoneOnlineMapGroups(PhoneOnlineMapSource.entries, Locale.ENGLISH).forEach { group ->
            // "(Austria)" and the like only repeat the heading.
            val labels =
                group.sources
                    .filter { PhoneMapRendererCatalog.isOnlineSourceAvailable(it) }
                    .map { PhoneMapRendererCatalog.onlineSourceLabel(it).substringBefore(" (").lowercase() }
            assertEquals(labels.sorted(), labels)
        }
    }

    @Test
    fun aGroupKeepsTheUsersOwnOrder() {
        val order =
            listOf(PhoneOnlineMapSource.USGS_TOPO, PhoneOnlineMapSource.CYCLOSM, PhoneOnlineMapSource.USGS_IMAGERY)

        val groups = phoneOnlineMapGroups(order, Locale.ENGLISH)

        assertEquals(listOf(PhoneOnlineMapSource.CYCLOSM), groups[0].sources)
        assertEquals(listOf(PhoneOnlineMapSource.USGS_TOPO, PhoneOnlineMapSource.USGS_IMAGERY), groups[1].sources)
    }
}
