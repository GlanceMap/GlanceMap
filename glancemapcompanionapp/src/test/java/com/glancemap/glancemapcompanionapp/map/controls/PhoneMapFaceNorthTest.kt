package com.glancemap.glancemapcompanionapp.map.controls

import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneMapFaceNorthTest {
    @Test
    fun headingUpTurnsNorthUpAndKeepsFollowingWithoutACameraCommand() {
        val state = PhoneMapUiState(mapMode = PhoneMapMode(orientation = PhoneMapOrientation.HEADING_UP))

        val north = state.faceNorth()

        assertEquals(PhoneMapMode(), north.mapMode)
        assertEquals(PhoneMapFollowMode.FOLLOW_LOCATION, north.mapMode.follow)
        assertNull(north.cameraCommand)
        assertEquals(state.nextCameraCommandId, north.nextCameraCommandId)
    }

    @Test
    fun handTurnedFreeMapTurnsNorthWithACommandThatKeepsZoomAndFreeMode() {
        val turned = PhoneMapMode().detachAfterManualRotation(73f)
        val state = PhoneMapUiState(mapMode = turned, nextCameraCommandId = 7L)

        val north = state.faceNorth()

        assertEquals(PhoneMapMode(follow = PhoneMapFollowMode.FREE), north.mapMode)
        val command = requireNotNull(north.cameraCommand)
        assertEquals(7L, command.id)
        assertTrue(command.northUp)
        assertNull(command.target)
        assertEquals(0, command.zoomDelta)
        assertEquals(12.5, command.requestedZoom(12.5, 400.0, 256.0), 0.0)
        assertEquals(8L, north.nextCameraCommandId)
    }

    @Test
    fun alreadyNorthUpAndNotTurnedChangesNothing() {
        val following = PhoneMapUiState()
        val free = PhoneMapUiState(mapMode = PhoneMapMode(follow = PhoneMapFollowMode.FREE))

        assertEquals(following, following.faceNorth())
        assertEquals(free, free.faceNorth())
    }

    @Test
    fun offlineMatchesTheOfflineModeButtonWithoutACameraCommand() {
        val rotated = PhoneMapMode().toggleOfflineMode().withManualBearing(120f)
        val state = PhoneMapUiState(mapMode = rotated)

        val north = state.faceNorth()

        assertEquals(state.toggleMapOrientation(), north)
        assertEquals(rotated.toggleOrientation(), rotated.faceNorth())
        assertNull(north.cameraCommand)
    }
}
