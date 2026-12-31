package com.glancemap.glancemapcompanionapp.livetracking

import androidx.lifecycle.ViewModel

/**
 * What the user typed on the live tracking page and has not saved yet, copied out of [LiveTrackingScreenState].
 * Requests under way and their messages are left out: they stop with the screen, so their busy signs must too.
 */
internal class LiveTrackingTypedForm(
    state: LiveTrackingScreenState,
) {
    private val page = state.page
    private val group = state.group
    private val participantPassword = state.participantPassword
    private val followerPassword = state.followerPassword
    private val userName = state.userName
    private val notificationEmailInput = state.notificationEmailInput
    private val notificationEmailAddresses = state.notificationEmailAddresses
    private val alertRecipientInput = state.alertRecipientInput
    private val alertRecipients = state.alertRecipients
    private val stuckAlarmMinutes = state.stuckAlarmMinutes
    private val updateIntervalSeconds = state.updateIntervalSeconds
    private val settingsSnapshot = state.settingsSnapshot
    private val pendingRegistrationGroup = state.pendingRegistrationGroup
    private val showCreateGroupDialog = state.showCreateGroupDialog
    private val createGroupPasswordConfirmation = state.createGroupPasswordConfirmation

    fun restoreInto(state: LiveTrackingScreenState) {
        state.page = page
        state.group = group
        state.participantPassword = participantPassword
        state.followerPassword = followerPassword
        state.userName = userName
        state.notificationEmailInput = notificationEmailInput
        state.notificationEmailAddresses = notificationEmailAddresses
        state.alertRecipientInput = alertRecipientInput
        state.alertRecipients = alertRecipients
        state.stuckAlarmMinutes = stuckAlarmMinutes
        state.updateIntervalSeconds = updateIntervalSeconds
        state.settingsSnapshot = settingsSnapshot
        state.pendingRegistrationGroup = pendingRegistrationGroup
        state.showCreateGroupDialog = showCreateGroupDialog
        state.createGroupPasswordConfirmation = createGroupPasswordConfirmation
    }
}

/**
 * Holds the typed form while the phone rotates, folds or is resized, and only then. It holds group passwords, so it
 * stays in memory: never put it in `rememberSaveable`, which Android can write to storage.
 */
internal class LiveTrackingTypedFormHolder : ViewModel() {
    private var form: LiveTrackingTypedForm? = null

    fun keep(typed: LiveTrackingTypedForm) {
        form = typed
    }

    fun take(): LiveTrackingTypedForm? = form.also { form = null }
}
