package com.glancemap.glancemapcompanionapp.map.worldwind

import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import org.junit.Assert.assertEquals
import org.junit.Test

class PhoneWorldWindDoubleTapZoomTest {
    @Test
    fun oneLevelHalvesTheDistanceToTheTappedGround() {
        val start = PhoneMapCoordinate(46.0, 7.0)
        val tapped = PhoneMapCoordinate(46.2, 7.4)

        assertCentre(46.0, 7.0, phoneWorldWindZoomCentre(start, tapped, levels = 0.0))
        assertCentre(46.1, 7.2, phoneWorldWindZoomCentre(start, tapped, levels = 1.0))
    }

    @Test
    fun theViewTakesTheShortWayAcrossTheDateLine() {
        val centre =
            phoneWorldWindZoomCentre(PhoneMapCoordinate(0.0, 179.8), PhoneMapCoordinate(0.0, -179.4), levels = 1.0)

        assertCentre(0.0, -179.8, centre)
    }

    private fun assertCentre(
        latitude: Double,
        longitude: Double,
        actual: PhoneMapCoordinate,
    ) {
        assertEquals(latitude, actual.latitude, 1e-9)
        assertEquals(longitude, actual.longitude, 1e-9)
    }
}
