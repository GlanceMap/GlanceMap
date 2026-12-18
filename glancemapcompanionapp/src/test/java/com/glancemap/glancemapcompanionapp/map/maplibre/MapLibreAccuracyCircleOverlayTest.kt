package com.glancemap.glancemapcompanionapp.map.maplibre

import com.glancemap.glancemapcompanionapp.map.location.PhoneMapLocation
import com.glancemap.glancemapcompanionapp.map.overlays.PHONE_MAPLIBRE_WORLD_SIZE_DP
import com.glancemap.glancemapcompanionapp.map.overlays.phoneAccuracyCircleMinZoom
import com.glancemap.glancemapcompanionapp.map.overlays.phoneLocationMarkerRadiusDp
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapMarkerStyle
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MapLibreAccuracyCircleOverlayTest {
    private val fix =
        PhoneMapLocation(
            latitude = 46.0,
            longitude = 7.0,
            accuracyMeters = 12f,
            fixElapsedRealtimeMillis = 1_000L,
        )
    private val enabled = PhoneMapSettings(gpsAccuracyCircleEnabled = true)

    @Test
    fun theCircleFollowsTheFixWithAMinimumZoomForTheMarker() {
        val circle = requireNotNull(phoneOnlineAccuracyCircle(MapLocationState(true, fix), enabled, true))

        assertEquals(46.0, circle.latitude, 0.0)
        assertEquals(7.0, circle.longitude, 0.0)
        assertEquals(12f, circle.radiusMeters)
        val expected =
            phoneAccuracyCircleMinZoom(
                12f,
                46.0,
                phoneLocationMarkerRadiusDp(PhoneMapMarkerStyle.DOT),
                PHONE_MAPLIBRE_WORLD_SIZE_DP,
            )
        assertEquals(expected.toFloat(), circle.minZoom, 1e-4f)
    }

    @Test
    fun theTriangleMarkerNeedsACloserZoom() {
        val dot = requireNotNull(phoneOnlineAccuracyCircle(MapLocationState(true, fix), enabled, true))
        val triangle =
            requireNotNull(
                phoneOnlineAccuracyCircle(
                    MapLocationState(true, fix),
                    enabled.copy(markerStyle = PhoneMapMarkerStyle.TRIANGLE),
                    true,
                ),
            )

        assertEquals(true, triangle.minZoom > dot.minZoom)
    }

    @Test
    fun aHugeCircleIsShownFromTheLowestZoom() {
        val circle =
            requireNotNull(
                phoneOnlineAccuracyCircle(MapLocationState(true, fix.copy(accuracyMeters = 5_000_000f)), enabled, true),
            )

        assertEquals(0f, circle.minZoom, 0f)
    }

    @Test
    fun nothingIsDrawnWhenOffWithoutAFixOrWithoutTheMarker() {
        val state = MapLocationState(true, fix)

        assertNull(phoneOnlineAccuracyCircle(state, PhoneMapSettings(), true))
        assertNull(phoneOnlineAccuracyCircle(state, enabled, showLocationMarker = false))
        assertNull(phoneOnlineAccuracyCircle(MapLocationState(false, fix), enabled, true))
        assertNull(phoneOnlineAccuracyCircle(MapLocationState(true, null), enabled, true))
        assertNull(phoneOnlineAccuracyCircle(MapLocationState(true, fix.copy(accuracyMeters = null)), enabled, true))
    }
}
