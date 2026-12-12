package com.glancemap.glancemapcompanionapp.livetracking

import android.net.Uri
import androidx.activity.compose.ManagedActivityResultLauncher
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.Dp
import com.glancemap.glancemapcompanionapp.layout.CompanionAdaptiveSpec

/** The live tracking page's parameters, as the host passes them. */
internal class LiveTrackingScreenArgs(
    val onBack: () -> Unit,
    val onOpenQuickGuide: () -> Unit,
    val lastTransferGpxUri: Uri?,
    val lastTransferGpxName: String,
)

/** The system screens the page opens: file pickers, contacts, permissions and settings. */
internal class LiveTrackingLaunchers(
    val gpxPicker: ManagedActivityResultLauncher<Array<String>, Uri?>,
    val recordedTrackSave: ManagedActivityResultLauncher<String, Uri?>,
    val contacts: LiveTrackingContactPickers,
    val start: LiveTrackingStartLaunchers,
)

@Composable
internal fun rememberLiveTrackingLaunchers(scope: LiveTrackingScreenScope): LiveTrackingLaunchers {
    val gpxPicker = rememberPlannedGpxPicker(scope)
    val recordedTrackSave = rememberRecordedTrackSavePicker(scope)
    val contacts = rememberLiveTrackingContactPickers(scope)
    val start = rememberLiveTrackingStartLaunchers(scope)
    return LiveTrackingLaunchers(gpxPicker, recordedTrackSave, contacts, start)
}

internal class LiveTrackingPageLayout(
    val mainScrollState: ScrollState,
    val setupScrollState: ScrollState,
    val contentSpacing: Dp,
    val isCompactLayout: Boolean,
    val adaptive: CompanionAdaptiveSpec,
)

@Composable
internal fun ColumnScope.LiveTrackingMainPage(
    scope: LiveTrackingScreenScope,
    args: LiveTrackingScreenArgs,
    launchers: LiveTrackingLaunchers,
    layout: LiveTrackingPageLayout,
) {
    val state = scope.state
    val sessionState = scope.inputs.sessionState
    val trackUrls = rememberTrackUrls(state, scope.effectiveTrackingUrl)
    MainTrackingContent(
        onBack = args.onBack,
        onOpenSetup = scope::openSetupPage,
        onOpenGuide = args.onOpenQuickGuide,
        isConnected = state.isConnected,
        isDevelopmentEndpoint = scope.effectiveTrackingUrl == ArkluzTrackingEndpoint.DEVELOPMENT.url,
        onToggleEndpoint = scope::toggleTrackingEndpoint,
        group = state.group,
        hasSelectedGpx = state.selectedGpxUri != null,
        selectedGpxName = state.selectedGpxName,
        comments = state.comments,
        onCommentsChange = scope::changeComments,
        onPickGpx = { scope.pickPlannedGpx(args.lastTransferGpxUri, launchers.gpxPicker) },
        onClearGpx = scope::clearPlannedGpx,
        showSendPlan = sessionState.isTracking,
        canSendPlan = sessionState.isTracking && state.hasPlanContent && state.isConnected,
        isSendingPlan = state.isSendingPlan,
        planSent = state.planSent,
        onSendPlan = scope::sendPlannedRoute,
        sessionState = sessionState,
        updateIntervalSeconds = state.updateIntervalSeconds,
        isStartingSession = state.isStartingSession,
        validationMessage = state.validationMessage,
        sendStatusMessage = state.sendStatusMessage,
        onStart = { scope.startLiveTracking(launchers.start) },
        onPause = { LiveTrackingService.pause(scope.context) },
        onResume = { LiveTrackingService.resume(scope.context) },
        onStop = { LiveTrackingService.stop(scope.context) },
        userName = state.userName,
        groupTrackUrl = trackUrls.group,
        userTrackUrl = trackUrls.user,
        recordedTrackDownloadStatusMessage = state.recordedTrackDownloadStatusMessage,
        isDownloadingRecordedTrack = state.isDownloadingRecordedTrack,
        isDeletingTracks = state.isDeletingTracks,
        deleteTracksStatusMessage = state.deleteTracksStatusMessage,
        onDeleteRecordedTracks = scope::deleteRecordedTracks,
        onDownloadUserTrack = { scope.downloadUserTrack(launchers.recordedTrackSave) },
        scrollState = layout.mainScrollState,
        contentSpacing = layout.contentSpacing,
        isCompactLayout = layout.isCompactLayout,
        isCompactScreen = layout.adaptive.isCompactScreen,
        adaptive = layout.adaptive,
    )
}

private class TrackUrls(
    val group: String,
    val user: String,
)

@Composable
private fun rememberTrackUrls(
    state: LiveTrackingScreenState,
    trackingUrl: String,
): TrackUrls =
    remember(state.group, state.followerPassword, state.userName, trackingUrl) {
        TrackUrls(
            group =
                arkluzTrackUrl(
                    baseUrl = trackingUrl,
                    group = state.group,
                    followerPassword = state.followerPassword,
                    user = null,
                    selectedUser = state.userName,
                ),
            user =
                arkluzTrackUrl(
                    baseUrl = trackingUrl,
                    group = state.group,
                    followerPassword = state.followerPassword,
                    user = state.userName,
                    selectedUser = null,
                ),
        )
    }

/** Joining or creating a group, shown on the setup page until the phone is connected to one. */
@Composable
internal fun ColumnScope.LiveTrackingLoginPage(
    scope: LiveTrackingScreenScope,
    layout: LiveTrackingPageLayout,
) {
    val state = scope.state
    LoginJoinContent(
        onBack = { state.page = LiveTrackingPage.MAIN },
        group = state.group,
        onGroupChange = state::changeGroup,
        participantPassword = state.participantPassword,
        onParticipantPasswordChange = state::changeParticipantPassword,
        isLoginJoinLoading = state.isLoginJoinLoading,
        loginJoinStatusMessage = state.loginJoinStatusMessage,
        onLoginJoin = scope::loginOrJoinGroup,
        showCreateGroupDialog = state.showCreateGroupDialog,
        createGroupPasswordConfirmation = state.createGroupPasswordConfirmation,
        onCreateGroupPasswordConfirmationChange = { state.createGroupPasswordConfirmation = it },
        onDismissCreateGroupDialog = state::dismissCreateGroupDialog,
        onConfirmCreateGroup = scope::confirmCreateGroup,
        scrollState = layout.setupScrollState,
        contentSpacing = layout.contentSpacing,
    )
}

/** The group's settings: name, notification emails, alerts and update interval. */
@Composable
internal fun ColumnScope.LiveTrackingSettingsPage(
    scope: LiveTrackingScreenScope,
    contacts: LiveTrackingContactPickers,
    layout: LiveTrackingPageLayout,
) {
    val state = scope.state
    SettingsContent(
        onBack = scope::requestLeaveSettings,
        group = state.group,
        onChangeGroup = { state.showChangeGroupDialog = true },
        userName = state.userName,
        onUserNameChange = state::changeUserName,
        notificationEmailInput = state.notificationEmailInput,
        onNotificationEmailInputChange = state::changeNotificationEmailInput,
        notificationEmailAddresses = state.notificationEmailAddresses,
        onNotificationEmailAdd = state::addNotificationEmail,
        onNotificationEmailRemove = state::removeNotificationEmail,
        onPickNotificationEmailFromContacts = { scope.pickContactEmail(EmailPickerTarget.NOTIFICATION, contacts) },
        alertRecipientInput = state.alertRecipientInput,
        onAlertRecipientInputChange = state::changeAlertRecipientInput,
        alertRecipients = state.alertRecipients,
        onAlertRecipientAdd = scope::addAlertRecipient,
        onAlertRecipientRemove = state::removeAlertRecipient,
        onPickAlertEmailFromContacts = { scope.pickContactEmail(EmailPickerTarget.ALERT, contacts) },
        onPickAlertPhoneFromContacts = { scope.pickContactPhone(contacts) },
        isValidatingAlertRecipient = state.isValidatingAlertRecipient,
        alertRecipientStatusMessage = state.alertRecipientStatusMessage ?: state.alertRecipientWarning,
        stuckAlarmMinutes = state.stuckAlarmMinutes,
        onStuckAlarmMinutesChange = state::changeStuckAlarmMinutes,
        updateIntervalSeconds = state.updateIntervalSeconds,
        onUpdateIntervalSecondsChange = state::changeUpdateIntervalSeconds,
        isSavingSettings = state.isSavingSettings,
        saveSettingsStatusMessage = state.saveSettingsStatusMessage,
        onSaveSettings = { scope.saveSettings(exitAfterSave = true) },
        scrollState = layout.setupScrollState,
        contentSpacing = layout.contentSpacing,
    )
}
