@file:Suppress("FunctionNaming")

package com.glancemap.glancemapcompanionapp.routes

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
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
@Suppress("LongParameterList") // The tab reads the host's plan, selection and "day done" state as they are.
@Composable
internal fun MissionTripPanel(
    uiState: MissionPlanUiState,
    missionAdventureId: String,
    selectedDayId: String?,
    showNights: Boolean,
    actions: MissionTripActions,
    arrivalPick: MissionArrivalPickState? = null,
) {
    val adventure = uiState.adventures.firstOrNull { it.id == missionAdventureId }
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
                Button(onClick = actions.onUseAdventure) { Text(stringResource(R.string.mission_tab_show_adventure)) }
            }
            else -> {
                val stages = uiState.tripStages()
                val selected = stages.firstOrNull { it.day.id == selectedDayId } ?: stages.firstOrNull()
                // The last dragged night: its day and the GPX finish it had before the move.
                var undo by remember(missionAdventureId) { mutableStateOf<Pair<String, Double>?>(null) }
                // A night moved before a day was ticked as done must not be undone underneath that tick.
                val doneDays = uiState.planDays.count(MissionPlanDay::completed)
                LaunchedEffect(doneDays) { undo = null }
                arrivalPick?.let { MissionArrivalPickBanner(it, uiState) }
                MissionTripProgressLine(uiState)
                MissionTripDayChips(stages, selected?.day?.id, actions.onSelectDay)
                selected?.let { MissionTripSelectedDay(it, uiState.weatherFor(it.day)) }
                MissionTripProfile(stages, selected?.day?.id, actions.onSelectDay) { drag ->
                    undo = drag.handle.dayId to drag.handle.gpxEndMeters
                    actions.onMoveNight(drag.handle.dayId, drag.handle.gpxEndAt(drag.targetTripMeters))
                }
                uiState.message?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                MissionTripControls(selected, showNights, actions)
                MissionTripDoneControls(
                    selected,
                    uiState,
                    onMarkDone = actions.onMarkDone,
                    onReopenDay = actions.onReopenDay,
                    onRebalance = {
                        undo = null
                        actions.onRebalance()
                    },
                )
                undo?.let { (dayId, previousEnd) ->
                    TextButton(
                        onClick = {
                            actions.onMoveNight(dayId, previousEnd)
                            undo = null
                        },
                        modifier = Modifier.testTag("mission-undo-night"),
                    ) { Text(stringResource(R.string.mission_tab_undo_night)) }
                }
            }
        }
    }
}

@Composable
private fun MissionTripDayChips(
    stages: List<MissionTripStage>,
    selectedDayId: String?,
    onSelectDay: (String) -> Unit,
) {
    val list = rememberLazyListState()
    val selectedIndex = stages.indexOfFirst { it.day.id == selectedDayId }
    LaunchedEffect(selectedIndex) { if (selectedIndex >= 0) list.animateScrollToItem(selectedIndex) }
    LazyRow(state = list, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        items(stages, key = { it.day.id }) { stage ->
            val selected = stage.day.id == selectedDayId
            Card(
                onClick = { onSelectDay(stage.day.id) },
                modifier = Modifier.width(DAY_CHIP_WIDTH).testTag("mission-day-chip-${stage.day.dayNumber}"),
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

@Composable
private fun MissionTripControls(
    selected: MissionTripStage?,
    showNights: Boolean,
    actions: MissionTripActions,
) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        selected?.ui?.let { ui ->
            Button(onClick = { actions.onOpenDay(ui) }, modifier = Modifier.testTag("mission-open-day")) {
                Text(stringResource(R.string.mission_tab_open_day, ui.day.dayNumber))
            }
        }
        FilterChip(
            selected = showNights,
            onClick = { actions.onShowNights(!showNights) },
            label = { Text(stringResource(R.string.mission_tab_nights_on_map)) },
        )
        TextButton(onClick = actions.onOpenRecap) { Text(stringResource(R.string.mission_tab_recap)) }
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
