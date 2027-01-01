package com.glancemap.glancemapwearos.presentation.features.maps.online

import com.glancemap.glancemapwearos.core.maps.GeoBounds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mapsforge.core.model.LatLong

class OutsideMapTrackerTest {
    private val alps = GeoBounds(minLat = 45.0, maxLat = 47.0, minLon = 6.0, maxLon = 8.0)
    private val tracker = OutsideMapTracker()

    private fun isOutside(
        latitude: Double,
        bounds: GeoBounds? = alps,
    ) = tracker.isOutside("/maps/alps.map", bounds, LatLong(latitude, 7.0))

    @Test
    fun leavingSwitchesOnlyPastTheEdgeAndComingBackSwitchesAtTheEdge() {
        assertFalse(isOutside(46.0))
        assertFalse(isOutside(47.001))
        assertTrue(isOutside(47.003))
        assertTrue(isOutside(47.001))
        assertFalse(isOutside(46.999))
        assertFalse(isOutside(47.001))
    }

    @Test
    fun startingOutsideCountsAsOutside() {
        assertTrue(isOutside(52.0))
    }

    @Test
    fun aMapPickedFromFarAwayStaysUntilTheUserHasBeenInside() {
        tracker.onMapPicked("/maps/alps.map")
        assertFalse(isOutside(52.0))
        assertFalse(isOutside(46.0))
        assertTrue(isOutside(52.0))
    }

    @Test
    fun outsideTheChosenMapTheSmallestOtherMapThatCoversTheUserIsUsed() {
        val maps =
            mapOf(
                "europe" to GeoBounds(minLat = 35.0, maxLat = 70.0, minLon = -10.0, maxLon = 30.0),
                "germany" to GeoBounds(minLat = 47.0, maxLat = 55.0, minLon = 5.0, maxLon = 15.0),
                "unknown" to null,
            )
        assertEquals("germany", mapCovering(LatLong(52.0, 7.0), maps, current = null))
        assertEquals("europe", mapCovering(LatLong(46.0, 7.0), maps, current = null))
        assertNull(mapCovering(LatLong(10.0, 7.0), maps, current = null))
        // Just past its edge the map in use stays, so that wavering GPS does not switch maps.
        assertEquals("germany", mapCovering(LatLong(46.999, 7.0), maps, current = "germany"))
        assertEquals("europe", mapCovering(LatLong(46.99, 7.0), maps, current = "germany"))
    }

    @Test
    fun aMapWithAnUnknownAreaIsNeverLeft() {
        assertFalse(isOutside(52.0, bounds = null))
    }
}
