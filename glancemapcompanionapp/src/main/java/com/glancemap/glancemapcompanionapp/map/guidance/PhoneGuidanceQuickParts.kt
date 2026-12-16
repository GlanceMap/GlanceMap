package com.glancemap.glancemapcompanionapp.map.guidance

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Straight
import androidx.compose.material.icons.filled.TurnLeft
import androidx.compose.material.icons.filled.TurnRight
import androidx.compose.material.icons.filled.TurnSharpLeft
import androidx.compose.material.icons.filled.TurnSharpRight
import androidx.compose.material.icons.filled.TurnSlightLeft
import androidx.compose.material.icons.filled.TurnSlightRight
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.offline.bundle.fraction
import com.glancemap.glancemapcompanionapp.map.recording.PhoneRecordingService
import com.glancemap.trailcore.guidance.TrailGuidanceCommand
import com.glancemap.trailcore.guidance.TrailGuidanceMode
import com.glancemap.trailcore.guidance.TrailGuidanceState

/** The turn after the next one when it follows closely, then the first guidance dashboard page. */
@Composable
internal fun PhoneGuidanceQuickDetails(
    ui: PhoneGuidanceUiState,
    metric: Boolean,
) {
    val context = LocalContext.current
    val state = ui.guidance ?: return
    phoneGuidanceFollowingTurn(state)?.let { (command, gapMeters) ->
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(R.string.phone_guidance_then), style = MaterialTheme.typography.labelSmall)
            Icon(
                guidanceCommandIcon(command),
                contentDescription = stringResource(command.resource()),
                modifier = Modifier.size(16.dp),
            )
            Text(formatGuidanceDistance(context, gapMeters, metric), style = MaterialTheme.typography.labelSmall)
        }
    }
    val preferences = remember(context) { PhoneGuidanceDashboardPreferences(context) }
    val revision by PhoneGuidanceDashboardChanges.revision.collectAsStateWithLifecycle()
    val page = remember(ui.activityProfile, revision) { preferences.load(ui.activityProfile).first() }
    page.forEach { name ->
        guidanceMetricText(context, name, state, metric)?.let {
            Text(it, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Shows the turn after the next one only when it comes within [FOLLOWING_TURN_MAX_GAP_METERS] of it. */
internal fun phoneGuidanceFollowingTurn(state: TrailGuidanceState): Pair<TrailGuidanceCommand, Double>? {
    val command =
        state.followingInstruction?.command?.takeIf {
            it != TrailGuidanceCommand.CONTINUE && state.mode == TrailGuidanceMode.FOLLOW_ROUTE
        }
    val next = state.distanceToInstructionMeters
    val following = state.distanceToFollowingInstructionMeters
    val gap = if (next != null && following != null) following - next else null
    return if (command != null && gap != null && gap in 0.0..FOLLOWING_TURN_MAX_GAP_METERS) command to gap else null
}

private const val FOLLOWING_TURN_MAX_GAP_METERS = 150.0

@Composable
internal fun phoneGuidanceDetailColor(offRoute: Boolean): Color {
    val colors = MaterialTheme.colorScheme
    return if (offRoute) colors.error else Color.Unspecified
}

internal fun guidanceTurnIcon(guidance: TrailGuidanceState?): ImageVector =
    when (guidance?.mode) {
        null,
        TrailGuidanceMode.TO_START,
        TrailGuidanceMode.WAITING_FOR_LOCATION,
        -> Icons.Filled.Straight
        TrailGuidanceMode.FINISHED -> Icons.Filled.Flag
        else -> guidanceCommandIcon(guidance.nextInstruction?.command)
    }

internal fun guidanceCommandIcon(command: TrailGuidanceCommand?): ImageVector =
    when (command) {
        TrailGuidanceCommand.SLIGHT_LEFT -> Icons.Filled.TurnSlightLeft
        TrailGuidanceCommand.LEFT -> Icons.Filled.TurnLeft
        TrailGuidanceCommand.SHARP_LEFT -> Icons.Filled.TurnSharpLeft
        TrailGuidanceCommand.SLIGHT_RIGHT -> Icons.Filled.TurnSlightRight
        TrailGuidanceCommand.RIGHT -> Icons.Filled.TurnRight
        TrailGuidanceCommand.SHARP_RIGHT -> Icons.Filled.TurnSharpRight
        TrailGuidanceCommand.FINISH -> Icons.Filled.Flag
        TrailGuidanceCommand.CONTINUE,
        null,
        -> Icons.Filled.Straight
    }

/** Pause/resume and end as icon buttons side by side, matching the recording control. */
@Composable
internal fun PhoneGuidanceQuickActions(
    paused: Boolean,
    onDone: () -> Unit,
) {
    val context = LocalContext.current
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilledTonalIconButton(
            onClick = {
                val action =
                    if (paused) {
                        PhoneRecordingService.ACTION_GUIDANCE_RESUME
                    } else {
                        PhoneRecordingService.ACTION_GUIDANCE_PAUSE
                    }
                PhoneRecordingService.request(context, action)
                onDone()
            },
            modifier = Modifier.weight(1f),
        ) {
            Icon(
                imageVector = if (paused) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                contentDescription =
                    stringResource(if (paused) R.string.common_action_resume else R.string.common_action_pause),
            )
        }
        FilledTonalIconButton(
            onClick = {
                PhoneRecordingService.request(context, PhoneRecordingService.ACTION_GUIDANCE_STOP)
                onDone()
            },
            modifier = Modifier.weight(1f),
        ) {
            Icon(Icons.Filled.Stop, contentDescription = stringResource(R.string.phone_guidance_end))
        }
    }
}

/** The popup stays for states that need attention, even when the user hides it while following the route. */
internal fun phoneGuidancePopupVisible(
    settings: PhoneGuidanceFeedbackSettings,
    ui: PhoneGuidanceUiState,
): Boolean =
    settings.compactPopupEnabled ||
        ui.paused ||
        ui.pendingDecision != null ||
        ui.guidance?.mode != TrailGuidanceMode.FOLLOW_ROUTE ||
        ui.guidance.offRoute ||
        ui.message == PhoneGuidanceMessage.GPS_UNAVAILABLE ||
        ui.message == PhoneGuidanceMessage.PERMISSION_REQUIRED

/** Climb and descent done so far, the phone's counterpart of the watch's elevation ring. */
@Composable
internal fun PhoneGuidanceElevationProgress(
    ui: PhoneGuidanceUiState,
    metric: Boolean,
) {
    val context = LocalContext.current
    val guidance = ui.guidance ?: return
    val session = ui.session ?: return
    listOf(
        Triple("▲", guidance.remainingAscentMeters, session.cumulativeAscentMeters.lastOrNull()),
        Triple("▼", guidance.remainingDescentMeters, session.cumulativeDescentMeters.lastOrNull()),
    ).forEach { (symbol, remaining, total) ->
        val fraction = phoneGuidanceElevationFraction(remaining, total) ?: return@forEach
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                "$symbol ${formatGuidanceDistance(context, remaining, metric)}",
                style = MaterialTheme.typography.labelSmall,
            )
            LinearProgressIndicator(progress = { fraction }, modifier = Modifier.weight(1f))
        }
    }
}

internal fun phoneGuidanceElevationFraction(
    remainingMeters: Double?,
    totalMeters: Double?,
): Float? {
    val remaining = remainingMeters?.takeIf(Double::isFinite)
    val total = totalMeters?.takeIf { it.isFinite() && it > 0.0 }
    return if (remaining == null || total == null) null else (1.0 - remaining / total).coerceIn(0.0, 1.0).toFloat()
}
