package com.glancemap.glancemapcompanionapp.routes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.SportsScore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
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
import androidx.compose.ui.text.style.TextOverflow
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

/**
 * "Finish day" with a finish flag until the day is done, then a tonal "Day N done" that reopens the day on tap.
 * [prominent] fills the Finish day button where it is the main action, as at the bottom of a trip day's activity.
 */
@Composable
internal fun TripDayFinishButton(
    dayNumber: Int,
    completed: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    prominent: Boolean = false,
) {
    val description =
        if (completed) {
            stringResource(R.string.trip_day_finished_description, dayNumber)
        } else {
            stringResource(R.string.trip_day_finish_description, dayNumber)
        }
    val label =
        if (completed) {
            stringResource(R.string.trip_day_finished, dayNumber)
        } else {
            stringResource(R.string.trip_day_finish)
        }
    val described = modifier.semantics { contentDescription = description }
    val content: @Composable RowScope.() -> Unit = {
        Icon(
            if (completed) Icons.Default.CheckCircle else Icons.Default.SportsScore,
            contentDescription = null,
            Modifier.size(18.dp),
        )
        Text(label, Modifier.padding(start = 6.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    when {
        completed -> FilledTonalButton(onClick = onClick, modifier = described, content = content)
        prominent -> Button(onClick = onClick, modifier = described, content = content)
        else -> OutlinedButton(onClick = onClick, modifier = described, content = content)
    }
}

/** A gap between the selected day's end and the next day's start, after a day finished somewhere else. */
@Composable
internal fun TripOverviewGapWarning(
    selected: TripOverviewStage?,
    uiState: TripPlanUiState,
) {
    val day = selected?.day?.takeIf { !it.isRestDay && selected.ui != null }
    day?.let { uiState.gapToNextDayMeters(it.id) }?.let { gap ->
        Text(
            stringResource(R.string.trip_gap_warning, gap.toTripPlanDistance()),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
        )
    }
}

/** Rebalance as a text button, in the trip plan beside + Day off. */
@Composable
internal fun TripRebalanceButton(
    uiState: TripPlanUiState,
    onRebalance: (TripStageSplit) -> Unit,
    modifier: Modifier = Modifier,
) {
    TripRebalanceAction(uiState, onRebalance) { open ->
        TextButton(onClick = open, modifier = modifier) { Text(stringResource(R.string.trip_rebalance_short)) }
    }
}

/**
 * Rebalance of the days that are left, behind whichever [button] the screen draws; none when it has nothing to do
 * or explain. The split is picked in the confirmation, starting from the trip's saved split.
 */
@Composable
internal fun TripRebalanceAction(
    uiState: TripPlanUiState,
    onRebalance: (TripStageSplit) -> Unit,
    button: @Composable (open: () -> Unit) -> Unit,
) {
    val plan = remember(uiState.planDays) { uiState.planDays.rebalanceRuns() }
    if (plan.runs.isEmpty() && plan.leftOut.isEmpty()) return
    var confirming by remember { mutableStateOf(false) }
    val savedSplit = uiState.selectedTrip?.stageSplit ?: TripStageSplit.WALKING_TIME
    // Starts from the trip's saved split and follows it when the plan changes it elsewhere.
    var split by remember(uiState.selectedTripId, savedSplit) { mutableStateOf(savedSplit) }
    button { confirming = true }
    if (confirming) {
        TripRebalanceDialog(
            plan = plan,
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

/** Confirms a rebalance, with the split picked here, and names the days without a route it cannot include. */
@Composable
private fun TripRebalanceDialog(
    plan: TripRebalanceRuns,
    split: TripStageSplit,
    onSelectSplit: (TripStageSplit) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val possible = plan.runs.isNotEmpty()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.trip_rebalance)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (possible) {
                    Box(Modifier.testTag("trip-rebalance-split")) {
                        TripStageSplitPicker(
                            split = split,
                            onSelect = onSelectSplit,
                            label = R.string.trip_rebalance_split,
                        )
                    }
                    Text(stringResource(R.string.trip_rebalance_message))
                }
                if (plan.leftOut.isNotEmpty()) {
                    val days = plan.leftOut.joinToString { it.dayNumber.toString() }
                    Text(
                        stringResource(R.string.trip_rebalance_left_out, days),
                        Modifier.testTag("trip-rebalance-left-out"),
                    )
                }
            }
        },
        confirmButton = {
            if (possible) {
                TextButton(onClick = onConfirm) { Text(stringResource(R.string.trip_rebalance_confirm)) }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(if (possible) R.string.common_action_cancel else R.string.common_action_close))
            }
        },
    )
}
