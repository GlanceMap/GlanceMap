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
 * The whole adventure inside the map's Hike panel: one chip per day, the trip's elevation profile coloured per
 * stage, and the selected day's numbers. A day opens in the normal single-day hike view.
 */
@Suppress("LongParameterList") // The host owns both map picks (day done, night move); the tab only shows them.
@Composable
internal fun MissionTripPanel(
    uiState: MissionPlanUiState,
    missionAdventureId: String,
    selectedDayId: String?,
    actions: MissionTripActions,
    arrivalPick: MissionArrivalPickState? = null,
    nightPick: MissionNightMapPickState? = null,
) {
    val adventure = uiState.adventures.firstOrNull { it.id == missionAdventureId }
    // The moved nights, dragged here or tapped on the map, undone one at a time, newest first.
    val undo = nightPick?.undo ?: remember(missionAdventureId) { MissionNightUndoHistory() }
    // A night moved before a day was ticked as done must not be undone underneath that tick; another trip
    // starts with no history.
    val doneDays = uiState.planDays.count(MissionPlanDay::completed)
    LaunchedEffect(missionAdventureId, doneDays) { undo.keepFor(missionAdventureId to doneDays) }
    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp)
                .padding(bottom = 12.dp)
                .testTag("mission-trip-panel"),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            when {
                adventure == null -> Text(stringResource(R.string.mission_tab_missing))
                uiState.selectedAdventureId != missionAdventureId -> {
                    Text(stringResource(R.string.mission_tab_other_adventure, adventure.name))
                    Button(onClick = actions.onUseAdventure) {
                        Text(stringResource(R.string.mission_tab_show_adventure))
                    }
                }
                else ->
                    MissionTripContent(
                        uiState,
                        selectedDayId,
                        actions,
                        arrivalPick,
                        nightPick,
                        onNightMoved = undo::record,
                        onUndoNight =
                            undo.last?.let {
                                {
                                    undo.pop()?.let { moved ->
                                        actions.onMoveNight(moved.dayId, moved.previousGpxEndMeters)
                                    }
                                }
                            },
                        onRebalance = { split ->
                            undo.clear()
                            actions.onRebalance(split)
                        },
                    )
            }
        }
    }
}

@Suppress("LongParameterList") // The tab reads the host's plan, selection and "day done" state as they are.
@Composable
private fun MissionTripContent(
    uiState: MissionPlanUiState,
    selectedDayId: String?,
    actions: MissionTripActions,
    arrivalPick: MissionArrivalPickState?,
    nightPick: MissionNightMapPickState?,
    onNightMoved: (MissionNightUndo) -> Unit,
    onUndoNight: (() -> Unit)?,
    onRebalance: (MissionStageSplit) -> Unit,
) {
    val stages = uiState.tripStages()
    val selected = stages.firstOrNull { it.day.id == selectedDayId } ?: stages.firstOrNull()
    var removeDayId by remember { mutableStateOf<String?>(null) }
    arrivalPick?.let { MissionArrivalPickBanner(it, uiState) }
    nightPick?.let { MissionNightMapPickBanner(it, uiState) }
    MissionTripProgressLine(uiState)
    MissionTripDayChips(stages, selected?.day?.id, actions.onSelectDay) { removeDayId = it }
    stages.firstOrNull { it.day.id == removeDayId }?.let { stage ->
        MissionRemoveDayDialog(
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
    selected?.let { MissionTripSelectedDay(it, uiState.weatherFor(it.day)) }
    MissionTripActionProfile(stages, selected?.day?.id, actions, onUndoNight) { drag ->
        onNightMoved(
            MissionNightUndo(drag.handle.dayId, drag.handle.gpxEndMeters),
        )
    }
    uiState.message?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    MissionTripControls(selected, actions)
    MissionTripDoneControls(selected, uiState, onRebalance)
}

/** The trip profile, wired to the host: tap selects a day, a dragged night previews on the map and saves on drop. */
@Composable
private fun MissionTripActionProfile(
    stages: List<MissionTripStage>,
    selectedDayId: String?,
    actions: MissionTripActions,
    onUndoNight: (() -> Unit)?,
    onMoved: (MissionNightDrag) -> Unit,
) {
    MissionTripProfile(
        stages,
        selectedDayId,
        actions.onSelectDay,
        MissionNightEditing(
            onMove = { drag ->
                onMoved(drag)
                actions.onMoveNight(drag.handle.dayId, drag.handle.gpxEndAt(drag.targetTripMeters))
            },
            onDrag = { drag ->
                actions.onPreviewNight(
                    drag?.let { current ->
                        stages.nightPreviewPoint(current)?.let { MissionNightPreview(current.handle.dayId, it) }
                    },
                )
            },
            onUndo = onUndoNight,
        ),
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MissionTripDayChips(
    stages: List<MissionTripStage>,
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
                        ).testTag("mission-day-chip-${stage.day.dayNumber}"),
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
                                R.string.mission_tab_day_done_short
                            } else {
                                R.string.mission_tab_day_short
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
private fun MissionTripSelectedDay(
    stage: MissionTripStage,
    weather: MissionDayWeatherUiState?,
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(stage.day.dayTitle(), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text(
            stage.day.name ?: stage.ui?.route?.displayName ?: stringResource(
                if (stage.day.isRestDay) R.string.adventure_day_off else R.string.adventure_route_to_choose,
            ),
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        stage.ui?.let { ui ->
            Text(
                listOfNotNull(
                    ui.briefing.distanceMeters.toMissionPlanDistance(),
                    "↑ ${ui.briefing.ascentMeters.roundToInt()} m",
                    "↓ ${ui.briefing.descentMeters.roundToInt()} m",
                    ui.briefing.estimatedDurationSeconds.toMissionPlanDuration(),
                    ui.energy.activityKcal
                        .takeIf { it > 0.0 }
                        ?.let { stringResource(R.string.recap_kcal, it.toKcalText()) },
                ).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
            )
        }
        Text(
            listOf(
                stringResource(R.string.mission_tab_night, stage.day.nightSummary()),
                weather.compactForecast(stage.day),
            ).joinToString(" · "),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        MissionStopReviewWarning(stage.day)
    }
}

/** Open the selected day and tick it as done side by side, with the way back to the full plan underneath. */
@Composable
private fun MissionTripControls(
    selected: MissionTripStage?,
    actions: MissionTripActions,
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
                    modifier = Modifier.weight(1f).testTag("mission-open-day"),
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null, Modifier.size(18.dp))
                    Text(
                        stringResource(R.string.mission_tab_open_day, ui.day.dayNumber),
                        Modifier.padding(start = 6.dp),
                    )
                }
                MissionDayDoneButton(selected.day, actions.onMarkDone, actions.onReopenDay)
            }
        }
        TextButton(onClick = actions.onOpenPlan, modifier = Modifier.testTag("mission-edit-plan")) {
            Icon(Icons.Default.EditNote, contentDescription = null, Modifier.size(18.dp))
            Text(stringResource(R.string.mission_tab_edit_plan), Modifier.padding(start = 6.dp))
        }
    }
}

@Composable
private fun MissionTripStage.chipDetail(): String =
    when {
        day.isRestDay -> stringResource(R.string.mission_tab_day_off_short)
        ui == null -> "—"
        else -> ui.briefing.distanceMeters.toMissionPlanDistance()
    }

private val DAY_CHIP_WIDTH = 72.dp
