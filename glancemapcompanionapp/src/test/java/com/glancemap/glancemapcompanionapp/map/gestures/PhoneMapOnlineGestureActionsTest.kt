package com.glancemap.glancemapcompanionapp.map.gestures

import androidx.compose.runtime.mutableStateOf
import com.glancemap.glancemapcompanionapp.map.controls.PhoneMapMode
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
}
