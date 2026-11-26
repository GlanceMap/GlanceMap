package com.glancemap.glancemapcompanionapp.map

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.trailcore.guidance.TrailGuidanceMode

/** Route name, distance left and time left on one compact line, plus the off-route warning. */
@Composable
@Suppress("FunctionNaming") // Compose UI functions use uppercase names.
internal fun PhoneGuidanceQuickDetails(
    ui: PhoneGuidanceUiState,
    metric: Boolean,
) {
    val context = LocalContext.current
    val state = ui.guidance ?: return
    val summary =
        listOfNotNull(
            (state.trackTitle ?: ui.session?.trackTitle)?.takeIf { it.isNotBlank() },
            stringResource(
                R.string.phone_guidance_distance_left,
                formatGuidanceDistance(context, state.distanceRemainingMeters, metric),
            ),
            state.estimatedRemainingSeconds?.let { formatGuidanceDuration(context, it) },
        ).joinToString(" · ")
    Text(summary, style = MaterialTheme.typography.labelSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
    if (state.offRoute) {
        Text(
            stringResource(R.string.phone_guidance_off_route),
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.labelSmall,
        )
    }
}

/** Pause/resume and end as icon buttons side by side, matching the recording control. */
@Composable
@Suppress("FunctionNaming") // Compose UI functions use uppercase names.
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

/** Remaining distance and time on the map while the guidance popup is hidden. */
@Composable
@Suppress("FunctionNaming") // Compose UI functions use uppercase names.
internal fun PhoneGuidanceMapProgress(
    ui: PhoneGuidanceUiState,
    metric: Boolean,
) {
    Surface(
        modifier = Modifier.testTag("phone-guidance-map-progress"),
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Column(Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) { PhoneGuidanceQuickDetails(ui, metric) }
    }
}

/** Climb and descent done so far, the phone's counterpart of the watch's elevation ring. */
@Composable
@Suppress("FunctionNaming") // Compose UI functions use uppercase names.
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
