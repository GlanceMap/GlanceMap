package com.glancemap.glancemapcompanionapp.map.poi

import com.glancemap.glancemapcompanionapp.refuges.PoiSqlitePoint
import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.poi.PoiType
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneMapPoiSaveTest {
    @Test
    fun waypointOfAnOpenedGpxCanBeSavedAsAUserPoi() {
        val waypoint =
            PhoneMapPoi(
                id = "opened/content://files/walk.gpx/0",
                sourceId = "opened/content://files/walk.gpx",
                location = GeoPoint(45.0, 6.0),
                type = PoiType.GENERIC,
                label = "Picnic spot",
                details = null,
            )

        assertTrue(waypoint.canSaveAsUserPoi)
    }

    @Test
    fun poisFromPoiFilesOfferNoSaveBecauseTheyAreAlreadyStored() {
        val point =
            PoiSqlitePoint(
                sourceId = 7L,
                lat = 45.0,
                lon = 6.0,
                categoryName = "Huts",
                tags = mapOf("name" to "Hut", "tourism" to "alpine_hut"),
            )

        listOf("refuges-andorra.poi", PhoneMapUserPoiStore.USER_POI_FILE_NAME).forEach { fileName ->
            assertFalse(fileName, requireNotNull(point.toPhoneMapPoi(fileName)).canSaveAsUserPoi)
        }
    }
}
