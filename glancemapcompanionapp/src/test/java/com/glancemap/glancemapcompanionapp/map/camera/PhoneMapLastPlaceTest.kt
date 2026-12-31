package com.glancemap.glancemapcompanionapp.map.camera

import com.glancemap.glancemapcompanionapp.map.controls.PhoneMapFollowMode
import com.glancemap.glancemapcompanionapp.map.defaultPhoneMapCamera
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapCameraSnapshot
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneMapLastPlaceTest {
    private val left = PhoneMapCameraSnapshot(46.123456789, 7.5, 13.25, groundResolutionMetersPerPixel = 4.5)

    @Test
    fun theNextStartOpensAtTheSamePlaceAndZoomNorthUp() {
        assertEquals(left, phoneMapLastPlaceOf(phoneMapLastPlaceText(left.copy(bearingDegrees = 90f))))

        val withoutResolution = left.copy(groundResolutionMetersPerPixel = null)
        assertEquals(withoutResolution, phoneMapLastPlaceOf(phoneMapLastPlaceText(withoutResolution)))
    }

    @Test
    fun damagedOrImpossiblePlacesAreIgnored() {
        val damaged = listOf("", "46.1", "46.1 7.5 x ", "95.0 7.5 13.0 ", "NaN 7.5 13.0 ")

        damaged.forEach { assertNull(it, phoneMapLastPlaceOf(it)) }
    }

    @Test
    fun onlyAStartWithoutALastPlaceWaitsForAPosition() {
        assertTrue(phoneMapHasPlace(left))
        assertFalse(phoneMapHasPlace(defaultPhoneMapCamera))
        assertEquals(PhoneMapStartupFallback.CANCELLED, phoneMapStartupFallbackAt(left))
        assertEquals(PhoneMapStartupFallback.WAITING, phoneMapStartupFallbackAt(defaultPhoneMapCamera))
    }

    @Test
    fun theFirstPositionTakesTheStartScaleAndKeepsFollowing() {
        val target = PhoneMapCoordinate(46.0, 7.0)
        val state = PhoneMapUiState().requestStartScaleAt(target)
        val command = requireNotNull(state.cameraCommand)

        assertEquals(target, command.target)
        assertTrue(command.instant)
        assertFalse(command.keepZoom)
        assertNull(command.restoredZoom)
        assertEquals(PhoneMapFollowMode.FOLLOW_LOCATION, state.mapMode.follow)
        assertTrue(defaultPhoneMapCamera.zoom > PHONE_MAP_FAR_ZOOM)
    }
}
