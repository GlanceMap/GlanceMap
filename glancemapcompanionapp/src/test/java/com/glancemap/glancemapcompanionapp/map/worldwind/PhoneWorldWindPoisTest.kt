package com.glancemap.glancemapcompanionapp.map.worldwind

import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapCameraSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneWorldWindPoisTest {
    @Test
    fun poiAreaIsCentredOnTheCameraAndKeepsItsZoom() {
        val camera = PhoneMapCameraSnapshot(latitude = 46.8, longitude = 9.8, zoom = 13.0)
        val viewport = phoneWorldWindPoiViewport(camera)
        assertEquals(46.8, (viewport.minLat + viewport.maxLat) / 2, 1e-9)
        assertEquals(9.8, (viewport.minLon + viewport.maxLon) / 2, 1e-9)
        assertEquals(13.0, viewport.zoom, 0.0)
        // Longitude degrees are shorter away from the equator, so the area spans more of them.
        assertTrue(viewport.maxLon - viewport.minLon > viewport.maxLat - viewport.minLat)
    }

    @Test
    fun closerCamerasLoadASmallerArea() {
        val near = phoneWorldWindPoiViewport(PhoneMapCameraSnapshot(46.8, 9.8, 15.0))
        val far = phoneWorldWindPoiViewport(PhoneMapCameraSnapshot(46.8, 9.8, 11.0))
        assertTrue(near.maxLat - near.minLat < far.maxLat - far.minLat)
    }

    @Test
    fun poiAreaStaysOnTheMapNearThePolesAndTheAntimeridian() {
        val viewport = phoneWorldWindPoiViewport(PhoneMapCameraSnapshot(84.9, 179.9, 2.0))
        assertTrue(viewport.maxLat <= 85.0)
        assertTrue(viewport.maxLon <= 180.0)
        assertTrue(viewport.minLat < viewport.maxLat && viewport.minLon < viewport.maxLon)
    }
}
