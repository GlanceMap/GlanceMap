package com.glancemap.glancemapcompanionapp.refuges

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OsmClimbingSitesTest {
    private val crag = mapOf("sport" to "climbing", "climbing" to "crag", "name" to "Wall")

    @Test
    fun cragsBouldersAndPlainClimbingPlacesAreSites() {
        listOf("crag", "area", "boulder", "sector").forEach { kind ->
            assertTrue(kind, isOsmClimbingSite(mapOf("climbing" to kind)))
        }
        assertTrue(isOsmClimbingSite(mapOf("sport" to "climbing", "natural" to "cliff")))
        assertTrue(isOsmClimbingSite(mapOf("sport" to "hiking; climbing", "tourism" to "attraction")))
    }

    @Test
    fun singleRoutesGymsShopsAndHutsAreNotSites() {
        listOf("route", "route_bottom", "route_top", "no").forEach { kind ->
            assertFalse(kind, isOsmClimbingSite(mapOf("sport" to "climbing", "climbing" to kind)))
        }
        listOf(
            "leisure" to "sports_centre",
            "leisure" to "pitch",
            "indoor" to "yes",
            "building" to "yes",
            "shop" to "outdoor",
            "amenity" to "cafe",
            "tourism" to "alpine_hut",
            "addr:housenumber" to "12",
        ).forEach { extra -> assertFalse("$extra", isOsmClimbingSite(crag + extra)) }
        assertFalse(isOsmClimbingSite(mapOf("sport" to "climbing_adventure")))
        assertFalse(isOsmClimbingSite(mapOf("sport" to "hiking")))
    }

    @Test
    fun queryLeavesOutSingleRoutesAndIndoorPlaces() {
        val bbox = BBox(minLon = 2.5, minLat = 48.3, maxLon = 2.7, maxLat = 48.5)
        val query = buildOverpassSelectionClauses(bbox, resolveOsmPoiImportCategories(setOf("climbing")))

        assertEquals(6, query.lines().size)
        assertTrue(query.contains("node[\"climbing\"~\"^(crag|area|boulder|sector)$\"]"))
        assertTrue(query.contains("way[\"sport\"~\"(^|;) *climbing *(;|$)\"][!\"climbing\"]"))
        query.lines().forEach { clause ->
            assertTrue(clause, clause.contains("[!\"building\"][!\"shop\"]"))
            assertTrue(clause, clause.endsWith("(48.3,2.5,48.5,2.7);"))
        }
        assertFalse(query.contains("route"))
    }

    @Test
    fun climbedSummitsStayPeaksOnlyWhenPeaksAreImported() {
        val summit = crag + ("natural" to "peak")
        assertEquals(OSM_CLIMBING_CATEGORY_NAME, classifyOsmOverpassPoi(crag, setOf("climbing", "peaks")))
        assertEquals(OSM_CLIMBING_CATEGORY_NAME, classifyOsmOverpassPoi(summit, setOf("climbing")))
        assertNull(classifyOsmOverpassPoi(summit, setOf("climbing", "peaks")))
        assertNull(classifyOsmOverpassPoi(crag, setOf("huts")))
    }

    @Test
    fun gradesAndStylesAreKeptInThePoiFile() {
        val details =
            mapOf(
                "climbing:boulder" to "yes",
                "climbing:routes" to "33",
                "climbing:grade:uiaa:min" to "4",
                "climbing:grade:uiaa:max" to "8-",
            )
        val tags = buildOsmOverpassOutputTags(crag + details, OSM_CLIMBING_CATEGORY_NAME, "node", 5)
        assertEquals(crag + details, tags - setOf("source", "osm:id"))
    }
}
