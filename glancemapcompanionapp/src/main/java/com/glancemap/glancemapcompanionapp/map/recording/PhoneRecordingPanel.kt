package com.glancemap.glancemapcompanionapp.map.recording

import android.Manifest
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.tools.MapToolsGeneralState
import com.glancemap.trailcore.recording.RecordingSessionLifecycleState
import com.glancemap.trailcore.recording.RecordingSessionPhase
import kotlinx.coroutines.delay

internal val phoneRecordingActiveColor = Color(0xFFD32F2F)
internal val phoneRecordingPausedColor = Color(0xFFFFD54F)
internal val phoneRecordingPausedContentColor = Color(0xFF202020)

@Composable
internal fun rememberPhoneRecordingStartAction(
    onLocationPermissionResult: (Boolean) -> Unit = {},
): () -> Unit {
    val context = LocalContext.current
    val permissionLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            val hasLocation = PhoneMapLocationContext.hasPermission(context)
            onLocationPermissionResult(hasLocation)
            if (hasLocation) PhoneRecordingService.request(context, PhoneRecordingService.ACTION_START)
        }
    return {
        if (PhoneMapLocationContext.hasPermission(context) &&
            !needsNotificationPermission(context) &&
            !needsActivityPermission(context)
        ) {
            PhoneRecordingService.request(context, PhoneRecordingService.ACTION_START)
        } else {
            permissionLauncher.launch(recordingPermissions())
        }
    }
}

/**
 * The REC panel: a status line when there is something to say beyond the header's chip, then the live
 * dashboard. Recording settings live under General settings > REC settings, opened from the header's gear.
 */
@Composable
internal fun PhoneRecordingPanel(general: MapToolsGeneralState) {
    val recording by PhoneRecordingSessionStore.state.collectAsStateWithLifecycle()
    val nowMillis = rememberPhoneRecordingNow(recording.session)
    Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        phoneRecordingPanelStatus(recording)?.let { status ->
            Text(stringResource(status), modifier = Modifier.testTag("recording-status"))
        }
        PhoneRecordingLiveStatisticsGrid(recording, general.settings, nowMillis)
    }
}

/**
 * The panel's status line. Recording and a paused recording already show in the header's chip; auto-pause,
 * saving, errors and the idle hint still need words.
 */
@StringRes
internal fun phoneRecordingPanelStatus(recording: PhoneRecordingUiState): Int? {
    val session = recording.session
    return when {
        session.phase == RecordingSessionPhase.PAUSED && session.autoPaused -> R.string.phone_rec_status_auto_paused
        else ->
            when (recording.message) {
                PhoneRecordingMessage.IDLE -> R.string.phone_rec_status_idle
                PhoneRecordingMessage.RECORDING, PhoneRecordingMessage.PAUSED -> null
                PhoneRecordingMessage.SAVING -> R.string.phone_rec_status_saving
                PhoneRecordingMessage.SAVE_FAILED -> R.string.phone_rec_status_save_failed
                PhoneRecordingMessage.DRAFT_UNREADABLE -> R.string.phone_rec_status_draft_unreadable
                PhoneRecordingMessage.SAVED -> R.string.phone_rec_status_saved
                PhoneRecordingMessage.PERMISSION_REQUIRED -> R.string.phone_rec_status_permission
                PhoneRecordingMessage.LOCATION_UNAVAILABLE -> R.string.phone_rec_status_location_unavailable
            }
    }
}

/** Wall-clock time that ticks every second while a recording session is active. */
@Composable
internal fun rememberPhoneRecordingNow(session: RecordingSessionLifecycleState): Long {
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(session) {
        while (session.isActive) {
            nowMillis = System.currentTimeMillis()
            delay(1_000L)
        }
    }
    return nowMillis
}

private fun recordingPermissions(): Array<String> =
    buildList {
        add(Manifest.permission.ACCESS_FINE_LOCATION)
        add(Manifest.permission.ACCESS_COARSE_LOCATION)
        if (android.os.Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
        if (android.os.Build.VERSION.SDK_INT >= 29) add(Manifest.permission.ACTIVITY_RECOGNITION)
    }.toTypedArray()

private fun needsNotificationPermission(context: Context): Boolean =
    android.os.Build.VERSION.SDK_INT >= 33 &&
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
        android.content.pm.PackageManager.PERMISSION_GRANTED

private fun needsActivityPermission(context: Context): Boolean =
    android.os.Build.VERSION.SDK_INT >= 29 &&
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACTIVITY_RECOGNITION) !=
        android.content.pm.PackageManager.PERMISSION_GRANTED
