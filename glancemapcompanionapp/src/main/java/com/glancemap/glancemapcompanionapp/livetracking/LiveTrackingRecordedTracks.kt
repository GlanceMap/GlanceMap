package com.glancemap.glancemapcompanionapp.livetracking

import android.net.Uri
import androidx.activity.compose.ManagedActivityResultLauncher
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import com.glancemap.glancemapcompanionapp.R
import kotlinx.coroutines.launch

/**
 * Asks where to save a downloaded recorded track. A download not yet saved is deleted when the page
 * closes.
 */
@Composable
internal fun rememberRecordedTrackSavePicker(
    scope: LiveTrackingScreenScope,
): ManagedActivityResultLauncher<String, Uri?> {
    val picker =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.CreateDocument("application/gpx+xml"),
        ) { uri -> scope.saveRecordedTrack(uri) }
    DisposableEffect(Unit) {
        onDispose {
            scope.state.pendingRecordedTrackDownload?.delete()
        }
    }
    return picker
}

private fun LiveTrackingScreenScope.saveRecordedTrack(uri: Uri?) {
    val download = state.pendingRecordedTrackDownload
    state.pendingRecordedTrackDownload = null
    if (uri == null || download == null) {
        download?.delete()
        state.isDownloadingRecordedTrack = false
        if (download != null) {
            state.recordedTrackDownloadStatusMessage =
                textResources.getString(R.string.live_tracking_download_cancelled)
        }
        return
    }

    state.recordedTrackDownloadStatusMessage = textResources.getString(R.string.live_tracking_saving_recorded_gpx)
    coroutineScope.launch {
        runCatching {
            ArkluzLiveTrackingClient(context).saveRecordedGpx(
                download = download,
                outputUri = uri,
            )
        }.onSuccess {
            state.recordedTrackDownloadStatusMessage =
                textResources.getString(R.string.live_tracking_recorded_gpx_downloaded)
        }.onFailure { error ->
            state.recordedTrackDownloadStatusMessage =
                textResources.getString(R.string.live_tracking_download_failed_value, failureMessage(error))
        }
        state.isDownloadingRecordedTrack = false
    }
}

private fun LiveTrackingScreenScope.downloadRecordedTrack(
    target: RecordedTrackDownloadTarget,
    savePicker: ManagedActivityResultLauncher<String, Uri?>,
) {
    state.isDownloadingRecordedTrack = true
    state.recordedTrackDownloadStatusMessage = textResources.getString(R.string.live_tracking_downloading_recorded_gpx)
    val downloadSettings =
        LiveTrackingSettings(
            trackingUrl = effectiveTrackingUrl,
            updateIntervalSeconds = state.updateIntervalSeconds,
            group = state.group,
            participantPassword = state.participantPassword,
            followerPassword = state.followerPassword,
            userName = state.userName,
            notificationEmails = "",
            alertEmails = "",
            stuckAlarmMinutes = state.stuckAlarmMinutes,
            comments = "",
            gpxUri = null,
            gpxName = "",
        )
    coroutineScope.launch {
        runCatching {
            ArkluzLiveTrackingClient(context).downloadRecordedGpx(
                settings = downloadSettings,
                userOnly = target == RecordedTrackDownloadTarget.USER,
                fallbackFileName =
                    recordedTrackDownloadFilename(
                        group = state.group,
                        userName = state.userName,
                        target = target,
                    ),
            )
        }.onSuccess { download ->
            state.pendingRecordedTrackDownload?.delete()
            state.pendingRecordedTrackDownload = download
            state.recordedTrackDownloadStatusMessage =
                textResources.getString(R.string.live_tracking_choose_where_to_save_the_recorded_gpx)
            savePicker.launch(download.suggestedFileName)
        }.onFailure { error ->
            state.recordedTrackDownloadStatusMessage =
                textResources.getString(R.string.live_tracking_download_failed_value, failureMessage(error))
            state.isDownloadingRecordedTrack = false
        }
    }
}

/** Downloads the user's own recorded track, then asks where to save it. */
internal fun LiveTrackingScreenScope.downloadUserTrack(savePicker: ManagedActivityResultLauncher<String, Uri?>) {
    state.recordedTrackDownloadStatusMessage =
        validateRecordedTrackDownloadSettings(
            context::getString,
            group = state.group,
            followerPassword = state.followerPassword,
            userName = state.userName,
            userOnly = true,
        )
    if (state.recordedTrackDownloadStatusMessage == null) {
        downloadRecordedTrack(RecordedTrackDownloadTarget.USER, savePicker)
    }
}

/** Deletes the group's recorded tracks on the server. */
internal fun LiveTrackingScreenScope.deleteRecordedTracks() {
    state.deleteTracksStatusMessage = validatePlanSettings(context::getString, state.group, state.participantPassword)
    if (state.deleteTracksStatusMessage != null) return
    state.isDeletingTracks = true
    state.deleteTracksStatusMessage = textResources.getString(R.string.live_tracking_deleting_recorded_tracks)
    coroutineScope.launch {
        runCatching {
            ArkluzLiveTrackingClient(context).deleteRecordedTracks(settings)
        }.onSuccess { result ->
            state.deleteTracksStatusMessage =
                result.message.takeUnless { it == "Server accepted request" }
                    ?: textResources.getString(R.string.live_tracking_recorded_tracks_deleted)
        }.onFailure { error ->
            state.deleteTracksStatusMessage =
                textResources.getString(R.string.live_tracking_delete_failed_value, failureMessage(error))
        }
        state.isDeletingTracks = false
    }
}
