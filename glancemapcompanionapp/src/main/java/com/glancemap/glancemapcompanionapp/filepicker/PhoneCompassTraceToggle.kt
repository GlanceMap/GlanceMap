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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.diagnostics.PhoneBatteryTelemetry
import com.glancemap.glancemapcompanionapp.map.compass.PhoneCompassTrace

/**
 * Battery-only capture, like the watch's battery benchmark: battery samples with the costly detail off.
 * It is chosen before a capture starts, so a running capture keeps one mode from start to end.
 */
@Composable
internal fun PhoneBatteryOnlyToggle(captureActive: Boolean) {
    val batteryOnly by PhoneBatteryTelemetry.batteryOnly.collectAsStateWithLifecycle()
    DebugCaptureSwitchRow(
        label = stringResource(R.string.home_debug_capture_battery_only_label),
        description =
            stringResource(
                when {
                    batteryOnly && captureActive -> R.string.home_debug_capture_battery_only_active
                    batteryOnly -> R.string.home_debug_capture_battery_only_armed
                    else -> R.string.home_debug_capture_battery_only_off
                },
            ),
        checked = batteryOnly,
        enabled = !captureActive,
        onCheckedChange = PhoneBatteryTelemetry::setBatteryOnly,
    )
}

/** Opt-in compass detail on top of a capture, matching the watch's separate Compass Deep Trace. */
@Composable
internal fun PhoneCompassTraceToggle(captureActive: Boolean) {
    val requested by PhoneCompassTrace.requested.collectAsStateWithLifecycle()
    val batteryOnly by PhoneBatteryTelemetry.batteryOnly.collectAsStateWithLifecycle()
    DebugCaptureSwitchRow(
        label = stringResource(R.string.home_debug_capture_compass_trace_label),
        description =
            stringResource(
                when {
                    batteryOnly -> R.string.home_debug_capture_compass_trace_battery_only
                    requested && captureActive -> R.string.home_debug_capture_compass_trace_active
                    requested -> R.string.home_debug_capture_compass_trace_armed
                    else -> R.string.home_debug_capture_compass_trace_off
                },
            ),
        checked = requested && !batteryOnly,
        enabled = !batteryOnly,
        onCheckedChange = PhoneCompassTrace::setRequested,
    )
}

@Composable
private fun DebugCaptureSwitchRow(
    label: String,
    description: String,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .toggleable(
                    value = checked,
                    enabled = enabled,
                    role = Role.Switch,
                    onValueChange = onCheckedChange,
                ),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(label)
            Text(
                description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = checked, onCheckedChange = null, enabled = enabled)
    }
}
