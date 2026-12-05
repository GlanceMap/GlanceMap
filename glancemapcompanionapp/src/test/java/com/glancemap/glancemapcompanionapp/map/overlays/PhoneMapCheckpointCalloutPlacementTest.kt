package com.glancemap.glancemapcompanionapp.map.overlays

import com.glancemap.glancemapcompanionapp.map.camera.phoneMapCenterKeepingVisibleMap
import com.glancemap.glancemapcompanionapp.map.camera.phoneMapScreenPoint
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapCameraSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneMapCheckpointCalloutPlacementTest {
    @Test
    fun calloutSitsCentredAboveTheFlag() {
        val placement = phoneMapCalloutPlacement(500, 800, 400, 300, 1080, margin = 30, gap = 50)

        assertTrue(placement.above)
        assertEquals(300, placement.cardX)
        assertEquals(450, placement.cardY)
    }

    @Test
    fun calloutStaysInsideTheViewNearAnEdge() {
        val left = phoneMapCalloutPlacement(40, 800, 400, 300, 1080, margin = 30, gap = 50)
        val right = phoneMapCalloutPlacement(1060, 800, 400, 300, 1080, margin = 30, gap = 50)

        assertEquals(30, left.cardX)
        assertEquals(1080 - 30 - 400, right.cardX)
    }

    @Test
    fun calloutFlipsBelowAFlagNearTheTop() {
        val placement = phoneMapCalloutPlacement(500, 200, 400, 300, 1080, margin = 30, gap = 50)

        assertFalse(placement.above)
        assertEquals(250, placement.cardY)
    }

    @Test
    fun screenPointIsTheInverseOfTheScreenToGroundStep() {
        val camera = PhoneMapCameraSnapshot(45.0, 6.0, 14.0, bearingDegrees = 30f, groundResolutionMetersPerPixel = 2.0)
        // A 200 x 100 px resize moves the kept centre to where (+100, +50) px from the old centre was.
        val moved = requireNotNull(phoneMapCenterKeepingVisibleMap(camera, 1000, 1000, 1200, 1100))

        val screen = requireNotNull(phoneMapScreenPoint(camera, 1000, 1000, moved))

        assertEquals(600.0, screen.x.toDouble(), 0.5)
        assertEquals(550.0, screen.y.toDouble(), 0.5)
    }

    @Test
    fun cameraCentreIsTheViewCentre() {
        val camera = PhoneMapCameraSnapshot(45.0, 6.0, 14.0, groundResolutionMetersPerPixel = 2.0)

        val screen = requireNotNull(phoneMapScreenPoint(camera, 800, 600, PhoneMapCoordinate(45.0, 6.0)))

        assertEquals(400f, screen.x, 0.01f)
        assertEquals(300f, screen.y, 0.01f)
    }
}
