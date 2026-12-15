package com.glancemap.glancemapcompanionapp.livetracking

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.ManagedActivityResultLauncher
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.transfer.resolveUriDisplayName
import kotlinx.coroutines.launch

internal val PLANNED_GPX_MIME_TYPES = arrayOf("application/gpx+xml", "text/xml", "*/*")

/** Keeps the planned route and comments on the phone so they survive leaving the page. */
internal fun LiveTrackingScreenScope.savePlannedDraft(
    draftComments: String = state.comments,
    draftGpxUri: Uri? = state.selectedGpxUri,
    draftGpxName: String = state.selectedGpxName,
) {
    LiveTrackingPreferences.saveDraft(
        context = context,
        draft =
            SavedLiveTrackingDraft(
                comments = draftComments,
                gpxUri = draftGpxUri?.toString().orEmpty(),
                gpxName = draftGpxName,
            ),
    )
}

internal fun LiveTrackingScreenScope.selectPlannedGpx(
    uri: Uri,
    name: String,
) {
    val cleanName =
        name.ifBlank {
            resolveUriDisplayName(
                context,
                uri,
            ).ifBlank { textResources.getString(R.string.live_tracking_selected_gpx_fallback) }
        }
    state.selectedGpxUri = uri
    state.selectedGpxName = cleanName
    state.planSent = false
    state.sendStatusMessage = null
    savePlannedDraft(
        draftGpxUri = uri,
        draftGpxName = cleanName,
    )
}

internal fun LiveTrackingScreenScope.clearPlannedGpx() {
    state.selectedGpxUri = null
    state.selectedGpxName = ""
    state.planSent = false
    state.sendStatusMessage = null
    savePlannedDraft(
        draftGpxUri = null,
        draftGpxName = "",
    )
}

internal fun LiveTrackingScreenScope.changeComments(value: String) {
    state.comments = value
    state.planSent = false
    state.sendStatusMessage = null
    savePlannedDraft(draftComments = value)
}

/** Clears the planned route and its saved draft once the session has stopped. */
@Composable
internal fun LiveTrackingPlanResetEffect(scope: LiveTrackingScreenScope) {
    val status = scope.inputs.sessionState.status
    LaunchedEffect(status) {
        if (status == "Stopped") {
            scope.state.clearPlanAfterStop()
            LiveTrackingPreferences.clearDraft(scope.context)
        }
    }
}

@Composable
internal fun rememberPlannedGpxPicker(
    scope: LiveTrackingScreenScope,
): ManagedActivityResultLauncher<Array<String>, Uri?> =
    rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            scope.context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
        }
        scope.selectPlannedGpx(
            uri = uri,
            name = resolveUriDisplayName(scope.context, uri),
        )
    }

/** Offers the GPX just sent to the watch first, otherwise opens the file picker. */
internal fun LiveTrackingScreenScope.pickPlannedGpx(
    lastTransferGpxUri: Uri?,
    gpxPicker: ManagedActivityResultLauncher<Array<String>, Uri?>,
) {
    if (
        lastTransferGpxUri != null &&
        state.selectedGpxUri?.toString() != lastTransferGpxUri.toString()
    ) {
        state.showUseLastTransferGpxDialog = true
    } else {
        gpxPicker.launch(PLANNED_GPX_MIME_TYPES)
    }
}

/** Sends the planned route and comments to the group during a session. */
internal fun LiveTrackingScreenScope.sendPlannedRoute() {
    if (!inputs.sessionState.isTracking) {
        state.sendStatusMessage =
            textResources.getString(R.string.live_tracking_start_live_tracking_before_sending_a_route)
        return
    }
    state.validationMessage =
        validateAccountSettings(
            context::getString,
            group = state.group,
            participantPassword = state.participantPassword,
            followerPassword = state.followerPassword,
        ) ?: validatePendingRecipientInputs(
            context::getString,
            notificationEmailInput = state.notificationEmailInput,
            alertRecipientInput = state.alertRecipientInput,
        )
    if (state.validationMessage != null) return
    state.isSendingPlan = true
    state.sendStatusMessage = textResources.getString(R.string.live_tracking_sending_planned_route)
    coroutineScope.launch {
        runCatching {
            val client = ArkluzLiveTrackingClient(context)
            client.uploadPlannedRoute(settings)
        }.onSuccess { result ->
            state.planSent = true
            state.sendStatusMessage =
                result.message.ifBlank { textResources.getString(R.string.live_tracking_sent) }
        }.onFailure { error ->
            state.sendStatusMessage =
                textResources.getString(R.string.live_tracking_send_failed_value, failureMessage(error))
        }
        state.isSendingPlan = false
    }
}
