package com.glancemap.glancemapcompanionapp.filepicker

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.compass.PhoneCompassTrace

/** Opt-in compass detail on top of a capture, matching the watch's separate Compass Deep Trace. */
@Composable
internal fun PhoneCompassTraceToggle(captureActive: Boolean) {
    val requested by PhoneCompassTrace.requested.collectAsStateWithLifecycle()
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .toggleable(
                    value = requested,
                    role = Role.Switch,
                    onValueChange = PhoneCompassTrace::setRequested,
                ),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(stringResource(R.string.home_debug_capture_compass_trace_label))
            Text(
                stringResource(
                    when {
                        requested && captureActive -> R.string.home_debug_capture_compass_trace_active
                        requested -> R.string.home_debug_capture_compass_trace_armed
                        else -> R.string.home_debug_capture_compass_trace_off
                    },
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = requested, onCheckedChange = null)
    }
}
