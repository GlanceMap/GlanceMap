package com.glancemap.glancemapcompanionapp.map.camera

import com.glancemap.glancemapcompanionapp.map.controls.PhoneMapFollowMode
import com.glancemap.glancemapcompanionapp.map.controls.PhoneMapMode
import com.glancemap.glancemapcompanionapp.map.defaultPhoneMapCamera
import com.glancemap.glancemapcompanionapp.map.location.PhoneMapLocation
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneMapStartCoverTest {
    private val following = PhoneMapMode()
    private val position = PhoneMapCoordinate(46.0, 7.0)

    @Test
    fun coversOnlyWhileAFirstPositionCanStillCome() {
        assertTrue(phoneMapWaitsForFirstPlace(following, PhoneMapStartupFallback.WAITING, positionExpected = true))

        assertFalse(phoneMapWaitsForFirstPlace(following, PhoneMapStartupFallback.WAITING, positionExpected = false))
        assertFalse(phoneMapWaitsForFirstPlace(following, PhoneMapStartupFallback.CANCELLED, positionExpected = true))
        assertFalse(phoneMapWaitsForFirstPlace(following, PhoneMapStartupFallback.READY, positionExpected = true))
        val moved = PhoneMapMode(follow = PhoneMapFollowMode.FREE)
        assertFalse(phoneMapWaitsForFirstPlace(moved, PhoneMapStartupFallback.WAITING, positionExpected = true))
        val gpsOff = following.toggleOfflineMode()
        assertFalse(phoneMapWaitsForFirstPlace(gpsOff, PhoneMapStartupFallback.WAITING, positionExpected = true))
    }

    @Test
    fun theMapGoesToThePositionOrElseToTheActiveTracks() {
        val tracks = PhoneMapCoordinate(45.0, 6.0)

        assertEquals(position, phoneMapFirstPlace(inputs(located = true, tracks), following))
        assertEquals(tracks, phoneMapFirstPlace(inputs(located = false, tracks), following))
        assertNull(phoneMapFirstPlace(inputs(located = false, tracks = null), following))
        assertNull(phoneMapFirstPlace(inputs(located = true, tracks), following.detachFromLocation()))
    }

    @Test
    fun theDefaultPlaceIsNotTheFirstPosition() {
        assertFalse(phoneMapIsNear(defaultPhoneMapCamera.center, position))
        assertTrue(phoneMapIsNear(PhoneMapCoordinate(46.002, 7.0), position))
    }

    private fun inputs(
        located: Boolean,
        tracks: PhoneMapCoordinate?,
    ) = PhoneMapStartCenterInputs(
        location =
            PhoneMapStartLocationInputs(
                mapActive = true,
                location = PhoneMapLocation(position.latitude, position.longitude, 5f, 1L).takeIf { located },
                hasAcceptedLocation = located,
                hasPermission = true,
            ),
        center =
            PhoneMapStartCenterContext(
                boundsReady = true,
                contextKey = "gpx=",
                gpxCenter = tracks,
                hasGpx = tracks != null,
                camera = { defaultPhoneMapCamera },
            ),
    )
}
