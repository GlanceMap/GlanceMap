package com.glancemap.glancemapcompanionapp.map.overlays

import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapMarkerStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos
import kotlin.math.hypot

class PhoneAccuracyCircleTest {
    @Test
    fun metersPerPixelHalvesWithEachZoomLevelAndShrinksTowardThePoles() {
        val equatorZoom0 = phoneMapMetersPerPixel(0.0, zoom = 0.0, worldSizePx = PHONE_MAPLIBRE_WORLD_SIZE_DP)
        assertEquals(78_271.5, equatorZoom0, 0.1)
        assertEquals(
            equatorZoom0 / 2.0,
            phoneMapMetersPerPixel(0.0, zoom = 1.0, worldSizePx = PHONE_MAPLIBRE_WORLD_SIZE_DP),
            1e-6,
        )
        assertEquals(
            equatorZoom0 * cos(Math.toRadians(46.0)),
            phoneMapMetersPerPixel(46.0, zoom = 0.0, worldSizePx = PHONE_MAPLIBRE_WORLD_SIZE_DP),
            1e-6,
        )
    }

    @Test
    fun aGoodFixIsHiddenUnderTheMarkerWhenZoomedOutAndShownWhenZoomedIn() {
        val marker = phoneLocationMarkerRadiusDp(PhoneMapMarkerStyle.DOT)
        // At 46° N, zoom 14 is about 3.3 m per dp and zoom 18 about 0.21 m per dp.
        val zoomedOut = phoneMapMetersPerPixel(46.0, zoom = 14.0, worldSizePx = PHONE_MAPLIBRE_WORLD_SIZE_DP)
        val zoomedIn = phoneMapMetersPerPixel(46.0, zoom = 18.0, worldSizePx = PHONE_MAPLIBRE_WORLD_SIZE_DP)

        assertFalse(phoneAccuracyCircleVisible(5f, zoomedOut, marker))
        assertTrue(phoneAccuracyCircleVisible(5f, zoomedIn, marker))
        // A poor indoor fix reaches past the marker even zoomed out.
        assertTrue(phoneAccuracyCircleVisible(60f, zoomedOut, marker))
    }

    @Test
    fun theCircleIsShownOnlyWhenItReachesPastTheMarker() {
        assertFalse(phoneAccuracyCircleVisible(10f, metersPerPixel = 1.0, markerRadiusPx = 10f))
        assertTrue(phoneAccuracyCircleVisible(10.5f, metersPerPixel = 1.0, markerRadiusPx = 10f))
    }

    @Test
    fun missingOrInvalidValuesDrawNoCircle() {
        assertFalse(phoneAccuracyCircleVisible(null, 0.1, 7f))
        assertFalse(phoneAccuracyCircleVisible(0f, 0.1, 7f))
        assertFalse(phoneAccuracyCircleVisible(Float.NaN, 0.1, 7f))
        assertFalse(phoneAccuracyCircleVisible(-3f, 0.1, 7f))
        assertFalse(phoneAccuracyCircleVisible(10f, 0.0, 7f))
        assertFalse(phoneAccuracyCircleVisible(10f, Double.POSITIVE_INFINITY, 7f))
        assertNull(phoneAccuracyCircleRadiusMeters(Float.POSITIVE_INFINITY))
        assertEquals(4f, phoneAccuracyCircleRadiusMeters(4f))
    }

    @Test
    fun theMinimumZoomIsWhereTheCircleMeetsTheMarkerEdge() {
        val marker = phoneLocationMarkerRadiusDp(PhoneMapMarkerStyle.DOT)
        val minZoom = phoneAccuracyCircleMinZoom(8f, 46.0, marker, PHONE_MAPLIBRE_WORLD_SIZE_DP)
        val atMinZoom = phoneMapMetersPerPixel(46.0, minZoom, PHONE_MAPLIBRE_WORLD_SIZE_DP)

        assertEquals(marker.toDouble(), 8.0 / atMinZoom, 1e-6)
        assertFalse(phoneAccuracyCircleVisible(8f, phoneMapMetersPerPixel(46.0, minZoom - 0.1, 512.0), marker))
        assertTrue(phoneAccuracyCircleVisible(8f, phoneMapMetersPerPixel(46.0, minZoom + 0.1, 512.0), marker))
        // A circle twice as large appears one zoom level earlier.
        assertEquals(minZoom - 1.0, phoneAccuracyCircleMinZoom(16f, 46.0, marker, 512.0), 1e-9)
    }

    @Test
    fun theTriangleMarkerHidesALargerCircleThanTheDot() {
        val dot = phoneLocationMarkerRadiusDp(PhoneMapMarkerStyle.DOT)
        val triangle = phoneLocationMarkerRadiusDp(PhoneMapMarkerStyle.TRIANGLE)

        assertEquals(7.344f, dot, 0.001f)
        assertTrue(triangle > dot)
        assertEquals(dot, phoneLocationMarkerRadiusDp(PhoneMapMarkerStyle.DOT_ONLY), 0f)
    }

    @Test
    fun theRingIsClosedAndEveryPointLiesAtTheRadius() {
        val ring = phoneAccuracyCircleRing(46.0, 7.0, radiusMeters = 25.0, segments = 32)

        assertEquals(33, ring.size)
        assertEquals(ring.first(), ring.last())
        val metersPerDegreeLatitude = 6_378_137.0 * Math.PI / 180.0
        ring.forEach { (longitude, latitude) ->
            val north = (latitude - 46.0) * metersPerDegreeLatitude
            val east = (longitude - 7.0) * metersPerDegreeLatitude * cos(Math.toRadians(46.0))
            assertEquals(25.0, hypot(north, east), 1e-6)
        }
    }
}
