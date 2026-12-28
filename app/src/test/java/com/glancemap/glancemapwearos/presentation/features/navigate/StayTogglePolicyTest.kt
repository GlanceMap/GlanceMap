package com.glancemap.glancemapwearos.presentation.features.navigate

import com.glancemap.glancemapwearos.presentation.features.navigate.screen.NavigateStayFlowState
import com.glancemap.glancemapwearos.presentation.features.navigate.screen.NavigateStayPromptState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StayTogglePolicyTest {
    @Test
    fun onlyTurningStayOnIsExplained() {
        assertEquals(StayToggleAction.TURN_OFF, stayToggleAction(enabled = true, tipShown = false))
        assertEquals(StayToggleAction.SHOW_INFO, stayToggleAction(enabled = false, tipShown = false))
    }

    @Test
    fun laterChangesApplyTheRequestedDirection() {
        assertEquals(StayToggleAction.TURN_OFF, stayToggleAction(enabled = true, tipShown = true))
        assertEquals(StayToggleAction.TURN_ON, stayToggleAction(enabled = false, tipShown = true))
    }

    @Test
    fun stayIsShownAsOnOnlyWhileNotificationsAreAllowed() {
        assertTrue(stayShownAsOn(storedOn = true, notificationsAllowed = true))
        assertFalse(stayShownAsOn(storedOn = true, notificationsAllowed = false))
        assertFalse(stayShownAsOn(storedOn = false, notificationsAllowed = true))
    }

    @Test
    fun savedStayWithoutNotificationsLeadsToOneExplanationAndOneRequest() {
        val shownOn = stayShownAsOn(storedOn = true, notificationsAllowed = false)
        assertEquals(StayToggleAction.SHOW_INFO, stayToggleAction(shownOn, tipShown = false))

        var requests = 0
        val prompt = NavigateStayPromptState(showKeepAppOpenInfoDialog = true)
        val flow = stayFlow(prompt) { requests++ }
        flow.onContinueKeepAppOpen {
            flow.setPendingKeepAppOpen(true)
            flow.notificationPermissionPromptState.launchPermissionRequest()
        }

        assertEquals(1, requests)
        assertFalse(flow.showKeepAppOpenInfoDialog)
        assertFalse(flow.showNotificationPermissionDialog)
    }

    @Test
    fun continuingTheExplanationAlwaysTurnsStayOn() {
        var enableFlowRuns = 0
        val prompt = NavigateStayPromptState(pendingKeepAppOpen = false, showKeepAppOpenInfoDialog = true)
        stayFlow(prompt).onContinueKeepAppOpen { enableFlowRuns++ }
        assertEquals(1, enableFlowRuns)
    }

    private fun stayFlow(
        prompt: NavigateStayPromptState,
        onRequest: () -> Unit = {},
    ) = NavigateStayFlowState(
        keepAppOpen = false,
        keepAppOpenTipShown = false,
        locationPermissionState = LocationPermissionState(hasLocationPermission = true, launchPermissions = {}),
        notificationPermissionState = NotificationPermissionState(false, onRequest),
        prompt = prompt,
    )

    @Test
    fun stayExplanationIsNotRepeatedBeforeTheNotificationRequest() {
        assertEquals(StayNotificationAction.REQUEST_PERMISSION, stayNotificationAction(justExplained = true))
        assertEquals(StayNotificationAction.SHOW_EXPLANATION, stayNotificationAction(justExplained = false))
    }
}
