package com.glancemap.glancemapcompanionapp.map

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R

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
