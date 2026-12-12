package com.glancemap.glancemapcompanionapp.refuges

import com.glancemap.trailcore.geo.GeoPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class OpenBetaImportTest {
    private val bounds = BBox(minLon = -123.3, minLat = 49.6, maxLon = -123.2, maxLat = 49.7)

    @Test
    fun nearbyAreasAreFilteredToTheSelectedBounds() {
        val response = """{"data":{"cragsNear":[{"count":2,"crags":[
            {"uuid":"one","areaName":"Wall","metadata":{"lat":49.65,"lng":-123.25}},
            {"uuid":"two","areaName":"Outside","metadata":{"lat":50.0,"lng":-123.25}}
        ]}]}}"""
        assertEquals(listOf(OpenBetaArea("one", "Wall", 49.65, -123.25)), parseOpenBetaAreas(response, bounds))
    }

    @Test
    fun saturatedOrGraphQlErrorResponsesAreNotPresentedAsComplete() {
        val saturated = """{"data":{"cragsNear":[{"count":40,"crags":[]}]}}"""
        val incomplete = """{"data":{"cragsNear":[{"count":1,"crags":[]}]}}"""
        val unnamed = """{"data":{"cragsNear":[{"count":1,"crags":[
            {"uuid":"one","metadata":{"lat":49.65,"lng":-123.25}}
        ]}]}}"""
        assertThrows(IllegalArgumentException::class.java) { parseOpenBetaAreas(saturated, bounds) }
        assertThrows(IllegalArgumentException::class.java) { parseOpenBetaAreas(incomplete, bounds) }
        assertThrows(IllegalArgumentException::class.java) { parseOpenBetaAreas(unnamed, bounds) }
        assertThrows(IllegalArgumentException::class.java) { parseOpenBetaAreas("""{"errors":[{}]}""", bounds) }
    }

    @Test
    fun routesKeepNameAndAvailableGrade() {
        val response = """{"data":{"area":{"climbs":[
            {"name":"First","grades":{"french":"6a"}},
            {"name":"Second","grades":{}},
            {"name":"","grades":{"yds":"5.10a"}}
        ]}}}"""
        assertEquals(listOf("First · 6a", "Second"), parseOpenBetaRoutes(response))
    }

    @Test
    fun importRejectsAreasBeyondTheBoundedRadius() {
        val wide = BBox(minLon = -124.0, minLat = 49.0, maxLon = -122.0, maxLat = 50.0)
        assertThrows(IllegalArgumentException::class.java) {
            openBetaRadiusMeters(wide, GeoPoint(49.5, -123.0))
        }
    }
}
