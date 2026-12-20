package com.glancemap.glancemapcompanionapp.map.poi

import com.glancemap.glancemapcompanionapp.refuges.OSM_CLIMBING_CATEGORY_NAME
import com.glancemap.glancemapcompanionapp.refuges.OSM_FREE_FLYING_LANDING_CATEGORY_NAME
import com.glancemap.glancemapcompanionapp.refuges.OSM_FREE_FLYING_TAKEOFF_CATEGORY_NAME
import com.glancemap.glancemapcompanionapp.refuges.PoiSqlitePoint
import com.glancemap.trailcore.poi.PoiType
import org.junit.Assert.assertEquals
import org.junit.Test

class PhoneMapPoiCardKindsTest {
    private fun poi(
        category: String,
        tags: Map<String, String>,
    ): PhoneMapPoi =
        requireNotNull(
            PoiSqlitePoint(sourceId = 1L, lat = 45.93, lon = 6.84, categoryName = category, tags = tags)
                .toPhoneMapPoi(sourceKey = "chamonix.poi"),
        )

    @Test
    fun aTakeoffAlsoTaggedAsAViewpointLeadsWithTakeoff() {
        val takeoff =
            poi(
                OSM_FREE_FLYING_TAKEOFF_CATEGORY_NAME,
                mapOf(
                    "name" to "Décollage FFVL de Planpraz - Brévent",
                    "tourism" to "viewpoint",
                    "free_flying:site" to "takeoff",
                    "ele" to "1999",
                ),
            )

        assertEquals(
            PhoneMapPoiCardKinds(PhoneMapPoiActivity.FREE_FLYING_TAKEOFF, PoiType.VIEWPOINT, null),
            takeoff.cardKinds(),
        )
    }

    @Test
    fun aLandingWithNoOtherTypeShowsOnlyLanding() {
        val landing = poi(OSM_FREE_FLYING_LANDING_CATEGORY_NAME, mapOf("free_flying:site" to "landing"))

        assertEquals(PhoneMapPoiActivity.FREE_FLYING_LANDING, landing.cardKinds().activity)
        assertEquals(null, landing.cardKinds().category)
    }

    @Test
    fun aTakeoffInAnotherCategoryIsKnownByItsTag() {
        val takeoff = poi("Viewpoints", mapOf("tourism" to "viewpoint", "free_flying:site" to "takeoff"))

        assertEquals(PhoneMapPoiActivity.FREE_FLYING_TAKEOFF, takeoff.cardKinds().activity)
    }

    @Test
    fun aClimbingSiteShowsClimbingAlone() {
        val crag = poi(OSM_CLIMBING_CATEGORY_NAME, mapOf("name" to "Les Gaillands", "sport" to "climbing"))

        assertEquals(PhoneMapPoiCardKinds(PhoneMapPoiActivity.CLIMBING, null, null), crag.cardKinds())
    }

    @Test
    fun otherPlacesKeepTheirTypeAndCategory() {
        val hut = poi("Huts", mapOf("name" to "Refuge du Lac Blanc", "tourism" to "alpine_hut", "ele" to "2352"))

        assertEquals(PhoneMapPoiCardKinds(null, PoiType.HUT, "Huts"), hut.cardKinds())
    }
}
