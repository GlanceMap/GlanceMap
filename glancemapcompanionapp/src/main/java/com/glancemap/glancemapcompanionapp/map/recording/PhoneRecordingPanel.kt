package com.glancemap.glancemapcompanionapp.map.recording

import android.Manifest
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.tools.MapToolsGeneralState
import com.glancemap.trailcore.recording.RecordingSessionLifecycleState
import com.glancemap.trailcore.recording.RecordingSessionPhase
import kotlinx.coroutines.delay
import java.util.Locale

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

/**
 * The map's recording chip at the trailing edge, beside the centre button's other neighbours: a dot and the
 * active time, yellow with a pause sign while paused. Short enough to stay clear of the full-screen exit
 * button; tapping it opens the REC panel, whose header has pause and stop.
 */
@Composable
internal fun PhoneRecordingQuickControl(
    onOpenRecording: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val recording by PhoneRecordingSessionStore.state.collectAsStateWithLifecycle()
    val session = recording.session
    if (session.phase != RecordingSessionPhase.RECORDING && session.phase != RecordingSessionPhase.PAUSED) return
    val paused = session.phase == RecordingSessionPhase.PAUSED
    val nowMillis = rememberPhoneRecordingNow(session)
    val status = stringResource(phoneRecordingChipStatus(session))
    val elapsed = formatCompactRecordingDuration(session.elapsedMillis(nowMillis))
    Surface(
        onClick = onOpenRecording,
        modifier =
            modifier
                .testTag("phone-recording-quick-control")
                .semantics(mergeDescendants = true) { contentDescription = "$status, $elapsed" },
        shape = RoundedCornerShape(16.dp),
        color = if (paused) phoneRecordingPausedColor else phoneRecordingActiveColor,
        contentColor = if (paused) phoneRecordingPausedContentColor else Color.White,
        shadowElevation = 4.dp,
    ) {
        Row(
            modifier = Modifier.heightIn(min = 32.dp).padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = if (paused) Icons.Filled.Pause else Icons.Filled.FiberManualRecord,
                contentDescription = null,
                modifier = Modifier.size(if (paused) 14.dp else 10.dp),
            )
            Text(elapsed, style = MaterialTheme.typography.labelLarge, maxLines = 1)
        }
    }
}

@StringRes
internal fun phoneRecordingChipStatus(session: RecordingSessionLifecycleState): Int =
    when {
        session.phase != RecordingSessionPhase.PAUSED -> R.string.phone_rec_status_recording
        session.autoPaused -> R.string.phone_rec_status_auto_paused
        else -> R.string.phone_rec_status_paused
    }

/** Active time for the map chip: 0:48, 12:05 or 1:23:45, never padded to hours it has not reached. */
internal fun formatCompactRecordingDuration(durationMillis: Long): String {
    val totalSeconds = durationMillis.coerceAtLeast(0L) / 1_000L
    val hours = totalSeconds / 3_600
    val minutes = (totalSeconds / 60) % 60
    val seconds = totalSeconds % 60
    return if (hours > 0) {
        String.format(Locale.getDefault(), "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.getDefault(), "%d:%02d", minutes, seconds)
    }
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
