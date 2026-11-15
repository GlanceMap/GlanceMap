@file:Suppress("FunctionNaming")

package com.glancemap.glancemapcompanionapp.routes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R

/**
 * Ticks a day as done. The hiker can slide the arrival to where they really stopped; a linked next day then
 * starts there and absorbs the difference. [range] is null when only the tick can change.
 */
@Composable
internal fun MissionDayDoneDialog(
    day: MissionPlanDay,
    range: MissionArrivalRange?,
    onDismiss: () -> Unit,
    onConfirm: (arrivalMeters: Double?) -> Unit,
) {
    var arrival by remember(day.id) { mutableDoubleStateOf(range?.plannedMeters ?: 0.0) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.day_done_title, day.dayNumber)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (range == null) {
                    Text(stringResource(R.string.day_done_planned_only))
                } else {
                    Text(stringResource(R.string.day_done_message))
                    Slider(
                        value = arrival.toFloat(),
                        onValueChange = { arrival = range.snapped(it.toDouble()) },
                        valueRange = range.minMeters.toFloat()..range.maxMeters.toFloat(),
                        modifier = Modifier.testTag("day-done-arrival"),
                    )
                    MissionArrivalPreview(day, range, arrival)
                    if (arrival != range.plannedMeters) {
                        TextButton(onClick = { arrival = range.plannedMeters }) {
                            Text(stringResource(R.string.day_done_reset))
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(arrival.takeIf { range != null && it != range.plannedMeters }) },
                modifier = Modifier.testTag("day-done-confirm"),
            ) { Text(stringResource(R.string.day_done_confirm)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_action_cancel)) }
        },
    )
}

@Composable
private fun MissionArrivalPreview(
    day: MissionPlanDay,
    range: MissionArrivalRange,
    arrival: Double,
) {
    Text(
        stringResource(
            R.string.day_done_day_length,
            day.dayNumber,
            range.dayMeters(arrival).toMissionPlanDistance(),
        ),
        style = MaterialTheme.typography.titleSmall,
    )
    val nextMeters = range.nextDayMeters(arrival)
    val nextNumber = range.nextDayNumber
    Text(
        if (nextMeters != null && nextNumber != null) {
            stringResource(R.string.day_done_next_day, nextNumber, nextMeters.toMissionPlanDistance())
        } else {
            stringResource(R.string.day_done_own_gpx)
        },
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
