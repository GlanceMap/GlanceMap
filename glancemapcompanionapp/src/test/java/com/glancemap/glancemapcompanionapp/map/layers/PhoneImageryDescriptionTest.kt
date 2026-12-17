package com.glancemap.glancemapcompanionapp.map.layers

import com.glancemap.glancemapcompanionapp.map.render.PhoneOnlineMapSource
import com.glancemap.glancemapcompanionapp.map.render.isAerialImagery
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneImageryDescriptionTest {
    @Test
    fun aerialAndSatelliteSourcesAreIdentifiedWithoutClassifyingTopoMapsAsImagery() {
        listOf(
            PhoneOnlineMapSource.SATELLITE,
            PhoneOnlineMapSource.IGN_ORTHOPHOTO,
            PhoneOnlineMapSource.SWISS_IMAGE,
            PhoneOnlineMapSource.USGS_IMAGERY,
            PhoneOnlineMapSource.ESRI_WORLD_IMAGERY,
        ).forEach { assertTrue(it.isAerialImagery()) }
        assertFalse(PhoneOnlineMapSource.OPEN_TOPO.isAerialImagery())
        assertFalse(PhoneOnlineMapSource.SWISS_TOPO.isAerialImagery())
    }
}
