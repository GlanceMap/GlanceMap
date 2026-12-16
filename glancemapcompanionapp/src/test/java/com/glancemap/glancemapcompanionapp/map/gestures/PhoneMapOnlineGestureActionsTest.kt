package com.glancemap.glancemapcompanionapp.map.gestures

import androidx.compose.runtime.mutableStateOf
import com.glancemap.glancemapcompanionapp.hike.ActivityPlaybackController
import com.glancemap.glancemapcompanionapp.map.controls.PhoneMapFollowMode
import com.glancemap.glancemapcompanionapp.map.controls.PhoneMapMode
import com.glancemap.glancemapcompanionapp.map.mapsforge.phoneMapsforgeShouldReportPan
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneMapOnlineGestureActionsTest {
    @Test
    fun panNotifiesDiscoveryBeforeDetachingAndRotationUsesCurrentMode() {
        val ui = mutableStateOf(PhoneMapUiState())
        val gesture = mutableStateOf(PhoneOnlineGestureState())
        val modesAtPan = mutableListOf<PhoneMapMode>()
        val actions = phoneMapOnlineGestureActions(ui, gesture) { modesAtPan.add(ui.value.mapMode) }
        val initialMode = ui.value.mapMode
        actions.onUserPan(45f)
        assertEquals(listOf(initialMode), modesAtPan)
        assertEquals(initialMode.detachFromLocation(45f), ui.value.mapMode)
        val detached = ui.value.mapMode
        actions.onUserRotation(90f)
        assertEquals(detached.withManualBearing(90f), ui.value.mapMode)
    }

    @Test
    fun gestureActivityAndSuppressionReadCurrentState() {
        val ui = mutableStateOf(PhoneMapUiState())
        val gesture = mutableStateOf(PhoneOnlineGestureState())
        val actions = phoneMapOnlineGestureActions(ui, gesture) {}
        assertEquals(gesture.value.shouldSuppressPan(ui.value.mapMode.follow), actions.shouldSuppressPan())
        actions.onGestureActiveChanged(PhoneOnlineGestureType.SCALE, true)
        assertTrue(gesture.value.isActive)
        assertEquals(gesture.value.shouldSuppressPan(ui.value.mapMode.follow), actions.shouldSuppressPan())
        actions.onGestureActiveChanged(PhoneOnlineGestureType.SCALE, false)
        assertFalse(gesture.value.isActive)
    }

    @Test
    fun aDragPausesPlaybackFollowingButAPinchDoesNot() {
        val gesture = mutableStateOf(PhoneOnlineGestureState())
        val playback = ActivityPlaybackController()
        val actions = phoneMapOnlineGestureActions(mutableStateOf(PhoneMapUiState()), gesture, playback) {}
        actions.onGestureActiveChanged(PhoneOnlineGestureType.SCALE, true)
        actions.onUserPan(0f)
        assertTrue(playback.isFollowing)
        actions.onGestureActiveChanged(PhoneOnlineGestureType.SCALE, false)
        actions.onUserPan(0f)
        assertFalse(playback.isFollowing)
    }

    @Test
    fun twoFingersOnAnOfflineMapZoomAroundAFollowedPlaybackMarker() {
        val free = PhoneMapFollowMode.FREE
        assertTrue(phoneMapsforgeShouldReportPan(free, isTwoFingerActive = true))
        assertTrue(phoneMapsforgeShouldReportPan(free, isTwoFingerActive = false, isFollowingPlayback = true))
        assertFalse(phoneMapsforgeShouldReportPan(free, isTwoFingerActive = true, isFollowingPlayback = true))
        assertFalse(phoneMapsforgeShouldReportPan(PhoneMapFollowMode.FOLLOW_LOCATION, isTwoFingerActive = true))
    }
}
