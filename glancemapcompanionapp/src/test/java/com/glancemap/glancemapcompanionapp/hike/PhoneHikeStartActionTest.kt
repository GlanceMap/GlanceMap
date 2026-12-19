package com.glancemap.glancemapcompanionapp.hike

import com.glancemap.glancemapcompanionapp.map.guidance.PhoneGuidanceMessage
import com.glancemap.glancemapcompanionapp.map.guidance.PhoneGuidanceUiState
import com.glancemap.glancemapcompanionapp.map.guidance.buildPhoneGuidanceSession
import org.junit.Assert.assertEquals
import org.junit.Test

class PhoneHikeStartActionTest {
    private val route = hikeRoute()
    private val action = PhoneHikeStartAction(startingKey = null) {}

    @Test
    fun startStaysOfferedWhileGuidanceFollowsAnotherRouteSoItCanAskToSwitch() {
        val other = route.copy(trackId = "gpx/other")
        val guided = PhoneGuidanceUiState(session = buildPhoneGuidanceSession(phoneHikeGuidanceDraft(other)))

        assertEquals(PhoneHikeStartState.READY, phoneHikeStartState(action, route, guided = false, guided))
        assertEquals(PhoneHikeStartState.HIDDEN, phoneHikeStartState(action, route, guided = true, guided))
    }

    @Test
    fun startWaitsWhileAnotherStartIsLoading() {
        val loading = PhoneGuidanceUiState(message = PhoneGuidanceMessage.LOADING)

        assertEquals(PhoneHikeStartState.BUSY, phoneHikeStartState(action, route, guided = false, loading))
        assertEquals(
            PhoneHikeStartState.BUSY,
            phoneHikeStartState(PhoneHikeStartAction("gpx/other") {}, route, false, PhoneGuidanceUiState()),
        )
        assertEquals(
            PhoneHikeStartState.STARTING,
            phoneHikeStartState(PhoneHikeStartAction(route.trackId) {}, route, false, PhoneGuidanceUiState()),
        )
        assertEquals(PhoneHikeStartState.READY, phoneHikeStartState(action, route, false, PhoneGuidanceUiState()))
    }
}
