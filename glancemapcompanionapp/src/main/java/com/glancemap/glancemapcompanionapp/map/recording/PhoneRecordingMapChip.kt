package com.glancemap.glancemapcompanionapp.map.recording

import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.camera.LocalPhoneMapVisibleArea
import com.glancemap.glancemapcompanionapp.map.gestures.PhoneMapGuardedControl
import com.glancemap.glancemapcompanionapp.map.gestures.phoneMapGuardedBounds
import com.glancemap.glancemapcompanionapp.ui.theme.TrailGreen80
import com.glancemap.glancemapcompanionapp.ui.theme.TrailGreenDark
import com.glancemap.trailcore.recording.RecordingSessionLifecycleState
import com.glancemap.trailcore.recording.RecordingSessionPhase
import java.util.Locale

/**
 * The map's recording chip at the trailing edge: a button that pauses or resumes at once, a stop button beside
 * it that opens the same save recap as the REC panel's stop, a dot (red while recording, yellow while paused) and
 * the active time. Only the buttons and the dot are coloured, so the chip stays quiet over the map. Tapping the time
 * opens the REC panel.
 */
@Composable
internal fun PhoneRecordingQuickControl(
    onOpenRecording: () -> Unit,
    modifier: Modifier = Modifier,
    onPauseOrResume: ((paused: Boolean) -> Unit)? = null,
    onStop: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val recording by PhoneRecordingSessionStore.state.collectAsStateWithLifecycle()
    // Called before the early return, so the recap dialog stays up when the stop prompt pauses the recording.
    val stop = phoneRecordingStopAction(recording)
    val session = recording.session
    if (session.phase != RecordingSessionPhase.RECORDING && session.phase != RecordingSessionPhase.PAUSED) return
    val paused = session.phase == RecordingSessionPhase.PAUSED
    val nowMillis = rememberPhoneRecordingNow(session)
    val status = stringResource(phoneRecordingChipStatus(session))
    val elapsed = formatCompactRecordingDuration(session.elapsedMillis(nowMillis))
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onOpenRecording,
        modifier =
            modifier
                .then(phoneMapGuardedBounds(PhoneMapGuardedControl.RECORDING))
                .testTag("phone-recording-quick-control")
                .semantics { contentDescription = "$status, $elapsed" },
        shape = CircleShape,
        color = colors.surface.copy(alpha = CHIP_ALPHA),
        contentColor = if (paused) colors.onSurfaceVariant else colors.onSurface,
        border = BorderStroke(1.dp, colors.onSurface.copy(alpha = CHIP_BORDER_ALPHA)),
    ) {
        Row(
            modifier = Modifier.heightIn(min = 48.dp).padding(end = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PhoneRecordingPauseButton(paused) {
                if (onPauseOrResume != null) {
                    onPauseOrResume(paused)
                } else {
                    requestPhoneRecordingPauseOrResume(context, paused, PhoneRecordingPauseSource.BUTTON)
                }
            }
            PhoneRecordingStopButton(onStop ?: stop)
            Box(
                Modifier
                    .padding(start = 2.dp, end = 5.dp)
                    .size(8.dp)
                    .background(if (paused) PausedDotColor else phoneRecordingActiveColor, CircleShape),
            )
            Text(
                elapsed,
                // Equal-width digits, so the chip does not change size every second.
                style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.testTag("phone-recording-time"),
            )
        }
    }
}

/** Red like the recording dot, so stop reads apart from the green pause beside the time. */
@Composable
private fun PhoneRecordingStopButton(onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.testTag("phone-recording-stop")) {
        Box(
            Modifier.size(40.dp).background(phoneRecordingActiveColor, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Filled.Stop,
                contentDescription = stringResource(R.string.phone_rec_stop),
                tint = Color.White,
            )
        }
    }
}

/** The same green in both themes: a white or plain button would not stand out from the chip. */
@Composable
private fun PhoneRecordingPauseButton(
    paused: Boolean,
    onClick: () -> Unit,
) {
    val label = if (paused) R.string.phone_rec_resume else R.string.phone_rec_pause
    IconButton(onClick = onClick, modifier = Modifier.testTag("phone-recording-pause-resume")) {
        Box(Modifier.size(40.dp).background(TrailGreen80, CircleShape), contentAlignment = Alignment.Center) {
            Icon(
                imageVector = if (paused) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                contentDescription = stringResource(label),
                tint = TrailGreenDark,
            )
        }
    }
}

/**
 * Keeps the chip beside the centre button where it fits; otherwise it moves above that row, and above the map
 * comparison slider when that is shown too.
 */
@Composable
internal fun Modifier.phoneRecordingChipPlace(): Modifier {
    val visibleArea = LocalPhoneMapVisibleArea.current
    return layout { measurable, constraints ->
        val chip = measurable.measure(Constraints(maxHeight = constraints.maxHeight))
        val lift =
            phoneRecordingChipLift(
                chipWidth = chip.width,
                room = constraints.maxWidth,
                buttonRowHeight = 48.dp.roundToPx(),
                blendBarHeight = visibleArea.blendBarHeightPx,
                gap = 8.dp.roundToPx(),
            )
        val width = chip.width.coerceAtMost(constraints.maxWidth)
        layout(width, chip.height) { chip.place(width - chip.width, -lift) }
    }
}

/** How far the chip rises above the centre button's row; 0 while it fits in the [room] beside the buttons. */
internal fun phoneRecordingChipLift(
    chipWidth: Int,
    room: Int,
    buttonRowHeight: Int,
    blendBarHeight: Int,
    gap: Int,
): Int =
    when {
        chipWidth <= room -> 0
        blendBarHeight > 0 -> buttonRowHeight + gap + blendBarHeight + gap
        else -> buttonRowHeight + gap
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

private const val CHIP_ALPHA = 0.86f
private const val CHIP_BORDER_ALPHA = 0.12f

/** Darker than the paused chips' yellow, which is too pale for a small dot. */
private val PausedDotColor = Color(0xFFE0A100)
