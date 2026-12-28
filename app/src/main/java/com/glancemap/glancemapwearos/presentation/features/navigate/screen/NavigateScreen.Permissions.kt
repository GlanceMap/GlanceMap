
package com.glancemap.glancemapwearos.presentation.features.navigate

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.glancemap.glancemapwearos.core.service.diagnostics.DebugTelemetry
import com.glancemap.glancemapwearos.core.service.location.config.CHANNEL_ID

/**
 * A composable that remembers the state of location permissions.
 * This exclusively handles foreground location permissions (fine or coarse).
 */
@Composable
fun rememberLocationPermissionState(
    context: Context,
    refreshKey: Any? = Unit,
    onPermissionsResult: (Boolean) -> Unit,
): LocationPermissionState {
    var hasLocationPermission by remember(context, refreshKey) {
        mutableStateOf(hasForegroundLocationPermission(context))
    }

    val permissionLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.RequestMultiplePermissions(),
            onResult = { permissions ->
                val fineGranted = permissions.getOrDefault(Manifest.permission.ACCESS_FINE_LOCATION, false)
                val coarseGranted = permissions.getOrDefault(Manifest.permission.ACCESS_COARSE_LOCATION, false)
                hasLocationPermission = fineGranted || coarseGranted
                onPermissionsResult(hasLocationPermission)
            },
        )

    return LocationPermissionState(
        hasLocationPermission = hasLocationPermission,
        launchPermissions = {
            permissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION,
                ),
            )
        },
    )
}

/**
 * State holder for foreground location permission.
 */
data class LocationPermissionState(
    val hasLocationPermission: Boolean,
    val launchPermissions: () -> Unit,
)

internal fun hasForegroundLocationPermission(context: Context): Boolean {
    val fineGranted =
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
    val coarseGranted =
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
    return fineGranted || coarseGranted
}

internal fun hasNotificationPermission(context: Context): Boolean =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
        PackageManager.PERMISSION_GRANTED

/** True when the Stay notification can be shown: permission given, app and channel not blocked. */
internal fun stayNotificationsAllowed(context: Context): Boolean =
    hasNotificationPermission(context) &&
        NotificationManagerCompat.from(context).areNotificationsEnabled() &&
        context
            .getSystemService(NotificationManager::class.java)
            .getNotificationChannel(CHANNEL_ID)
            ?.importance != NotificationManager.IMPORTANCE_NONE

/**
 * After repeated refusals Android answers a request with a refusal at once, without showing anything.
 * It then also stops saying that the app should explain itself, as it does after a first refusal.
 */
internal fun notificationRequestNoLongerShown(
    granted: Boolean,
    explanationWanted: Boolean,
): Boolean = !granted && !explanationWanted

/** Whether only the watch settings can allow the Stay notification, because a request would show nothing. */
internal fun notificationsNeedSettings(
    permissionGiven: Boolean,
    requestNoLongerShown: Boolean,
    explanationWanted: Boolean,
): Boolean = permissionGiven || (requestNoLongerShown && !explanationWanted)

/**
 * Remembers whether the Stay notification is allowed, checked again each time the app resumes
 * because it can be changed in the watch settings.
 */
@Composable
internal fun rememberNotificationPermissionState(
    context: Context,
    refreshKey: Any? = Unit,
    onPermissionResult: (Boolean) -> Unit = {},
): NotificationPermissionState {
    val activity = LocalActivity.current
    val requestPreferences =
        remember(context) { context.getSharedPreferences(STAY_PERMISSION_PREFS, Context.MODE_PRIVATE) }
    var notificationsAllowed by remember(context) { mutableStateOf(stayNotificationsAllowed(context)) }

    fun explanationWanted(): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            activity != null &&
            ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.POST_NOTIFICATIONS)

    LifecycleResumeEffect(context, refreshKey) {
        notificationsAllowed = stayNotificationsAllowed(context)
        onPauseOrDispose { }
    }

    fun onResult() {
        notificationsAllowed = stayNotificationsAllowed(context)
        onPermissionResult(notificationsAllowed)
    }

    val permissionLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            val noLongerShown = notificationRequestNoLongerShown(granted, explanationWanted())
            requestPreferences.edit().putBoolean(STAY_REQUEST_NO_LONGER_SHOWN, noLongerShown).apply()
            onResult()
        }
    val settingsLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { onResult() }

    return NotificationPermissionState(
        notificationsAllowed = notificationsAllowed,
        launchPermissionRequest = {
            val needsSettings =
                notificationsNeedSettings(
                    permissionGiven = hasNotificationPermission(context),
                    requestNoLongerShown = requestPreferences.getBoolean(STAY_REQUEST_NO_LONGER_SHOWN, false),
                    explanationWanted = explanationWanted(),
                )
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !needsSettings) {
                permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                settingsLauncher.launch(
                    Intent(
                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.fromParts("package", context.packageName, null),
                    ),
                )
            }
        },
    )
}

/**
 * State holder for the notifications Stay needs.
 */
internal data class NotificationPermissionState(
    val notificationsAllowed: Boolean,
    val launchPermissionRequest: () -> Unit,
)

@Composable
internal fun rememberRecordingStartWithActivityPermission(
    context: Context,
    onStartRecording: () -> Unit,
): () -> Unit {
    val currentOnStartRecording by rememberUpdatedState(onStartRecording)
    val permissionRequired = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
    val requestPreferences =
        remember(context) {
            context.getSharedPreferences(RECORDING_PERMISSION_PREFS, Context.MODE_PRIVATE)
        }
    var requestInProgress by remember { mutableStateOf(false) }
    val permissionLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.RequestPermission(),
            onResult = { granted ->
                requestInProgress = false
                DebugTelemetry.log(
                    "TraceRecordingSensors",
                    "event=activity_permission_result granted=$granted source=first_recording_start",
                )
                currentOnStartRecording()
            },
        )

    return {
        val permissionGranted =
            !permissionRequired ||
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.ACTIVITY_RECOGNITION,
                ) == PackageManager.PERMISSION_GRANTED
        val alreadyRequested = requestPreferences.getBoolean(RECORDING_ACTIVITY_PERMISSION_REQUESTED, false)
        if (permissionGranted || alreadyRequested) {
            currentOnStartRecording()
        } else if (!requestInProgress) {
            requestInProgress = true
            requestPreferences.edit().putBoolean(RECORDING_ACTIVITY_PERMISSION_REQUESTED, true).apply()
            DebugTelemetry.log(
                "TraceRecordingSensors",
                "event=activity_permission_request source=first_recording_start",
            )
            permissionLauncher.launch(Manifest.permission.ACTIVITY_RECOGNITION)
        }
    }
}

private const val STAY_PERMISSION_PREFS = "stay_permission_prefs"
private const val STAY_REQUEST_NO_LONGER_SHOWN = "notification_request_no_longer_shown"
private const val RECORDING_PERMISSION_PREFS = "recording_permission_prefs"
private const val RECORDING_ACTIVITY_PERMISSION_REQUESTED = "activity_recognition_requested"
