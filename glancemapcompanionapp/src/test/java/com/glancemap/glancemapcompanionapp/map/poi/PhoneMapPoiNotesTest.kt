package com.glancemap.glancemapcompanionapp.map.poi

import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.refuges.PoiSqlitePoint
import com.glancemap.trailcore.poi.PoiType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneMapPoiNotesTest {
    private val osm = mapOf("source" to "openstreetmap")

    @Test
    fun climbingAreaHasItsOwnIconStylesGradesAndReminder() {
        val tags =
            mapOf(
                "sport" to "climbing",
                "climbing" to "crag",
                "climbing:sport" to "11",
                "climbing:boulder" to "no",
                "climbing:routes" to "33",
                "climbing:grade:uiaa:min" to "4",
                "climbing:grade:uiaa:max" to "8-",
                "climbing:grade:french" to "6a",
            )
        val point =
            PoiSqlitePoint(
                sourceId = 8L,
                lat = 45.0,
                lon = 6.0,
                categoryName = "Climbing areas",
                tags = osm + tags,
            )
        val poi = requireNotNull(point.toPhoneMapPoi("climbing.poi"))

        assertEquals(PoiType.VIEWPOINT, poi.type)
        assertEquals(PhoneMapPoiIcon.CLIMBING, poi.icon)
        assertEquals(PhoneMapPoiIcon.CLIMBING, phoneMapPoiCategoryIcon("Climbing areas"))
        val facts =
            listOf(
                PhoneMapPoiText(R.string.map_poi_climbing_sport),
                PhoneMapPoiText(R.string.map_poi_climbing_grade, listOf("6a", "French")),
                PhoneMapPoiText(R.string.map_poi_climbing_grade_range, listOf("4", "8-", "UIAA")),
                PhoneMapPoiText(R.string.map_poi_climbing_routes, listOf("33")),
            )
        assertEquals(PhoneMapPoiNotes(facts, R.string.map_poi_climbing_reminder), poi.notes)
        assertEquals(1, phoneMapPoiAttributions(listOf(poi), visible = true).size)
        assertTrue(phoneMapPoiAttributions(listOf(poi), visible = false).isEmpty())
    }

    @Test
    fun freeFlyingAccessIsGivenInWords() {
        val site = osm + mapOf("free_flying:site" to "takeoff")
        val tagged = mapOf("free_flying:paragliding" to "no", "free_flying:official" to "yes", "access" to "private")

        assertEquals(PhoneMapPoiNotes(emptyList(), R.string.map_poi_flying_reminder), phoneMapPoiNotes(site))
        assertEquals(
            listOf(
                R.string.map_poi_flying_paragliding_no,
                R.string.map_poi_flying_official_yes,
                R.string.map_poi_access_private,
            ),
            phoneMapPoiNotes(site + tagged)?.facts?.map { it.text },
        )
        val unusual = phoneMapPoiNotes(site + ("access" to "agricultural"))
        assertEquals(listOf(R.string.map_poi_access_restricted), unusual?.facts?.map { it.text })
    }

    @Test
    fun otherPlacesAndOtherSourcesHaveNoNotes() {
        assertNull(phoneMapPoiNotes(osm + ("amenity" to "parking")))
        assertNull(phoneMapPoiNotes(mapOf("climbing" to "crag")))
    }
}
