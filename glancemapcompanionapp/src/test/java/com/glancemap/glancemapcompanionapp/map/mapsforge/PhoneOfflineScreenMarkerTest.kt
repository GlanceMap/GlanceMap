package com.glancemap.glancemapcompanionapp.map.mapsforge

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mapsforge.core.model.BoundingBox
import org.mapsforge.core.model.LatLong

class PhoneOfflineScreenMarkerTest {
    private val frame = BoundingBox(46.0, 11.0, 46.1, 11.1)
    private val inside = LatLong(46.05, 11.05)
    private val ahead = LatLong(46.15, 11.05)

    @Test
    fun aFlyoverMarkerStaysWhenItOutrunsTheRenderedMap() {
        assertTrue(phoneOfflineScreenMarkerIsDrawn(inside, frame, outlivesFrame = true))
        assertTrue(phoneOfflineScreenMarkerIsDrawn(ahead, frame, outlivesFrame = true))
    }

    @Test
    fun otherMarkersAreDrawnOnlyOnTheRenderedMap() {
        assertTrue(phoneOfflineScreenMarkerIsDrawn(inside, frame, outlivesFrame = false))
        assertFalse(phoneOfflineScreenMarkerIsDrawn(ahead, frame, outlivesFrame = false))
    }
}
