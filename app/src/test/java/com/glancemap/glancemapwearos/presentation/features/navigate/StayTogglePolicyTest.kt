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

    @Test
    fun aTapOpensTheSettingsOnceAndroidStopsShowingTheRequest() {
        // First refusal: Android wants an explanation and still shows the request.
        val afterFirstRefusal = notificationRequestNoLongerShown(granted = false, explanationWanted = true)
        assertFalse(notificationsNeedSettings(false, afterFirstRefusal, explanationWanted = true))

        // Second refusal: the request would show nothing.
        val afterSecondRefusal = notificationRequestNoLongerShown(granted = false, explanationWanted = false)
        assertTrue(notificationsNeedSettings(false, afterSecondRefusal, explanationWanted = false))

        // Android shows the request again, for example after a change in the watch settings.
        assertFalse(notificationsNeedSettings(false, afterSecondRefusal, explanationWanted = true))
    }

    @Test
    fun aTapAsksTheSystemWhenItNeverDidAndOpensTheSettingsWhenOnlyTheyCanHelp() {
        assertFalse(notificationsNeedSettings(false, requestNoLongerShown = false, explanationWanted = false))
        assertTrue(notificationsNeedSettings(true, requestNoLongerShown = false, explanationWanted = false))
        assertFalse(notificationRequestNoLongerShown(granted = true, explanationWanted = false))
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
