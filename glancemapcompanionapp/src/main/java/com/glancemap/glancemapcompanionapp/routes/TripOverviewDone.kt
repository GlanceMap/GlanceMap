package com.glancemap.glancemapcompanionapp.routes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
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
import androidx.compose.ui.Alignment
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

/** The trip overview's Finish day for the selected hiking day; the host asks where the hiker really stopped. */
@Composable
internal fun TripDayDoneButton(
    day: TripPlanDay,
    onMarkDone: (dayId: String) -> Unit,
    onReopenDay: (dayId: String) -> Unit,
) {
    TripDayFinishButton(
        dayNumber = day.dayNumber,
        completed = day.completed,
        onClick = { if (day.completed) onReopenDay(day.id) else onMarkDone(day.id) },
        modifier = Modifier.testTag("trip-day-done"),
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

/** The trip overview's last row: the Trip Plan screen, named and drawn as in the menu, and Rebalance beside it. */
@Composable
internal fun TripOverviewPlanRow(
    uiState: TripPlanUiState,
    onOpenPlan: () -> Unit,
    onRebalance: (TripStageSplit) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TextButton(onClick = onOpenPlan, modifier = Modifier.testTag("trip-edit-plan")) {
            Icon(Icons.Default.CalendarMonth, contentDescription = null, Modifier.size(18.dp))
            Text(stringResource(R.string.menu_trip_plan), Modifier.padding(start = 6.dp), maxLines = 1)
        }
        TripRebalanceButton(uiState, onRebalance, Modifier.testTag("trip-rebalance"))
    }
}

/**
 * Rebalance of the days that are left, in the trip plan beside + Day off and in the trip overview beside
 * Trip Plan. The split is picked in the confirmation, starting from the trip's saved split.
 */
@Composable
internal fun TripRebalanceButton(
    uiState: TripPlanUiState,
    onRebalance: (TripStageSplit) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (!uiState.planDays.canRebalanceRemainingStages()) return
    var confirming by remember { mutableStateOf(false) }
    val savedSplit = uiState.selectedTrip?.stageSplit ?: TripStageSplit.WALKING_TIME
    // Starts from the trip's saved split and follows it when the plan changes it elsewhere.
    var split by remember(uiState.selectedTripId, savedSplit) { mutableStateOf(savedSplit) }
    TextButton(onClick = { confirming = true }, modifier = modifier) {
        Text(stringResource(R.string.trip_rebalance_short))
    }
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

/** Confirms a rebalance, with the split picked here. */
@Composable
private fun TripRebalanceDialog(
    split: TripStageSplit,
    onSelectSplit: (TripStageSplit) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.trip_rebalance)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.testTag("trip-rebalance-split")) {
                    TripStageSplitPicker(split = split, onSelect = onSelectSplit, label = R.string.trip_rebalance_split)
                }
                Text(stringResource(R.string.trip_rebalance_message))
            }
        },
        confirmButton = { TextButton(onClick = onConfirm) { Text(stringResource(R.string.trip_rebalance_confirm)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_action_cancel)) } },
    )
}
