package com.glancemap.glancemapcompanionapp.map.maplibre

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PhoneMapLibreTileOverlaysTest {
    @Test
    fun tileOverlaysGoUnderTheLowestOfTheAppsOwnLayers() {
        val layers = listOf("online-raster", "online-terrain-hillshade", "companion-gpx-line", "companion-poi-circle")
        assertEquals("companion-gpx-line", firstPhoneAnnotationLayerId(layers))
        val withNames = listOf("online-raster", "phone-overlay-names-peaks", "companion-gpx-line")
        assertEquals("phone-overlay-names-peaks", firstPhoneAnnotationLayerId(withNames))
        assertNull(firstPhoneAnnotationLayerId(listOf("water", "place-label")))
    }
}
