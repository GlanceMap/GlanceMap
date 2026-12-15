package com.glancemap.glancemapcompanionapp.map.poi

import com.glancemap.glancemapcompanionapp.map.tools.icon
import com.glancemap.glancemapcompanionapp.refuges.PoiSqlitePoint
import com.glancemap.trailcore.poi.PoiType
import org.junit.Assert.assertEquals
import org.junit.Test

class PhoneMapPoiIconTest {
    @Test
    fun refugesInfoTypesGetTheirOwnIcons() {
        val icons =
            mapOf(
                "cabane non gardée" to PhoneMapPoiIcon.SHELTER,
                "refuge gardé" to PhoneMapPoiIcon.HUT,
                "gîte d'étape" to PhoneMapPoiIcon.LODGING,
                "bâtiment en montagne" to PhoneMapPoiIcon.BUILDING,
                "grotte" to PhoneMapPoiIcon.CAVE,
                "passage délicat" to PhoneMapPoiIcon.DANGER,
                "sommet" to PhoneMapPoiIcon.PEAK,
                "point d'eau" to PhoneMapPoiIcon.WATER,
            )
        icons.forEach { (refugesType, icon) ->
            assertEquals(refugesType, icon, phoneMapPoiIcon(PoiType.HUT, mapOf("refuges_info:type" to refugesType)))
            assertEquals(refugesType, icon, phoneMapPoiCategoryIcon(refugesType))
        }
    }

    @Test
    fun osmTagsSplitHutsAndOtherwiseKeepTheSharedType() {
        assertEquals(PhoneMapPoiIcon.SHELTER, phoneMapPoiIcon(PoiType.HUT, mapOf("amenity" to "shelter")))
        assertEquals(PhoneMapPoiIcon.LODGING, phoneMapPoiIcon(PoiType.HUT, mapOf("tourism" to "guest_house")))
        assertEquals(PhoneMapPoiIcon.HUT, phoneMapPoiIcon(PoiType.HUT, mapOf("tourism" to "alpine_hut")))
        assertEquals(PhoneMapPoiIcon.WATER, phoneMapPoiIcon(PoiType.WATER, mapOf("amenity" to "drinking_water")))
        assertEquals(PhoneMapPoiIcon.CUSTOM, phoneMapPoiIcon(PoiType.CUSTOM, mapOf("refuges_info:type" to "grotte")))
        assertEquals(PhoneMapPoiIcon.PARKING, phoneMapPoiCategoryIcon("Parking"))
    }

    @Test
    fun everySharedTypeHasADefaultIconOfThatType() {
        PoiType.entries.forEach { type -> assertEquals(type, type.defaultPhoneMapPoiIcon.type) }
    }

    @Test
    fun storedGarminWaypointCarriesItsRefugesIcon() {
        val poi =
            PoiSqlitePoint(
                sourceId = 3L,
                lat = 42.8,
                lon = 0.1,
                categoryName = "cabane non gardée",
                tags =
                    mapOf(
                        "name" to "Cabane d'Ardalos",
                        "tourism" to "alpine_hut",
                        "refuges_info:type" to "cabane non gardée",
                    ),
            ).toPhoneMapPoi(sourceKey = "hrp.poi")

        assertEquals(PoiType.HUT, requireNotNull(poi).type)
        assertEquals(PhoneMapPoiIcon.SHELTER, poi.icon)
    }
}
