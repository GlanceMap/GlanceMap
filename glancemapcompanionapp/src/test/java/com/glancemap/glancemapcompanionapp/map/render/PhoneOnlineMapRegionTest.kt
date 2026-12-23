package com.glancemap.glancemapcompanionapp.map.render

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneOnlineMapRegionTest {
    @Test
    fun placesInARegionAreFound() {
        mapOf(
            PhoneOnlineMapRegion.BAVARIA to
                listOf(48.14 to 11.58, 47.49 to 11.10, 47.63 to 13.00, 47.41 to 10.28, 49.97 to 9.15, 50.31 to 11.92),
            PhoneOnlineMapRegion.CATALONIA to listOf(41.39 to 2.17, 42.43 to 1.93, 42.70 to 0.79),
            PhoneOnlineMapRegion.PIEDMONT to listOf(45.07 to 7.69, 46.11 to 8.29, 44.20 to 7.58),
            PhoneOnlineMapRegion.SOUTH_TYROL to listOf(46.50 to 11.35, 46.52 to 10.59, 46.70 to 12.35),
            PhoneOnlineMapRegion.NEW_SOUTH_WALES to listOf(-33.87 to 151.21, -36.50 to 148.31, -31.95 to 141.47),
        ).forEach { (region, places) ->
            places.forEach { assertEquals("$it", region, PhoneOnlineMapRegion.at(it.first, it.second)) }
        }
    }

    @Test
    fun neighboursInsideTheMapsRectangleAreNotInTheRegion() {
        listOf(
            "Stuttgart" to (48.78 to 9.18),
            "Innsbruck" to (47.27 to 11.39),
            "Salzburg" to (47.80 to 13.05),
            "Andorra" to (42.51 to 1.52),
            "Aosta" to (45.74 to 7.32),
            "Zermatt" to (46.02 to 7.75),
            "Cortina" to (46.54 to 12.14),
            "Brisbane" to (-27.47 to 153.03),
        ).forEach { (name, place) -> assertEquals(name, null, PhoneOnlineMapRegion.at(place.first, place.second)) }
    }

    /** An outline that reached past its map's rectangle would cross a slightly larger one around it. */
    @Test
    fun aRegionLiesInTheAreaItsMapsCover() {
        PhoneOnlineMapRegion.entries.forEach { region ->
            region.maps.forEach { map ->
                val bounds = checkNotNull(PhoneMapRendererCatalog.providerForOnlineSource(map)?.bounds)
                val (west, south) = bounds.take(2).map { it - EDGE }
                val (east, north) = bounds.drop(2).map { it + EDGE }
                (0..STEPS).forEach { step ->
                    val longitude = west + (east - west) * step / STEPS
                    val latitude = south + (north - south) * step / STEPS
                    val edges = listOf(south to longitude, north to longitude, latitude to west, latitude to east)
                    assertTrue("$map $edges", edges.none { region.contains(it.first, it.second) })
                }
            }
        }
    }

    private companion object {
        const val EDGE = 0.1
        const val STEPS = 200
    }
}
