package com.glancemap.glancemapcompanionapp.livetracking

import android.Manifest
import android.content.Context
import android.content.Intent
import androidx.activity.compose.ManagedActivityResultLauncher
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.ActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.glancemap.glancemapcompanionapp.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val START_AFTER_UPLOAD_DELAY_MS = 1500L

/**
 * The steps of starting a session: permissions, background location, battery optimization and the dialogs
 * that explain them. A `continue…` flag is set by a permission or settings result and handled by
 * [LiveTrackingStartEffects].
 */
@Stable
internal class LiveTrackingStartState(
    context: Context,
) {
    var hasLocationPermission by mutableStateOf(hasLocationPermission(context))
    var hasBackgroundLocationPermission by mutableStateOf(hasBackgroundLocationPermission(context))
    var hasNotificationPermission by mutableStateOf(hasLiveTrackingNotificationPermission(context))
    var isWaitingForPermissionResult by mutableStateOf(false)
    var continueAfterPermissionResult by mutableStateOf(false)
    var continueAfterBackgroundLocationResult by mutableStateOf(false)
    var pendingExternalSettingsStep by mutableStateOf<ExternalSettingsStartStep?>(null)
    var continueAfterExternalSettingsResult by mutableStateOf<ExternalSettingsStartStep?>(null)
    var showLocationDisclosureDialog by mutableStateOf(false)
    var showNotificationPermissionWarningDialog by mutableStateOf(false)
    var showBackgroundLocationDialog by mutableStateOf(false)
    var showBatteryOptimizationDialog by mutableStateOf(false)
}

internal class LiveTrackingStartLaunchers(
    val locationPermission: ManagedActivityResultLauncher<Array<String>, Map<String, Boolean>>,
    val backgroundLocationPermission: ManagedActivityResultLauncher<String, Boolean>,
    val externalSettings: ManagedActivityResultLauncher<Intent, ActivityResult>,
)

@Composable
internal fun rememberLiveTrackingStartLaunchers(scope: LiveTrackingScreenScope): LiveTrackingStartLaunchers {
    val start = scope.state.start
    val locationPermission =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.RequestMultiplePermissions(),
        ) { result -> scope.onLocationPermissionResult(result) }
    val backgroundLocationPermission =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.RequestPermission(),
        ) { granted ->
            start.hasBackgroundLocationPermission = granted || hasBackgroundLocationPermission(scope.context)
            start.continueAfterBackgroundLocationResult = true
        }
    val externalSettings =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.StartActivityForResult(),
        ) {
            val step =
                start.pendingExternalSettingsStep
                    ?: return@rememberLauncherForActivityResult
            start.pendingExternalSettingsStep = null
            start.continueAfterExternalSettingsResult = step
        }
    return LiveTrackingStartLaunchers(locationPermission, backgroundLocationPermission, externalSettings)
}

private fun LiveTrackingScreenScope.onLocationPermissionResult(result: Map<String, Boolean>) {
    val start = state.start
    val locationGranted =
        result[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            result[Manifest.permission.ACCESS_COARSE_LOCATION] == true ||
            hasLocationPermission(context)
    val notificationGranted =
        result[Manifest.permission.POST_NOTIFICATIONS] == true ||
            hasLiveTrackingNotificationPermission(context)
    start.hasLocationPermission = locationGranted
    start.hasNotificationPermission = notificationGranted
    if (!start.isWaitingForPermissionResult) return
    start.isWaitingForPermissionResult = false
    when (liveTrackingPermissionOutcome(locationGranted, notificationGranted)) {
        LiveTrackingPermissionOutcome.LOCATION_REQUIRED -> {
            state.isStartingSession = false
            state.validationMessage =
                textResources.getString(R.string.live_tracking_location_permission_is_required_to_start_live)
        }

        LiveTrackingPermissionOutcome.NOTIFICATION_WARNING -> {
            state.isStartingSession = false
            start.showNotificationPermissionWarningDialog = true
        }

        LiveTrackingPermissionOutcome.CONTINUE -> start.continueAfterPermissionResult = true
    }
}

/** Runs the next start step once a permission or settings screen has returned. */
@Composable
internal fun LiveTrackingStartEffects(scope: LiveTrackingScreenScope) {
    val start = scope.state.start
    LaunchedEffect(start.continueAfterPermissionResult) {
        if (start.continueAfterPermissionResult) {
            start.continueAfterPermissionResult = false
            scope.continueStartWithBackgroundLocationProtection()
        }
    }

    LaunchedEffect(start.continueAfterBackgroundLocationResult) {
        if (start.continueAfterBackgroundLocationResult) {
            start.continueAfterBackgroundLocationResult = false
            scope.continueStartWithBatteryProtection()
        }
    }

    LaunchedEffect(start.continueAfterExternalSettingsResult) {
        when (start.continueAfterExternalSettingsResult) {
            ExternalSettingsStartStep.BACKGROUND_LOCATION -> {
                start.continueAfterExternalSettingsResult = null
                scope.continueStartWithBackgroundLocationProtection()
            }

            ExternalSettingsStartStep.BATTERY_OPTIMIZATION -> {
                start.continueAfterExternalSettingsResult = null
                scope.continueStartWithBatteryProtection()
            }

            null -> Unit
        }
    }
}

private fun LiveTrackingScreenScope.uploadPlanThenStart(settings: LiveTrackingSettings) {
    state.isStartingSession = true
    state.isSendingPlan = true
    state.sendStatusMessage = textResources.getString(R.string.live_tracking_sending_planned_route)
    coroutineScope.launch {
        runCatching {
            val client = ArkluzLiveTrackingClient(context)
            client.uploadPlannedRoute(settings)
        }.onSuccess {
            state.planSent = true
            state.sendStatusMessage = null
            delay(START_AFTER_UPLOAD_DELAY_MS)
            // Android refuses the start if the app left the screen during a slow upload.
            runCatching { LiveTrackingService.start(context = context, settings = settings) }.onFailure {
                state.sendStatusMessage = textResources.getString(R.string.live_tracking_rec_start_failed)
            }
        }.onFailure { error ->
            state.sendStatusMessage =
                textResources.getString(R.string.live_tracking_send_failed_value, failureMessage(error))
        }
        state.isSendingPlan = false
        state.isStartingSession = false
    }
}

internal fun LiveTrackingScreenScope.startTrackingNow() {
    val start = state.start
    start.isWaitingForPermissionResult = false
    start.continueAfterPermissionResult = false
    start.continueAfterBackgroundLocationResult = false
    start.pendingExternalSettingsStep = null
    start.continueAfterExternalSettingsResult = null
    start.showNotificationPermissionWarningDialog = false
    start.showBackgroundLocationDialog = false
    start.showBatteryOptimizationDialog = false
    state.isStartingSession = true
    state.validationMessage = null
    state.sendStatusMessage = null
    if (state.hasPlanContent && !state.planSent) {
        uploadPlanThenStart(settings)
    } else {
        LiveTrackingService.start(context = context, settings = settings)
        state.isStartingSession = false
    }
}

internal fun LiveTrackingScreenScope.continueStartWithBatteryProtection() {
    if (!isIgnoringBatteryOptimizations(context)) {
        state.isStartingSession = false
        state.start.showBatteryOptimizationDialog = true
        return
    }
    startTrackingNow()
}

internal fun LiveTrackingScreenScope.continueStartWithBackgroundLocationProtection() {
    state.start.hasBackgroundLocationPermission = hasBackgroundLocationPermission(context)
    if (needsBackgroundLocationPermission(context)) {
        state.isStartingSession = false
        state.start.showBackgroundLocationDialog = true
        return
    }
    continueStartWithBatteryProtection()
}

private fun LiveTrackingScreenScope.continueStartAfterSmsValidation(launchers: LiveTrackingStartLaunchers) {
    val start = state.start
    val locationGranted = hasLocationPermission(context)
    val notificationGranted = hasLiveTrackingNotificationPermission(context)
    start.hasLocationPermission = locationGranted
    start.hasNotificationPermission = notificationGranted
    val missingPermissions = missingLiveTrackingRuntimePermissions(context)
    if (missingPermissions.isNotEmpty()) {
        if (needsLiveTrackingLocationDisclosure(missingPermissions)) {
            state.isStartingSession = false
            start.showLocationDisclosureDialog = true
        } else {
            start.isWaitingForPermissionResult = true
            launchers.locationPermission.launch(missingPermissions)
        }
    } else {
        continueStartWithBackgroundLocationProtection()
    }
}

/** Start on the main page: checks the settings and SMS alerts, then asks for what the session needs. */
internal fun LiveTrackingScreenScope.startLiveTracking(launchers: LiveTrackingStartLaunchers) {
    if (state.group.isBlank()) {
        state.validationMessage = null
        state.page = LiveTrackingPage.SETUP
        return
    }
    state.validationMessage = startSettingsProblem()
    val blockedMessage =
        when {
            state.validationMessage != null || !state.canStart -> ""
            state.isSendingPlan -> textResources.getString(R.string.live_tracking_please_wait_for_the_current_send_to)
            else -> null
        }
    if (blockedMessage != null) {
        state.start.isWaitingForPermissionResult = false
        state.isStartingSession = false
        if (blockedMessage.isNotEmpty()) state.sendStatusMessage = blockedMessage
        return
    }
    state.isStartingSession = true
    val recipientsForStart = resolvedAlertRecipients(state.alertRecipients, state.alertRecipientInput)
    coroutineScope.launch {
        runCatching { unsupportedSmsRecipients(recipientsForStart) }
            .onFailure { error ->
                // Leaving the screen cancels the check; the start must not go on without it.
                if (error is CancellationException) {
                    state.isStartingSession = false
                    throw error
                }
            }.onSuccess { unsupportedRecipients ->
                if (unsupportedRecipients.isNotEmpty()) {
                    state.unsupportedSmsRecipientsOnStart = unsupportedRecipients
                    val message = unsupportedSmsRecipientMessage(unsupportedRecipients)
                    state.alertRecipientStatusMessage = message
                    state.alertRecipientWarning = message
                    state.isStartingSession = false
                } else {
                    continueStartAfterSmsValidation(launchers)
                }
            }.onFailure { continueStartAfterSmsValidation(launchers) }
    }
}

/** The first problem that stops saving or starting with the current settings, or null. */
internal fun LiveTrackingScreenScope.startSettingsProblem(): String? =
    validateStartSettings(
        context::getString,
        group = state.group,
        participantPassword = state.participantPassword,
        followerPassword = state.followerPassword,
        userName = state.userName,
    ) ?: validateNoMovementAlertMinutes(context::getString, state.stuckAlarmMinutes)
        ?: validatePendingRecipientInputs(
            context::getString,
            notificationEmailInput = state.notificationEmailInput,
            alertRecipientInput = state.alertRecipientInput,
        )
