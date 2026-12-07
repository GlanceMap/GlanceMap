package com.glancemap.glancemapcompanionapp.routes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R

/** "Done 2 of 7 hiking days · 54.2 km left", once at least one day is ticked. */
@Composable
internal fun TripOverviewProgressLine(uiState: TripPlanUiState) {
    val progress = uiState.tripProgress()
    if (progress.doneDays == 0) return
    Text(
        stringResource(
            R.string.trip_progress,
            progress.doneDays,
            progress.hikingDays,
            progress.remainingMeters.toTripPlanDistance(),
        ),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
    )
}

/** Ticks a hiking day as done, or un-ticks it; the host asks where the hiker really stopped. */
@Composable
internal fun TripDayDoneButton(
    day: TripPlanDay,
    onMarkDone: (dayId: String) -> Unit,
    onReopenDay: (dayId: String) -> Unit,
) {
    val description = stringResource(R.string.day_done_mark, day.dayNumber)
    OutlinedButton(
        onClick = { if (day.completed) onReopenDay(day.id) else onMarkDone(day.id) },
        modifier =
            Modifier.testTag("trip-day-done").semantics {
                if (!day.completed) contentDescription = description
            },
    ) {
        if (!day.completed) Icon(Icons.Default.Check, contentDescription = null, Modifier.size(18.dp))
        Text(
            stringResource(if (day.completed) R.string.day_done_reopen else R.string.trip_tab_done),
            Modifier.padding(start = if (day.completed) 0.dp else 6.dp),
        )
    }
}

/**
 * A gap before the next day, and at the bottom of the trip overview the rebalance of the days that are left:
 * the same split choice as when the trip was created, then the button that applies it.
 */
@Composable
internal fun TripOverviewDoneControls(
    selected: TripOverviewStage?,
    uiState: TripPlanUiState,
    onRebalance: (TripStageSplit) -> Unit,
) {
    var confirmRebalance by remember { mutableStateOf(false) }
    val savedSplit = uiState.selectedTrip?.stageSplit ?: TripStageSplit.WALKING_TIME
    // Starts from the trip's saved split and follows it when the plan changes it elsewhere.
    var split by remember(uiState.selectedTripId, savedSplit) { mutableStateOf(savedSplit) }
    val day = selected?.day?.takeIf { !it.isRestDay && selected.ui != null }
    day?.let { uiState.gapToNextDayMeters(it.id) }?.let { gap ->
        Text(
            stringResource(R.string.trip_gap_warning, gap.toTripPlanDistance()),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
        )
    }
    if (uiState.planDays.canRebalanceRemainingStages()) {
        Box(Modifier.testTag("trip-rebalance-split")) {
            TripStageSplitPicker(split = split, onSelect = { split = it }, label = R.string.trip_rebalance_split)
        }
        OutlinedButton(
            onClick = { confirmRebalance = true },
            modifier = Modifier.testTag("trip-rebalance"),
        ) { Text(stringResource(R.string.trip_rebalance)) }
    }
    if (confirmRebalance) {
        TripRebalanceDialog(
            split = split,
            onSelectSplit = null,
            onDismiss = { confirmRebalance = false },
            onConfirm = {
                onRebalance(split)
                confirmRebalance = false
            },
        )
    }
}

/**
 * The trip plan's Rebalance, to the right of + Day off. The overview keeps its split picker beside the button;
 * here the picker sits in the confirmation, starting from the trip's saved split.
 */
@Composable
internal fun TripPlanRebalanceButton(
    uiState: TripPlanUiState,
    onRebalance: (TripStageSplit) -> Unit,
) {
    if (!uiState.planDays.canRebalanceRemainingStages()) return
    var confirming by remember { mutableStateOf(false) }
    val savedSplit = uiState.selectedTrip?.stageSplit ?: TripStageSplit.WALKING_TIME
    var split by remember(uiState.selectedTripId, savedSplit) { mutableStateOf(savedSplit) }
    TextButton(
        onClick = { confirming = true },
        modifier = Modifier.testTag("trip-plan-rebalance"),
    ) { Text(stringResource(R.string.trip_rebalance_short)) }
    if (confirming) {
        TripRebalanceDialog(
            split = split,
            onSelectSplit = { split = it },
            onDismiss = { confirming = false },
            onConfirm = {
                onRebalance(split)
                confirming = false
            },
        )
    }
}

/** Confirms a rebalance; with [onSelectSplit] the split is picked here rather than shown. */
@Composable
private fun TripRebalanceDialog(
    split: TripStageSplit,
    onSelectSplit: ((TripStageSplit) -> Unit)?,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.trip_rebalance)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (onSelectSplit == null) {
                    Text(stringResource(R.string.trip_stage_split_selected, stringResource(split.labelRes())))
                } else {
                    TripStageSplitPicker(
                        split = split,
                        onSelect = onSelectSplit,
                        label = R.string.trip_rebalance_split,
                    )
                }
                Text(stringResource(R.string.trip_rebalance_message))
            }
        },
        confirmButton = { TextButton(onClick = onConfirm) { Text(stringResource(R.string.trip_rebalance_confirm)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_action_cancel)) } },
    )
}
