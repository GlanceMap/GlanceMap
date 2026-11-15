@file:Suppress("FunctionNaming")

package com.glancemap.glancemapcompanionapp.routes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R

/** "Done 2 of 7 hiking days · 54.2 km left", once at least one day is ticked. */
@Composable
internal fun MissionTripProgressLine(uiState: MissionPlanUiState) {
    val progress = uiState.tripProgress()
    if (progress.doneDays == 0) return
    Text(
        stringResource(
            R.string.trip_progress,
            progress.doneDays,
            progress.hikingDays,
            progress.remainingMeters.toMissionPlanDistance(),
        ),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
    )
}

/**
 * Ticking the selected day as done (at its planned finish or where the hiker really stopped), un-ticking it, and
 * the optional rebalance of the days that are left.
 */
@Composable
internal fun MissionTripDoneControls(
    selected: MissionTripStage?,
    uiState: MissionPlanUiState,
    onCompleteDay: (dayId: String, arrivalMeters: Double?) -> Unit,
    onReopenDay: (dayId: String) -> Unit,
    onRebalance: () -> Unit,
) {
    var doneDayId by rememberSaveable { mutableStateOf<String?>(null) }
    var confirmRebalance by remember { mutableStateOf(false) }
    val day = selected?.day?.takeIf { !it.isRestDay && selected.ui != null }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        day?.let { uiState.gapToNextDayMeters(it.id) }?.let { gap ->
            Text(
                stringResource(R.string.trip_gap_warning, gap.toMissionPlanDistance()),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (day != null) {
                OutlinedButton(
                    onClick = { if (day.completed) onReopenDay(day.id) else doneDayId = day.id },
                    modifier = Modifier.testTag("mission-day-done"),
                ) {
                    if (!day.completed) Icon(Icons.Default.Check, contentDescription = null, Modifier.size(18.dp))
                    Text(
                        if (day.completed) {
                            stringResource(R.string.day_done_reopen)
                        } else {
                            stringResource(R.string.day_done_mark, day.dayNumber)
                        },
                        Modifier.padding(start = if (day.completed) 0.dp else 6.dp),
                    )
                }
            }
            if (uiState.planDays.canRebalanceRemainingStages()) {
                OutlinedButton(
                    onClick = { confirmRebalance = true },
                    modifier = Modifier.testTag("mission-rebalance"),
                ) { Text(stringResource(R.string.trip_rebalance)) }
            }
        }
    }
    uiState.planDays.firstOrNull { it.id == doneDayId }?.let { doneDay ->
        MissionDayDoneDialog(
            day = doneDay,
            range = uiState.arrivalRange(doneDay.id),
            onDismiss = { doneDayId = null },
            onConfirm = { arrival ->
                onCompleteDay(doneDay.id, arrival)
                doneDayId = null
            },
        )
    }
    if (confirmRebalance) {
        MissionRebalanceDialog(
            onDismiss = { confirmRebalance = false },
            onConfirm = {
                onRebalance()
                confirmRebalance = false
            },
        )
    }
}

@Composable
private fun MissionRebalanceDialog(
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.trip_rebalance)) },
        text = { Text(stringResource(R.string.trip_rebalance_message)) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(stringResource(R.string.trip_rebalance_confirm)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_action_cancel)) } },
    )
}
