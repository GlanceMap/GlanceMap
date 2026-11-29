@file:Suppress("FunctionNaming")

package com.glancemap.glancemapcompanionapp.routes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R

/** Where the hiker says they stopped, while a day is being ticked as done. */
internal data class MissionDayDoneArrival(
    /** The place on the day's GPX picked on the map or from the hiker's position; null keeps the planned finish. */
    val fix: MissionArrivalFix? = null,
    val locating: Boolean = false,
    val message: String? = null,
)

/** The ways to say where the day really ended; null where the screen has no map or position to offer. */
internal data class MissionDayDoneActions(
    val onPickOnMap: (() -> Unit)? = null,
    val onUseMyLocation: (() -> Unit)? = null,
    val onUsePlanned: () -> Unit = {},
)

/**
 * Ticks a day as done. The hiker can point at where they really stopped, on the map or with their position; a
 * linked next day then starts there and absorbs the difference. [range] is null when only the tick can change.
 */
@Suppress("LongParameterList") // The dialog is stateless: its host owns the picked stop.
@Composable
internal fun MissionDayDoneDialog(
    day: MissionPlanDay,
    range: MissionArrivalRange?,
    arrival: MissionDayDoneArrival,
    actions: MissionDayDoneActions,
    onDismiss: () -> Unit,
    onConfirm: (arrivalMeters: Double?) -> Unit,
) {
    val picked = arrival.fix?.arrivalMeters?.takeIf { range != null && it != range.plannedMeters }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.day_done_title, day.dayNumber)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (range == null) {
                    Text(stringResource(R.string.day_done_planned_only))
                } else {
                    Text(stringResource(R.string.day_done_message))
                    MissionDayDoneChoices(arrival, actions)
                    MissionArrivalPreview(day, range, arrival.fix)
                }
                arrival.message?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(picked) },
                enabled = !arrival.locating,
                modifier = Modifier.testTag("day-done-confirm"),
            ) { Text(stringResource(R.string.day_done_confirm)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_action_cancel)) }
        },
    )
}

@Composable
private fun MissionDayDoneChoices(
    arrival: MissionDayDoneArrival,
    actions: MissionDayDoneActions,
) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        actions.onPickOnMap?.let { pick ->
            OutlinedButton(onClick = pick, enabled = !arrival.locating, modifier = Modifier.testTag("day-done-map")) {
                Icon(Icons.Default.Map, contentDescription = null, Modifier.size(18.dp))
                Text(stringResource(R.string.day_done_pick_on_map), Modifier.padding(start = 6.dp))
            }
        }
        actions.onUseMyLocation?.let { locate ->
            OutlinedButton(
                onClick = locate,
                enabled = !arrival.locating,
                modifier = Modifier.testTag("day-done-location"),
            ) {
                if (arrival.locating) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Default.MyLocation, contentDescription = null, Modifier.size(18.dp))
                }
                Text(stringResource(R.string.day_done_my_location), Modifier.padding(start = 6.dp))
            }
        }
    }
    if (arrival.fix != null) {
        TextButton(onClick = actions.onUsePlanned) { Text(stringResource(R.string.day_done_reset)) }
    }
}

@Composable
private fun MissionArrivalPreview(
    day: MissionPlanDay,
    range: MissionArrivalRange,
    fix: MissionArrivalFix?,
) {
    val arrival = fix?.arrivalMeters ?: range.plannedMeters
    Text(
        stringResource(
            if (fix == null) R.string.day_done_planned_length else R.string.day_done_day_length,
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
    fix?.offRouteMeters?.takeIf { it >= OFF_ROUTE_NOTICE_METERS }?.let { off ->
        Text(
            stringResource(R.string.day_done_off_route, off.toMissionPlanDistance()),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
        )
    }
}

private const val OFF_ROUTE_NOTICE_METERS = 150.0
