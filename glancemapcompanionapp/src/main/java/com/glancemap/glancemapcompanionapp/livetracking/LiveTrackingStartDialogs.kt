package com.glancemap.glancemapcompanionapp.livetracking

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.annotation.StringRes
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.glancemap.glancemapcompanionapp.R

/** The dialogs that explain a permission or setting while a session starts. */
@Composable
internal fun LiveTrackingStartDialogs(
    scope: LiveTrackingScreenScope,
    launchers: LiveTrackingStartLaunchers,
) {
    val start = scope.state.start
    if (start.showLocationDisclosureDialog) {
        StartStepDialog(
            text =
                StartStepText(
                    title = R.string.live_tracking_location_disclosure_title,
                    message = R.string.live_tracking_location_disclosure_message,
                ),
            confirm = StartStepAction(R.string.common_action_continue) { scope.confirmLocationDisclosure(launchers) },
            dismiss =
                StartStepAction(R.string.common_action_cancel) {
                    start.showLocationDisclosureDialog = false
                    scope.state.isStartingSession = false
                },
            onDismissRequest = {
                start.showLocationDisclosureDialog = false
                scope.state.isStartingSession = false
            },
        )
    }
    if (start.showNotificationPermissionWarningDialog) {
        StartStepDialog(
            text =
                StartStepText(
                    title = R.string.live_tracking_notifications_off_title,
                    message = R.string.live_tracking_notifications_off_message,
                ),
            confirm =
                StartStepAction(R.string.live_tracking_action_start_anyway) {
                    scope.continueStartWithBackgroundLocationProtection()
                },
            dismiss =
                StartStepAction(R.string.common_action_cancel) {
                    start.showNotificationPermissionWarningDialog = false
                    scope.state.isStartingSession = false
                },
            onDismissRequest = {
                start.showNotificationPermissionWarningDialog = false
                scope.state.isStartingSession = false
            },
        )
    }
    if (start.showBackgroundLocationDialog) {
        BackgroundLocationDialog(scope, launchers)
    }
    if (start.showBatteryOptimizationDialog) {
        BatteryOptimizationDialog(scope, launchers)
    }
}

@Composable
private fun BackgroundLocationDialog(
    scope: LiveTrackingScreenScope,
    launchers: LiveTrackingStartLaunchers,
) {
    val start = scope.state.start
    StartStepDialog(
        text =
            StartStepText(
                title = R.string.live_tracking_background_location_title,
                message = R.string.live_tracking_background_location_message,
            ),
        confirm =
            StartStepAction(R.string.live_tracking_action_open_location_settings) {
                start.showBackgroundLocationDialog = false
                scope.requestBackgroundLocation(launchers)
            },
        dismiss =
            StartStepAction(R.string.live_tracking_action_start_foreground_service) {
                start.showBackgroundLocationDialog = false
                scope.continueStartWithBatteryProtection()
            },
        onDismissRequest = {
            start.showBackgroundLocationDialog = false
            scope.state.isStartingSession = false
        },
    )
}

@Composable
private fun BatteryOptimizationDialog(
    scope: LiveTrackingScreenScope,
    launchers: LiveTrackingStartLaunchers,
) {
    val start = scope.state.start
    StartStepDialog(
        text =
            StartStepText(
                title = R.string.live_tracking_battery_optimization_title,
                message = R.string.live_tracking_battery_optimization_message,
            ),
        confirm =
            StartStepAction(R.string.live_tracking_action_open_battery_settings) {
                start.showBatteryOptimizationDialog = false
                runCatching {
                    start.pendingExternalSettingsStep = ExternalSettingsStartStep.BATTERY_OPTIMIZATION
                    launchers.externalSettings.launch(
                        Intent(
                            Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                            Uri.fromParts("package", scope.context.packageName, null),
                        ),
                    )
                }
            },
        dismiss =
            StartStepAction(R.string.live_tracking_action_start_anyway) {
                start.showBatteryOptimizationDialog = false
                scope.startTrackingNow()
            },
        onDismissRequest = {
            start.showBatteryOptimizationDialog = false
            scope.state.isStartingSession = false
        },
    )
}

private class StartStepText(
    @param:StringRes val title: Int,
    @param:StringRes val message: Int,
)

private class StartStepAction(
    @param:StringRes val label: Int,
    val onClick: () -> Unit,
)

@Composable
private fun StartStepDialog(
    text: StartStepText,
    confirm: StartStepAction,
    dismiss: StartStepAction,
    onDismissRequest: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismissRequest,
        title = { Text(stringResource(text.title)) },
        text = { Text(stringResource(text.message)) },
        confirmButton = {
            Button(onClick = confirm.onClick) {
                Text(stringResource(confirm.label))
            }
        },
        dismissButton = {
            TextButton(onClick = dismiss.onClick) {
                Text(stringResource(dismiss.label))
            }
        },
    )
}

private fun LiveTrackingScreenScope.confirmLocationDisclosure(launchers: LiveTrackingStartLaunchers) {
    state.start.showLocationDisclosureDialog = false
    val missingPermissions = missingLiveTrackingRuntimePermissions(context)
    if (missingPermissions.isEmpty()) {
        continueStartWithBackgroundLocationProtection()
    } else {
        state.isStartingSession = true
        state.start.isWaitingForPermissionResult = true
        launchers.locationPermission.launch(missingPermissions)
    }
}

/** Android 10 asks for background location in a dialog; later versions only allow it in the app's settings. */
private fun LiveTrackingScreenScope.requestBackgroundLocation(launchers: LiveTrackingStartLaunchers) {
    if (Build.VERSION.SDK_INT == Build.VERSION_CODES.Q) {
        launchers.backgroundLocationPermission.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
    } else {
        runCatching {
            state.start.pendingExternalSettingsStep = ExternalSettingsStartStep.BACKGROUND_LOCATION
            launchers.externalSettings.launch(
                Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", context.packageName, null),
                ),
            )
        }
    }
}
