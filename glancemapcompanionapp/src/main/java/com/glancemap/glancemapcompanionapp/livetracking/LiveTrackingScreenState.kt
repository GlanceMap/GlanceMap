package com.glancemap.glancemapcompanionapp.livetracking

import android.content.Context
import android.net.Uri
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel

internal enum class LiveTrackingPage {
    MAIN,
    SETUP,
}

internal enum class EmailPickerTarget {
    NOTIFICATION,
    ALERT,
}

internal enum class ExternalSettingsStartStep {
    BACKGROUND_LOCATION,
    BATTERY_OPTIMIZATION,
}

internal enum class RecordedTrackDownloadTarget {
    USER,
    GROUP,
}

/**
 * The live tracking page's UI state: the group, the settings form, the planned route and the progress of
 * each request. [start] holds the steps of starting a session.
 */
@Stable
internal class LiveTrackingScreenState(
    saved: SavedLiveTrackingSettings,
    draft: SavedLiveTrackingDraft,
    endpoint: ArkluzTrackingEndpoint,
    val start: LiveTrackingStartState,
) {
    var page by mutableStateOf(LiveTrackingPage.MAIN)
    var group by mutableStateOf(saved.group)
    var participantPassword by mutableStateOf(saved.participantPassword)
    var followerPassword by mutableStateOf(saved.followerPassword)
    var userName by mutableStateOf(saved.userName)
    var notificationEmailInput by mutableStateOf("")
    var notificationEmailAddresses by mutableStateOf(saved.notificationEmailAddresses)
    var alertRecipientInput by mutableStateOf("")
    var alertRecipients by mutableStateOf(saved.alertRecipients)
    var isValidatingAlertRecipient by mutableStateOf(false)
    var alertRecipientStatusMessage by mutableStateOf<String?>(null)
    var alertRecipientWarning by mutableStateOf<String?>(null)
    var unsupportedSmsRecipientsOnStart by mutableStateOf<List<String>?>(null)
    var stuckAlarmMinutes by mutableStateOf(saved.stuckAlarmMinutes)
    var comments by mutableStateOf(draft.comments)
    var trackingEndpoint by mutableStateOf(endpoint)
    var updateIntervalSeconds by mutableStateOf(saved.updateIntervalSeconds)
    var selectedGpxUri by mutableStateOf(draft.gpxUri.takeIf(String::isNotBlank)?.let(Uri::parse))
    var selectedGpxName by mutableStateOf(draft.gpxName)
    var isStartingSession by mutableStateOf(false)
    var validationMessage by mutableStateOf<String?>(null)
    var sendStatusMessage by mutableStateOf<String?>(null)
    var loginJoinStatusMessage by mutableStateOf<String?>(null)
    var isLoginJoinLoading by mutableStateOf(false)
    var saveSettingsStatusMessage by mutableStateOf<String?>(null)
    var isSavingSettings by mutableStateOf(false)
    var settingsSnapshot by mutableStateOf<SavedLiveTrackingSettings?>(null)
    var showUnsavedSettingsDialog by mutableStateOf(false)
    var showChangeGroupDialog by mutableStateOf(false)
    var pendingRegistrationGroup by mutableStateOf<String?>(null)
    var showCreateGroupDialog by mutableStateOf(false)
    var createGroupPasswordConfirmation by mutableStateOf("")
    var isSendingPlan by mutableStateOf(false)
    var deleteTracksStatusMessage by mutableStateOf<String?>(null)
    var isDeletingTracks by mutableStateOf(false)
    var recordedTrackDownloadStatusMessage by mutableStateOf<String?>(null)
    var isDownloadingRecordedTrack by mutableStateOf(false)
    var pendingRecordedTrackDownload by mutableStateOf<ArkluzRecordedGpxDownload?>(null)
    var planSent by mutableStateOf(false)
    var emailPickerTarget by mutableStateOf<EmailPickerTarget?>(null)
    var showUseLastTransferGpxDialog by mutableStateOf(false)

    val isConnected: Boolean
        get() = followerPassword.isNotBlank()

    val hasPlanContent: Boolean
        get() = selectedGpxUri != null || comments.isNotBlank()

    val canStart: Boolean
        get() =
            group.isNotBlank() &&
                participantPassword.isNotBlank() &&
                followerPassword.isNotBlank() &&
                userName.isNotBlank()

    fun currentSettingsSnapshot(
        committedNotificationEmails: List<String> = notificationEmailAddresses,
        committedAlertRecipients: List<String> = alertRecipients,
        committedFollowerPassword: String = followerPassword,
    ): SavedLiveTrackingSettings =
        SavedLiveTrackingSettings(
            group = group.trim(),
            participantPassword = participantPassword.trim(),
            followerPassword = committedFollowerPassword.trim(),
            userName = userName.trim(),
            notificationEmailAddresses = committedNotificationEmails,
            alertRecipients = committedAlertRecipients,
            stuckAlarmMinutes = stuckAlarmMinutes,
            updateIntervalSeconds = updateIntervalSeconds,
        )

    fun applySettingsSnapshot(snapshot: SavedLiveTrackingSettings) {
        userName = snapshot.userName
        notificationEmailInput = ""
        notificationEmailAddresses = snapshot.notificationEmailAddresses
        alertRecipientInput = ""
        alertRecipients = snapshot.alertRecipients
        stuckAlarmMinutes = snapshot.stuckAlarmMinutes
        updateIntervalSeconds = snapshot.updateIntervalSeconds
        saveSettingsStatusMessage = null
    }

    /** Forgets the planned route and comments once the session has stopped. */
    fun clearPlanAfterStop() {
        clearPlanFields()
        sendStatusMessage = null
    }

    /** Clears the group and every setting so the user can join or create another group. */
    fun resetForGroupChange() {
        group = ""
        participantPassword = ""
        followerPassword = ""
        loginJoinStatusMessage = null
        validationMessage = null
        sendStatusMessage = null
        saveSettingsStatusMessage = null
        deleteTracksStatusMessage = null
        recordedTrackDownloadStatusMessage = null
        pendingRegistrationGroup = null
        showCreateGroupDialog = false
        createGroupPasswordConfirmation = ""
        userName = ""
        notificationEmailInput = ""
        notificationEmailAddresses = emptyList()
        alertRecipientInput = ""
        alertRecipients = emptyList()
        alertRecipientStatusMessage = null
        alertRecipientWarning = null
        stuckAlarmMinutes = DEFAULT_NO_MOVEMENT_ALERT_MINUTES
        updateIntervalSeconds = 60
        clearPlanFields()
        settingsSnapshot = null
        showChangeGroupDialog = false
        page = LiveTrackingPage.SETUP
    }

    private fun clearPlanFields() {
        comments = ""
        selectedGpxUri = null
        selectedGpxName = ""
        planSent = false
    }
}

@Composable
internal fun rememberLiveTrackingScreenState(): LiveTrackingScreenState {
    val context = LocalContext.current
    val typedForm: LiveTrackingTypedFormHolder = viewModel()
    val state = remember { liveTrackingScreenState(context).also { typedForm.take()?.restoreInto(it) } }
    val activity = LocalActivity.current
    DisposableEffect(state) {
        onDispose { if (activity?.isChangingConfigurations == true) typedForm.keep(LiveTrackingTypedForm(state)) }
    }
    return state
}

private fun liveTrackingScreenState(context: Context): LiveTrackingScreenState =
    LiveTrackingScreenState(
        saved = LiveTrackingPreferences.load(context),
        draft = LiveTrackingPreferences.loadDraft(context),
        endpoint = LiveTrackingPreferences.loadEndpoint(context),
        start = LiveTrackingStartState(context),
    )
