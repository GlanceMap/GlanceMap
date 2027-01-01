package com.glancemap.glancemapcompanionapp.livetracking

import android.net.Uri
import androidx.activity.compose.ManagedActivityResultLauncher
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R

/** Offers the GPX last sent to the watch as the planned route. */
@Composable
internal fun UseLastTransferGpxDialog(
    scope: LiveTrackingScreenScope,
    args: LiveTrackingScreenArgs,
    gpxPicker: ManagedActivityResultLauncher<Array<String>, Uri?>,
) {
    val state = scope.state
    val lastTransferGpxUri = args.lastTransferGpxUri
    if (!state.showUseLastTransferGpxDialog || lastTransferGpxUri == null) return
    AlertDialog(
        onDismissRequest = { state.showUseLastTransferGpxDialog = false },
        title = { Text(stringResource(R.string.live_tracking_use_selected_gpx_title)) },
        text = {
            Text(
                args.lastTransferGpxName
                    .ifBlank { stringResource(R.string.live_tracking_last_selected_gpx) },
            )
        },
        confirmButton = {
            Button(
                onClick = {
                    state.showUseLastTransferGpxDialog = false
                    scope.selectPlannedGpx(
                        uri = lastTransferGpxUri,
                        name = args.lastTransferGpxName,
                    )
                },
            ) {
                Text(stringResource(R.string.live_tracking_action_use_this_gpx))
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = { state.showUseLastTransferGpxDialog = false }) {
                    Text(stringResource(R.string.common_action_cancel))
                }
                OutlinedButton(
                    onClick = {
                        state.showUseLastTransferGpxDialog = false
                        gpxPicker.launch(PLANNED_GPX_MIME_TYPES)
                    },
                ) {
                    Text(stringResource(R.string.live_tracking_action_choose_another))
                }
            }
        },
    )
}

@Composable
internal fun ChangeGroupDialog(scope: LiveTrackingScreenScope) {
    val state = scope.state
    if (!state.showChangeGroupDialog) return
    AlertDialog(
        onDismissRequest = { state.showChangeGroupDialog = false },
        title = { Text(stringResource(R.string.live_tracking_change_group_title)) },
        text = {
            Text(
                stringResource(
                    R.string.live_tracking_change_group_message,
                    state.group.trim().ifBlank {
                        stringResource(R.string.live_tracking_current_group)
                    },
                ),
            )
        },
        confirmButton = {
            Button(onClick = { scope.disconnectAndPrepareGroupSetup() }) {
                Text(stringResource(R.string.live_tracking_action_change_group))
            }
        },
        dismissButton = {
            TextButton(onClick = { state.showChangeGroupDialog = false }) {
                Text(stringResource(R.string.common_action_cancel))
            }
        },
    )
}

@Composable
internal fun UnsavedSettingsDialog(scope: LiveTrackingScreenScope) {
    val state = scope.state
    if (!state.showUnsavedSettingsDialog) return
    AlertDialog(
        onDismissRequest = { state.showUnsavedSettingsDialog = false },
        title = { Text(stringResource(R.string.live_tracking_save_settings_title)) },
        text = { Text(stringResource(R.string.live_tracking_save_settings_message)) },
        confirmButton = {
            Button(
                onClick = {
                    state.showUnsavedSettingsDialog = false
                    scope.saveSettings(exitAfterSave = true)
                },
                enabled = !state.isSavingSettings,
            ) {
                Text(stringResource(R.string.common_action_save))
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = { state.showUnsavedSettingsDialog = false }) {
                    Text(stringResource(R.string.common_action_cancel))
                }
                OutlinedButton(
                    onClick = {
                        state.settingsSnapshot?.let(state::applySettingsSnapshot)
                        state.showUnsavedSettingsDialog = false
                        state.page = LiveTrackingPage.MAIN
                    },
                ) {
                    Text(stringResource(R.string.common_action_discard))
                }
            }
        },
    )
}

/** Shown when Start found SMS alert recipients the server cannot reach. */
@Composable
internal fun UnsupportedSmsRecipientsDialog(state: LiveTrackingScreenState) {
    val phoneNumbers = state.unsupportedSmsRecipientsOnStart ?: return
    AlertDialog(
        onDismissRequest = { state.unsupportedSmsRecipientsOnStart = null },
        title = { Text(stringResource(R.string.live_tracking_sms_alerts_title)) },
        text = {
            Text(
                stringResource(
                    R.string.live_tracking_sms_alerts_message,
                    phoneNumbers.joinToString(),
                ),
            )
        },
        confirmButton = {
            Button(
                onClick = {
                    state.settingsSnapshot = state.currentSettingsSnapshot()
                    state.unsupportedSmsRecipientsOnStart = null
                    state.page = LiveTrackingPage.SETUP
                },
            ) {
                Text(stringResource(R.string.live_tracking_action_update_alerts))
            }
        },
        dismissButton = {
            TextButton(onClick = { state.unsupportedSmsRecipientsOnStart = null }) {
                Text(stringResource(R.string.common_action_cancel))
            }
        },
    )
}
