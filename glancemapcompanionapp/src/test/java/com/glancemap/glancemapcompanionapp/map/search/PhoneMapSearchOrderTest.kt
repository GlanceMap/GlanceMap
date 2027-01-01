package com.glancemap.glancemapcompanionapp.map.search

import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import org.junit.Assert.assertEquals
import org.junit.Test

class PhoneMapSearchOrderTest {
    private val granada = PhoneMapCoordinate(37.2, -3.6)

    @Test
    fun aNearbyTownWithAnAccentComesBeforeFarNamesakesAndShops() {
        val results =
            listOf(
                place("Avila", "Philippines", 13.7, 122.0),
                place("Avila", "United States", 39.0, -76.5),
                shop("Avila", "pet shop", 36.5, -6.2),
                shop("Avila", "hotel", 39.9, -3.5),
                place("Ávila", "city", 40.66, -4.70),
            )
        assertEquals(
            listOf("city", "United States", "Philippines", "pet shop", "hotel"),
            order(results, "avila").map { it.detail },
        )
    }

    @Test
    fun resultsWithAnotherNameKeepTheServicesPlaces() {
        val results =
            listOf(
                place("Chamonix-Mont-Blanc", "town", 45.92, 6.87),
                shop("Chamonix", "pub", 37.3, -3.7),
                shop("Chamonix Drive", "street", 34.0, -84.0),
                place("Chamonix", "hamlet", 45.5, 5.0),
            )
        assertEquals(listOf("town", "hamlet", "street", "pub"), order(results, "Chamonix").map { it.detail })
        assertEquals(results, order(results, "chamonix france"))
    }

    @Test
    fun placesAtAboutTheSameDistanceKeepTheServicesOrder() {
        val results =
            listOf(
                place("Granada", "city", 37.18, -3.60),
                place("Granada", "municipality", 37.20, -3.61),
                shop("Granada", "station", 37.20, -3.60),
            )
        assertEquals(results, order(results, "granada"))
    }

    @Test
    fun withoutAPlaceToSearchAroundOnlyTownsMoveUp() {
        val results =
            listOf(
                shop("Paris", "bar", 1.0, 1.0),
                place("Paris", "capital", 48.85, 2.35),
                place("Paris", "hamlet", 0.5, 0.5),
            )
        assertEquals(
            listOf("capital", "hamlet", "bar"),
            order(results, "paris", PhoneMapCoordinate(0.0, 0.0)).map { it.detail },
        )
    }

    @Test
    fun townsAndMountainsArePlacesAndShopsAreNot() {
        val places = parsePhonePhotonSearch(PHOTON_KINDS).associate { it.label to it.isPlace }
        assertEquals(mapOf("Town" to true, "Peak" to true, "Shop" to false, "Unknown" to false), places)
    }

    private fun order(
        results: List<PhoneMapSearchResult>,
        query: String,
        bias: PhoneMapCoordinate = granada,
    ) = orderPhoneMapSearchResults(results, PhoneMapSearchRequest(query, true, bias, emptySet()))

    private fun place(
        name: String,
        detail: String,
        latitude: Double,
        longitude: Double,
    ) = shop(name, detail, latitude, longitude).copy(isPlace = true)

    private fun shop(
        name: String,
        detail: String,
        latitude: Double,
        longitude: Double,
    ) = PhoneMapSearchResult("$name:$detail", name, detail, PhoneMapCoordinate(latitude, longitude))
}

private const val PHOTON_KINDS = """
{"features":[
  {"geometry":{"type":"Point","coordinates":[2.1,48.1]},
   "properties":{"osm_type":"N","osm_id":1,"osm_key":"place","type":"city","name":"Town"}},
  {"geometry":{"type":"Point","coordinates":[2.2,48.2]},
   "properties":{"osm_type":"N","osm_id":2,"osm_key":"natural","type":"other","name":"Peak"}},
  {"geometry":{"type":"Point","coordinates":[2.3,48.3]},
   "properties":{"osm_type":"N","osm_id":3,"osm_key":"shop","type":"house","name":"Shop"}},
  {"geometry":{"type":"Point","coordinates":[2.4,48.4]},
   "properties":{"osm_type":"N","osm_id":4,"name":"Unknown"}}
]}
"""
