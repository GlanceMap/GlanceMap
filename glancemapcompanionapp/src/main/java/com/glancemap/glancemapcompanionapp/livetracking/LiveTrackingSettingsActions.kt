package com.glancemap.glancemapcompanionapp.livetracking

import com.glancemap.glancemapcompanionapp.R
import kotlinx.coroutines.launch

/** Loads the saved settings of the group just joined and opens the settings page. */
internal fun LiveTrackingScreenScope.restoreGroupProfile(groupName: String) {
    val profile = LiveTrackingPreferences.loadGroupSettings(context, groupName)
    profile?.let(state::applySettingsSnapshot)
    val connectedSettings = state.currentSettingsSnapshot()
    LiveTrackingPreferences.save(context, connectedSettings)
    state.settingsSnapshot = connectedSettings
    state.saveSettingsStatusMessage = null
    state.page = LiveTrackingPage.SETUP
}

/** Checks the settings and SMS alerts, then saves them on the server and on the phone. */
internal fun LiveTrackingScreenScope.saveSettings(exitAfterSave: Boolean = false) {
    state.saveSettingsStatusMessage = startSettingsProblem()
    if (state.saveSettingsStatusMessage != null) return

    val committedNotificationEmails =
        resolvedEmailAddresses(state.notificationEmailAddresses, state.notificationEmailInput)
    val committedAlertRecipients =
        resolvedAlertRecipients(state.alertRecipients, state.alertRecipientInput)
    val committed =
        CommittedAlertSettings(
            notificationEmails = committedNotificationEmails,
            alertRecipients = committedAlertRecipients,
            settingsForSave =
                settings.copy(
                    notificationEmails = committedNotificationEmails.joinToString(","),
                    alertEmails = committedAlertRecipients.joinToString(","),
                ),
        )

    state.isSavingSettings = true
    state.saveSettingsStatusMessage = textResources.getString(R.string.live_tracking_checking_sms_alerts)
    coroutineScope.launch {
        runCatching { unsupportedSmsRecipients(committedAlertRecipients) }
            .onSuccess { unsupportedRecipients ->
                if (unsupportedRecipients.isNotEmpty()) {
                    val message = unsupportedSmsRecipientMessage(unsupportedRecipients)
                    state.alertRecipientWarning = message
                    state.saveSettingsStatusMessage = message
                } else {
                    saveCheckedSettings(committed, exitAfterSave)
                }
            }.onFailure { error ->
                state.saveSettingsStatusMessage =
                    textResources.getString(
                        R.string.live_tracking_could_not_verify_sms_alerts_value,
                        failureMessage(error),
                    )
            }
        state.isSavingSettings = false
    }
}

/** The recipient lists as they will be saved, with any typed address added. */
private class CommittedAlertSettings(
    val notificationEmails: List<String>,
    val alertRecipients: List<String>,
    val settingsForSave: LiveTrackingSettings,
)

private suspend fun LiveTrackingScreenScope.saveCheckedSettings(
    committed: CommittedAlertSettings,
    exitAfterSave: Boolean,
) {
    state.saveSettingsStatusMessage = textResources.getString(R.string.live_tracking_saving_settings)
    runCatching {
        ArkluzLiveTrackingClient(context).saveSettings(committed.settingsForSave)
    }.onSuccess { result ->
        val committedFollowerPassword = result.viewerPassword ?: state.followerPassword
        val committedSettings =
            state.currentSettingsSnapshot(
                committedNotificationEmails = committed.notificationEmails,
                committedAlertRecipients = committed.alertRecipients,
                committedFollowerPassword = committedFollowerPassword,
            )
        state.followerPassword = committedFollowerPassword
        state.notificationEmailAddresses = committed.notificationEmails
        state.notificationEmailInput = ""
        state.alertRecipients = committed.alertRecipients
        state.alertRecipientInput = ""
        state.alertRecipientStatusMessage = null
        state.alertRecipientWarning = null
        LiveTrackingPreferences.save(context, committedSettings)
        LiveTrackingPreferences.saveGroupSettings(context, committedSettings)
        state.settingsSnapshot = committedSettings
        if (inputs.sessionState.isTracking) {
            LiveTrackingService.updateAlertSettings(
                context = context,
                notificationEmails = committed.settingsForSave.notificationEmails,
                alertEmails = committed.settingsForSave.alertEmails,
                stuckAlarmMinutes = committed.settingsForSave.stuckAlarmMinutes,
            )
        }
        state.saveSettingsStatusMessage = textResources.getString(R.string.live_tracking_settings_saved)
        if (exitAfterSave) {
            state.page = LiveTrackingPage.MAIN
        }
    }.onFailure { error ->
        state.saveSettingsStatusMessage =
            textResources.getString(R.string.live_tracking_save_failed_value, failureMessage(error))
    }
}

/** Leaves the settings page, first asking to save if anything changed. */
internal fun LiveTrackingScreenScope.requestLeaveSettings() {
    val hasPendingRecipientInput =
        state.notificationEmailInput.isNotBlank() || state.alertRecipientInput.isNotBlank()
    if (
        hasPendingRecipientInput ||
        state.settingsSnapshot?.let { it != state.currentSettingsSnapshot() } == true
    ) {
        state.showUnsavedSettingsDialog = true
    } else {
        state.page = LiveTrackingPage.MAIN
    }
}

/** Back on the setup page: the settings page may ask to save; joining a group just goes back. */
internal fun LiveTrackingScreenScope.leaveSetupPage() {
    if (state.isConnected) {
        requestLeaveSettings()
    } else {
        state.page = LiveTrackingPage.MAIN
    }
}

internal fun LiveTrackingScreenScope.openSetupPage() {
    if (state.isConnected) {
        state.settingsSnapshot = state.currentSettingsSnapshot()
    }
    state.page = LiveTrackingPage.SETUP
}

/** Stops the session and forgets the group so another one can be joined. */
internal fun LiveTrackingScreenScope.disconnectAndPrepareGroupSetup() {
    LiveTrackingService.stop(context)
    LiveTrackingPreferences.clear(context)
    state.resetForGroupChange()
}

/** Switches between the Arkluz production and development servers while no session uses either. */
internal fun LiveTrackingScreenScope.toggleTrackingEndpoint() {
    if (!inputs.sessionState.isTracking && inputs.activeSessionTrackingUrl == null) {
        state.trackingEndpoint =
            if (state.trackingEndpoint == ArkluzTrackingEndpoint.DEVELOPMENT) {
                ArkluzTrackingEndpoint.PRODUCTION
            } else {
                ArkluzTrackingEndpoint.DEVELOPMENT
            }
        LiveTrackingPreferences.saveEndpoint(context, state.trackingEndpoint)
    }
}
