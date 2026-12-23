package com.glancemap.glancemapcompanionapp.livetracking

import android.content.Context
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.SensorsOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.recording.phoneRecordingActiveColor
import com.glancemap.glancemapcompanionapp.ui.theme.success
import com.glancemap.glancemapcompanionapp.ui.theme.successContainer

/** In the live tracking setup; the switch applies at once, apart from the form's Save. */
@Composable
internal fun LiveTrackingWithRecordingPanel() {
    val context = LocalContext.current
    val enabled by LiveTrackingWithRecording.enabled.collectAsStateWithLifecycle()
    TrackingPanel(title = stringResource(R.string.live_tracking_recording_title)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.live_tracking_start_with_rec), modifier = Modifier.weight(1f))
            Switch(
                checked = enabled,
                onCheckedChange = { LiveTrackingWithRecording.setEnabled(context, it) },
                modifier = Modifier.testTag("live-tracking-start-with-rec"),
            )
        }
        Text(
            stringResource(R.string.live_tracking_start_with_rec_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * Live tracking in the REC header: off, ready to start with the recording, or live. A tap before a recording
 * switches "Start with REC", a tap during one starts live tracking, and otherwise it opens the Live Tracking page.
 */
@Composable
internal fun LiveTrackingRecordingButton(
    recording: Boolean,
    onOpenLiveTracking: () -> Unit,
) {
    val context = LocalContext.current
    val enabled by LiveTrackingWithRecording.enabled.collectAsStateWithLifecycle()
    val live by LiveTrackingSessionStore.state.collectAsStateWithLifecycle()
    // Read again at each composition: the setup can change on the Live Tracking page.
    val setUp = LiveTrackingWithRecording.isSetUp(context)
    val state = liveTrackingRecordingState(live.isTracking, recording, enabled && setUp)
    LiveTrackingRecordingIcon(state) {
        when (liveTrackingRecordingTap(live.isTracking, recording, LiveTrackingWithRecording.isSetUp(context))) {
            LiveTrackingRecordingTap.OPEN -> onOpenLiveTracking()
            LiveTrackingRecordingTap.START_NOW -> LiveTrackingWithRecording.startNow(context)
            LiveTrackingRecordingTap.TOGGLE -> {
                LiveTrackingWithRecording.setEnabled(context, !enabled)
                showState(context, liveTrackingRecordingState(tracking = false, recording = false, enabled = !enabled))
            }
        }
    }
}

@Composable
internal fun LiveTrackingRecordingIcon(
    state: LiveTrackingRecordingState,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val (container, content) =
        when (state) {
            LiveTrackingRecordingState.OFF -> Color.Transparent to colors.onSurfaceVariant
            LiveTrackingRecordingState.READY -> colors.successContainer to colors.success
            LiveTrackingRecordingState.LIVE -> phoneRecordingActiveColor to Color.White
        }
    IconButton(
        onClick = onClick,
        colors = IconButtonDefaults.iconButtonColors(containerColor = container, contentColor = content),
        modifier = Modifier.size(40.dp).testTag("recording-live-tracking"),
    ) {
        Icon(
            if (state == LiveTrackingRecordingState.OFF) Icons.Filled.SensorsOff else Icons.Filled.Sensors,
            contentDescription = stringResource(state.label()),
            modifier = Modifier.size(22.dp),
        )
    }
}

@StringRes
private fun LiveTrackingRecordingState.label(): Int =
    when (this) {
        LiveTrackingRecordingState.OFF -> R.string.live_tracking_rec_off
        LiveTrackingRecordingState.READY -> R.string.live_tracking_rec_ready
        LiveTrackingRecordingState.LIVE -> R.string.live_tracking_rec_live
    }

private fun showState(
    context: Context,
    state: LiveTrackingRecordingState,
) {
    Toast.makeText(context, state.label(), Toast.LENGTH_SHORT).show()
}
