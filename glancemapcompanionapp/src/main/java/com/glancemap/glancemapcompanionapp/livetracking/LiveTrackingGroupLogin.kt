package com.glancemap.glancemapcompanionapp.livetracking

import com.glancemap.glancemapcompanionapp.R
import kotlinx.coroutines.launch

private const val GROUP_AVAILABLE = "Group available"

internal fun LiveTrackingScreenState.changeGroup(value: String) {
    group = value
    followerPassword = ""
    loginJoinStatusMessage = null
    pendingRegistrationGroup = null
    showCreateGroupDialog = false
    createGroupPasswordConfirmation = ""
}

internal fun LiveTrackingScreenState.changeParticipantPassword(value: String) {
    participantPassword = value
    followerPassword = ""
    if (pendingRegistrationGroup != group.trim()) {
        loginJoinStatusMessage = null
        pendingRegistrationGroup = null
        showCreateGroupDialog = false
        createGroupPasswordConfirmation = ""
    }
}

internal fun LiveTrackingScreenState.dismissCreateGroupDialog() {
    showCreateGroupDialog = false
    createGroupPasswordConfirmation = ""
}

/** Joins the group if it exists, or offers to create it. */
internal fun LiveTrackingScreenScope.loginOrJoinGroup() {
    state.loginJoinStatusMessage = validatePlanSettings(context::getString, state.group, state.participantPassword)
    if (state.loginJoinStatusMessage != null) return
    val cleanGroup = state.group.trim()
    state.isLoginJoinLoading = true
    state.loginJoinStatusMessage = textResources.getString(R.string.live_tracking_checking_group)
    coroutineScope.launch {
        runCatching {
            val client = ArkluzLiveTrackingClient(context)
            val checkResult = client.checkGroup(settings)
            if (checkResult.groupAvailable) {
                state.pendingRegistrationGroup = cleanGroup
                GROUP_AVAILABLE
            } else {
                checkNotNull(checkResult.viewerPassword) {
                    textResources.getString(R.string.live_tracking_viewer_password_missing)
                }.let { state.followerPassword = it }
                textResources.getString(R.string.live_tracking_connected)
            }
        }.onSuccess { status ->
            if (status == GROUP_AVAILABLE) {
                state.loginJoinStatusMessage = textResources.getString(R.string.live_tracking_group_does_not_exist)
                state.createGroupPasswordConfirmation = ""
                state.showCreateGroupDialog = true
            } else {
                restoreGroupProfile(cleanGroup)
                state.loginJoinStatusMessage =
                    textResources.getString(R.string.live_tracking_connected_to_group, cleanGroup)
            }
        }.onFailure { error ->
            state.loginJoinStatusMessage =
                textResources.getString(R.string.live_tracking_unable_to_connect_value, failureMessage(error))
        }
        state.isLoginJoinLoading = false
    }
}

/** Creates the group once the password has been typed twice the same. */
internal fun LiveTrackingScreenScope.confirmCreateGroup() {
    state.loginJoinStatusMessage = validatePlanSettings(context::getString, state.group, state.participantPassword)
    if (state.loginJoinStatusMessage != null) return
    if (state.createGroupPasswordConfirmation.trim() != state.participantPassword.trim()) {
        state.loginJoinStatusMessage =
            textResources.getString(R.string.live_tracking_password_confirmation_does_not_match)
        return
    }
    state.showCreateGroupDialog = false
    state.isLoginJoinLoading = true
    state.loginJoinStatusMessage = textResources.getString(R.string.live_tracking_creating_group)
    coroutineScope.launch {
        runCatching {
            val client = ArkluzLiveTrackingClient(context)
            val registerResult = client.registerGroup(settings)
            val viewerPassword =
                registerResult.viewerPassword
                    ?: client.checkGroup(settings).viewerPassword
            checkNotNull(viewerPassword) {
                textResources.getString(R.string.live_tracking_group_created_but_viewer_password_was_not)
            }.let { state.followerPassword = it }
            state.pendingRegistrationGroup = null
            state.createGroupPasswordConfirmation = ""
            textResources.getString(R.string.live_tracking_created_connected)
        }.onSuccess { status ->
            val cleanGroup = state.group.trim()
            restoreGroupProfile(cleanGroup)
            state.loginJoinStatusMessage =
                textResources.getString(R.string.live_tracking_value_to_value, status, cleanGroup)
        }.onFailure { error ->
            state.loginJoinStatusMessage =
                textResources.getString(R.string.live_tracking_unable_to_create_group_value, failureMessage(error))
        }
        state.isLoginJoinLoading = false
    }
}
