package com.glancemap.glancemapcompanionapp.routes

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import kotlin.math.roundToInt

/**
 * The whole trip inside the map's Hike panel: one chip per day, the trip's elevation profile coloured per
 * stage, and the selected day's numbers. A day opens in the normal single-day hike view.
 */
@Suppress("LongParameterList") // The host owns both map picks (day done, night move); the tab only shows them.
@Composable
internal fun TripOverviewPanel(
    uiState: TripPlanUiState,
    tripId: String,
    selectedDayId: String?,
    actions: TripOverviewActions,
    arrivalPick: TripArrivalPickState? = null,
    nightPick: TripNightMapPickState? = null,
) {
    val trip = uiState.trips.firstOrNull { it.id == tripId }
    // The last dragged night, offered for undo until another night moves or the tab closes.
    var undo by remember(tripId) { mutableStateOf<TripNightUndo?>(null) }
    // A night moved before a day was ticked as done must not be undone underneath that tick.
    val doneDays = uiState.planDays.count(TripPlanDay::completed)
    LaunchedEffect(doneDays) { undo = null }
    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp)
                .padding(bottom = 12.dp)
                .testTag("trip-trip-panel"),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            when {
                trip == null -> Text(stringResource(R.string.trip_tab_missing))
                uiState.selectedTripId != tripId -> {
                    Text(stringResource(R.string.trip_tab_other_trip, trip.name))
                    Button(onClick = actions.onUseTrip) {
                        Text(stringResource(R.string.trip_tab_show_trip))
                    }
                }
                else ->
                    TripOverviewContent(
                        uiState,
                        selectedDayId,
                        actions,
                        arrivalPick,
                        nightPick,
                        onNightMoved = { undo = it },
                        onUndoNight =
                            undo?.let { moved ->
                                {
                                    actions.onMoveNight(moved.dayId, moved.previousGpxEndMeters)
                                    undo = null
                                }
                            },
                        onRebalance = { split ->
                            undo = null
                            actions.onRebalance(split)
                        },
                    )
            }
        }
    }
}

/** A dropped night: what to restore on undo. */
private class TripNightUndo(
    val dayId: String,
    val previousGpxEndMeters: Double,
)

@Suppress("LongParameterList") // The tab reads the host's plan, selection and "day done" state as they are.
@Composable
private fun TripOverviewContent(
    uiState: TripPlanUiState,
    selectedDayId: String?,
    actions: TripOverviewActions,
    arrivalPick: TripArrivalPickState?,
    nightPick: TripNightMapPickState?,
    onNightMoved: (TripNightUndo) -> Unit,
    onUndoNight: (() -> Unit)?,
    onRebalance: (TripStageSplit) -> Unit,
) {
    val stages = uiState.tripStages()
    val selected = stages.firstOrNull { it.day.id == selectedDayId } ?: stages.firstOrNull()
    var removeDayId by remember { mutableStateOf<String?>(null) }
    arrivalPick?.let { TripArrivalPickBanner(it, uiState) }
    nightPick?.let { TripNightMapPickBanner(it, uiState) }
    TripOverviewProgressLine(uiState)
    TripOverviewDayChips(stages, selected?.day?.id, actions.onSelectDay) { removeDayId = it }
    stages.firstOrNull { it.day.id == removeDayId }?.let { stage ->
        TripRemoveDayDialog(
            stage = stage,
            stages = stages,
            options = uiState.planDays.removalOptions(stage.day.id),
            onRemove = { mode ->
                removeDayId = null
                // Keep a neighbour selected so the map and profile do not jump back to Day 1.
                stages.neighbourOf(stage)?.let { actions.onSelectDay(it.day.id) }
                actions.onRemoveDay(stage.day.id, mode)
            },
            onDismiss = { removeDayId = null },
        )
    }
    selected?.let { TripOverviewSelectedDay(it, uiState.weatherFor(it.day)) }
    TripOverviewActionProfile(stages, selected?.day?.id, actions, onUndoNight) { drag ->
        onNightMoved(
            TripNightUndo(drag.handle.dayId, drag.handle.gpxEndMeters),
        )
    }
    uiState.message?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    TripOverviewControls(selected, actions)
    TripOverviewDoneControls(selected, uiState, onRebalance)
}

/** The trip profile, wired to the host: tap selects a day, a dragged night previews on the map and saves on drop. */
@Composable
private fun TripOverviewActionProfile(
    stages: List<TripOverviewStage>,
    selectedDayId: String?,
    actions: TripOverviewActions,
    onUndoNight: (() -> Unit)?,
    onMoved: (TripNightDrag) -> Unit,
) {
    TripOverviewProfile(
        stages,
        selectedDayId,
        actions.onSelectDay,
        TripNightEditing(
            onMove = { drag ->
                onMoved(drag)
                actions.onMoveNight(drag.handle.dayId, drag.handle.gpxEndAt(drag.targetTripMeters))
            },
            onDrag = { drag ->
                actions.onPreviewNight(
                    drag?.let { current ->
                        stages.nightPreviewPoint(current)?.let { TripNightPreview(current.handle.dayId, it) }
                    },
                )
            },
            onUndo = onUndoNight,
        ),
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TripOverviewDayChips(
    stages: List<TripOverviewStage>,
    selectedDayId: String?,
    onSelectDay: (String) -> Unit,
    onLongPressDay: (String) -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val list = rememberLazyListState()
    val selectedIndex = stages.indexOfFirst { it.day.id == selectedDayId }
    LaunchedEffect(selectedIndex) { if (selectedIndex >= 0) list.animateScrollToItem(selectedIndex) }
    LazyRow(state = list, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        items(stages, key = { it.day.id }) { stage ->
            val selected = stage.day.id == selectedDayId
            Card(
                modifier =
                    Modifier
                        .width(DAY_CHIP_WIDTH)
                        .clip(CardDefaults.shape)
                        .combinedClickable(
                            onClick = { onSelectDay(stage.day.id) },
                            onLongClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                onLongPressDay(stage.day.id)
                            },
                        ).testTag("trip-day-chip-${stage.day.dayNumber}"),
                colors =
                    CardDefaults.cardColors(
                        containerColor =
                            if (selected) {
                                MaterialTheme.colorScheme.inverseSurface
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            },
                        contentColor =
                            if (selected) {
                                MaterialTheme.colorScheme.inverseOnSurface
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                    ),
            ) {
                Box(Modifier.fillMaxWidth().height(4.dp).background(Color(stage.colorArgb)))
                Column(Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
                    Text(
                        stringResource(
                            if (stage.day.completed) {
                                R.string.trip_tab_day_done_short
                            } else {
                                R.string.trip_tab_day_short
                            },
                            stage.day.dayNumber,
                        ),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(stage.chipDetail(), style = MaterialTheme.typography.labelSmall, maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun TripOverviewSelectedDay(
    stage: TripOverviewStage,
    weather: TripDayWeatherUiState?,
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(stage.day.dayTitle(), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text(
            stage.day.name ?: stage.ui?.route?.displayName ?: stringResource(
                if (stage.day.isRestDay) R.string.trip_day_off else R.string.trip_route_to_choose,
            ),
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        stage.ui?.let { ui ->
            Text(
                listOfNotNull(
                    ui.briefing.distanceMeters.toTripPlanDistance(),
                    "↑ ${ui.briefing.ascentMeters.roundToInt()} m",
                    "↓ ${ui.briefing.descentMeters.roundToInt()} m",
                    ui.briefing.estimatedDurationSeconds.toTripPlanDuration(),
                    ui.energy.activityKcal
                        .takeIf { it > 0.0 }
                        ?.let { stringResource(R.string.recap_kcal, it.toKcalText()) },
                ).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
            )
        }
        Text(
            listOf(
                stringResource(R.string.trip_tab_night, stage.day.nightSummary()),
                weather.compactForecast(stage.day),
            ).joinToString(" · "),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        TripStopReviewWarning(stage.day)
    }
}

/** Open the selected day and tick it as done side by side, with the way back to the full plan underneath. */
@Composable
private fun TripOverviewControls(
    selected: TripOverviewStage?,
    actions: TripOverviewActions,
) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        selected?.ui?.let { ui ->
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Button(
                    onClick = { actions.onOpenDay(ui) },
                    modifier = Modifier.weight(1f).testTag("trip-open-day"),
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null, Modifier.size(18.dp))
                    Text(
                        stringResource(R.string.trip_tab_open_day, ui.day.dayNumber),
                        Modifier.padding(start = 6.dp),
                    )
                }
                TripDayDoneButton(selected.day, actions.onMarkDone, actions.onReopenDay)
            }
        }
        TextButton(onClick = actions.onOpenPlan, modifier = Modifier.testTag("trip-edit-plan")) {
            Icon(Icons.Default.EditNote, contentDescription = null, Modifier.size(18.dp))
            Text(stringResource(R.string.trip_tab_edit_plan), Modifier.padding(start = 6.dp))
        }
    }
}

@Composable
private fun TripOverviewStage.chipDetail(): String =
    when {
        day.isRestDay -> stringResource(R.string.trip_tab_day_off_short)
        ui == null -> "—"
        else -> ui.briefing.distanceMeters.toTripPlanDistance()
    }

private val DAY_CHIP_WIDTH = 72.dp
