@file:Suppress("FunctionNaming")

package com.glancemap.glancemapcompanionapp.routes

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Map
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import kotlin.math.roundToInt

@Suppress(
    "LongMethod",
    "LongParameterList",
    "CyclomaticComplexMethod",
) // This screen wires the adventure list, day editor, and existing route dialogs.
@Composable
fun MissionPlanScreen(
    uiState: MissionPlanUiState,
    routes: List<RouteLibraryRoute>,
    onBack: () -> Unit,
    onSaveAdventure: (String?, MissionAdventureUpdate) -> Unit,
    onSelectAdventure: (String) -> Unit,
    onAddBlankDay: (Boolean) -> Unit,
    onAssignRoute: (String, String) -> Unit,
    onImportRoute: (String, Uri) -> Unit,
    onCreateRoute: (String) -> Unit,
    onSetToday: (MissionPlanDayUi) -> Unit,
    onUpdateDay: (String, MissionPlanDayUpdate) -> Unit,
    onChangeDay: (String, (MissionPlanDay) -> MissionPlanDayUpdate) -> Unit,
    onMoveDay: (String, Int) -> Unit,
    onRemoveDay: (String) -> Unit,
    onLoadDayWeather: (String, Boolean) -> Unit,
    onRetry: () -> Unit,
    onLoadStageSource: suspend (String, String) -> MissionRouteStageSource,
    onImportStageRoute: suspend (Uri) -> String,
    onApplyStages: suspend (String, String, List<String>, List<Double>) -> Unit,
    stagePlannerRequested: Boolean = false,
    stagePlannerRouteId: String? = null,
    onStagePlannerRequestConsumed: () -> Unit = {},
    onLoadAllWeather: () -> Unit = {},
    onDuplicateAdventure: (String, MissionAdventureDuplicate) -> Unit = { _, _ -> },
    onDeleteAdventure: (String) -> Unit = {},
    onOpenOnMap: ((MissionAdventure) -> Unit)? = null,
) {
    var showAdventures by rememberSaveable { mutableStateOf(uiState.selectedAdventureId == null) }
    var sheetDayId by rememberSaveable(uiState.selectedAdventureId) { mutableStateOf<String?>(null) }
    val dragState = rememberMissionDayDragState()
    val rowSpacingPx = with(LocalDensity.current) { RECAP_ROW_SPACING.roundToPx() }
    var editAdventure by remember { mutableStateOf(false) }
    var duplicateAdventure by remember { mutableStateOf<MissionAdventure?>(null) }
    var deleteAdventure by remember { mutableStateOf<MissionAdventure?>(null) }
    var doneDayId by rememberSaveable { mutableStateOf<String?>(null) }
    var adventureToEdit by remember { mutableStateOf<MissionAdventure?>(null) }
    var routeDayId by rememberSaveable { mutableStateOf<String?>(null) }
    var importDayId by rememberSaveable { mutableStateOf<String?>(null) }
    var detailsDayId by rememberSaveable { mutableStateOf<String?>(null) }
    var timelineDayId by rememberSaveable { mutableStateOf<String?>(null) }
    var profileDayId by rememberSaveable { mutableStateOf<String?>(null) }
    var removeDayId by rememberSaveable { mutableStateOf<String?>(null) }
    var showStagePlanner by rememberSaveable { mutableStateOf(false) }
    var stageFocusDayId by rememberSaveable { mutableStateOf<String?>(null) }
    var stageInitialRouteId by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(stagePlannerRequested) {
        if (stagePlannerRequested) {
            stageInitialRouteId = stagePlannerRouteId
            stageFocusDayId = null
            showStagePlanner = true
            onStagePlannerRequestConsumed()
        }
    }
    val importLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            val dayId = importDayId
            importDayId = null
            if (uri != null && dayId != null) onImportRoute(dayId, uri)
        }
    val adventure = uiState.selectedAdventure
    val listVisible = showAdventures || adventure == null
    BackHandler(enabled = !listVisible && !editAdventure) { showAdventures = true }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilledTonalIconButton(onClick = { if (listVisible) onBack() else showAdventures = true }) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    stringResource(R.string.common_back_to_home_content_description),
                )
            }
            Text(
                if (listVisible) stringResource(R.string.adventure_list) else requireNotNull(adventure).name,
                Modifier.weight(1f),
                style = MaterialTheme.typography.titleLarge,
            )
            if (listVisible) {
                TextButton(onClick = {
                    adventureToEdit = null
                    editAdventure = true
                }) { Text(stringResource(R.string.adventure_new)) }
            } else {
                MissionAdventureMenu(
                    onEdit = {
                        adventureToEdit = adventure
                        editAdventure = true
                    },
                    onDuplicate = { duplicateAdventure = adventure },
                    onDelete = { deleteAdventure = adventure },
                )
            }
        }
        uiState.message?.let { message ->
            Text(message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            TextButton(onClick = onRetry) { Text(stringResource(R.string.mission_plan_try_again)) }
        }
        if (uiState.isLoading) {
            CircularProgressIndicator()
        } else if (listVisible) {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (uiState.adventures.isEmpty()) {
                    item {
                        Text(stringResource(R.string.adventure_empty), style = MaterialTheme.typography.bodyMedium)
                        Button(onClick = {
                            adventureToEdit = null
                            editAdventure = true
                        }) { Text(stringResource(R.string.adventure_new)) }
                    }
                }
                items(uiState.adventures, key = MissionAdventure::id) { item ->
                    Card(onClick = {
                        onSelectAdventure(item.id)
                        showAdventures = false
                    }, modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(item.name, style = MaterialTheme.typography.titleMedium)
                            Text(item.adventureSchedule(), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        } else {
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(RECAP_ROW_SPACING)) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            requireNotNull(adventure).adventureSchedule(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        adventure.notes?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                        MissionAdventureSummary(uiState.adventureTotals())
                        MissionTripProgressLine(uiState)
                        MissionRecapActions(
                            uiState = uiState,
                            onUpdateWeather = onLoadAllWeather,
                            planOnMap = onOpenOnMap != null,
                            onPlanAcrossDays = {
                                if (onOpenOnMap != null) {
                                    onOpenOnMap(adventure)
                                } else {
                                    stageInitialRouteId = null
                                    stageFocusDayId = null
                                    showStagePlanner = true
                                }
                            },
                        )
                    }
                }
                if (uiState.planDays.any(MissionPlanDay::canBeDragged)) {
                    item {
                        Text(
                            stringResource(R.string.recap_move_rest_hint),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                items(uiState.planDays, key = MissionPlanDay::id) { day ->
                    MissionDayDragRow(day, uiState.planDays, dragState, rowSpacingPx, onMoveDay) { displayed, lifted ->
                        MissionDayRow(
                            day = displayed,
                            routeDay = uiState.days.firstOrNull { it.day.id == day.id },
                            weather = uiState.weatherFor(day),
                            weatherLocation = uiState.restLocations[day.id],
                            selected = day.id == uiState.selectedDayId,
                            // A long-press that lifts a day off must not also open its sheet on release.
                            onOpen = { if (dragState.draggedDayId == null) sheetDayId = day.id },
                            lifted = lifted,
                        )
                    }
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(
                            onClick = { onAddBlankDay(false) },
                        ) { Text(stringResource(R.string.adventure_add_hike)) }
                        TextButton(
                            onClick = { onAddBlankDay(true) },
                        ) { Text(stringResource(R.string.adventure_add_rest)) }
                    }
                }
            }
        }
    }
    val sheetIndex = uiState.planDays.indexOfFirst { it.id == sheetDayId }
    if (sheetIndex >= 0 && adventure != null && !listVisible) {
        val day = uiState.planDays[sheetIndex]
        val routeDay = uiState.days.firstOrNull { it.day.id == day.id }
        MissionDaySheet(
            day = day,
            routeDay = routeDay,
            people = adventure.people,
            weather = uiState.weatherFor(day),
            weatherLocation = uiState.restLocations[day.id],
            restDayKcal = uiState.restDayKcal,
            selected = day.id == uiState.selectedDayId,
            dayCount = uiState.planDays.size,
            actions =
                MissionDaySheetActions(
                    onUpdate = { onChangeDay(day.id, it) },
                    onChooseRoute = { routeDayId = day.id },
                    onDetails = { detailsDayId = day.id },
                    onChangeArrival = {
                        sheetDayId = null
                        stageInitialRouteId = day.routeId
                        stageFocusDayId = day.id
                        showStagePlanner = true
                    },
                    onLoadWeather = { force -> onLoadDayWeather(day.id, force) },
                    onSetToday = {
                        sheetDayId = null
                        routeDay?.let(onSetToday)
                    },
                    onJourney = { timelineDayId = day.id },
                    onProfile = { profileDayId = day.id },
                    onRemove = { removeDayId = day.id },
                    onToggleDone = {
                        if (day.completed) {
                            onChangeDay(day.id) { it.toUpdate().copy(completed = false) }
                        } else {
                            doneDayId = day.id
                        }
                    },
                    onDismiss = { sheetDayId = null },
                ),
        )
    }
    if (showStagePlanner) {
        MissionStagePlanner(
            adventures = uiState.adventures,
            routes = routes,
            initialAdventureId = uiState.selectedAdventureId,
            initialRouteId = stageInitialRouteId,
            focusDayId = stageFocusDayId,
            onLoad = onLoadStageSource,
            onImport = onImportStageRoute,
            onApply = onApplyStages,
            onDismiss = { showStagePlanner = false },
            onApplied = {
                showStagePlanner = false
                showAdventures = false
            },
        )
    }
    uiState.planDays.firstOrNull { it.id == doneDayId }?.let { doneDay ->
        MissionDayDoneDialog(
            day = doneDay,
            range = uiState.arrivalRange(doneDay.id),
            onDismiss = { doneDayId = null },
            onConfirm = { arrival ->
                onChangeDay(doneDay.id) { it.completedAt(arrival) }
                doneDayId = null
            },
        )
    }
    duplicateAdventure?.let { original ->
        MissionDuplicateAdventureDialog(
            adventure = original,
            onDismiss = { duplicateAdventure = null },
            onDuplicate = { copy ->
                onDuplicateAdventure(original.id, copy)
                duplicateAdventure = null
                sheetDayId = null
            },
        )
    }
    deleteAdventure?.let { doomed ->
        MissionDeleteAdventureDialog(
            adventure = doomed,
            onDismiss = { deleteAdventure = null },
            onDelete = {
                onDeleteAdventure(doomed.id)
                deleteAdventure = null
                sheetDayId = null
                showAdventures = true
            },
        )
    }
    if (editAdventure) {
        MissionAdventureEditor(
            adventure = adventureToEdit,
            existingDays = if (adventureToEdit == null) 0 else uiState.planDays.size,
            onDismiss = { editAdventure = false },
            onSave = { update ->
                onSaveAdventure(adventureToEdit?.id, update)
                showAdventures = false
                editAdventure = false
            },
        )
    }
    routeDayId?.let { id ->
        MissionRoutePicker(
            routes = routes,
            onPick = {
                onAssignRoute(id, it)
                routeDayId = null
            },
            onImport = {
                importDayId = id
                routeDayId = null
                importLauncher.launch(arrayOf("*/*"))
            },
            onCreate = {
                routeDayId = null
                onCreateRoute(id)
            },
            onDismiss = { routeDayId = null },
        )
    }
    uiState.planDays.firstOrNull { it.id == detailsDayId }?.let { day ->
        MissionDayDetailsEditor(
            day = day,
            routeDay = uiState.days.firstOrNull { it.day.id == day.id },
            inheritedLocation = uiState.restLocations[day.id],
            onDismiss = { detailsDayId = null },
            onSave = {
                onUpdateDay(day.id, it)
                detailsDayId = null
            },
        )
    }
    uiState.days.firstOrNull { it.day.id == timelineDayId }?.let {
        MissionDayTimelineDialog(it) { timelineDayId = null }
    }
    uiState.days.firstOrNull { it.day.id == profileDayId }?.let {
        MissionDayPlanProfileDialog(
            it,
            uiState.weatherFor(it.day),
        ) { profileDayId = null }
    }
    removeDayId?.let { id ->
        AlertDialog(
            onDismissRequest = { removeDayId = null },
            title = { Text(stringResource(R.string.mission_plan_remove)) },
            text = { Text(stringResource(R.string.adventure_remove_day_message)) },
            confirmButton = {
                TextButton(onClick = {
                    onRemoveDay(id)
                    removeDayId = null
                    if (sheetDayId == id) sheetDayId = null
                }) { Text(stringResource(R.string.mission_plan_remove)) }
            },
            dismissButton = {
                TextButton(
                    onClick = { removeDayId = null },
                ) { Text(stringResource(R.string.common_action_cancel)) }
            },
        )
    }
}

@Composable
private fun MissionAdventure.adventureSchedule(): String =
    listOfNotNull(
        startDate?.missionPlanDateLabel(),
        endDate?.missionPlanDateLabel(),
        stringResource(R.string.adventure_people_count, people),
    ).joinToString(" · ")

@Composable
private fun MissionRoutePicker(
    routes: List<RouteLibraryRoute>,
    onPick: (String) -> Unit,
    onImport: () -> Unit,
    onCreate: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.adventure_choose_route)) },
        text = {
            Column {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onImport) { Text(stringResource(R.string.adventure_import_gpx)) }
                    OutlinedButton(onClick = onCreate) { Text(stringResource(R.string.adventure_create_route)) }
                }
                LazyColumn(Modifier.heightIn(max = 360.dp)) {
                    items(routes, key = RouteLibraryRoute::id) { route ->
                        TextButton(
                            onClick = { onPick(route.id) },
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text(route.displayName) }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_action_cancel)) } },
    )
}

@Composable
private fun MissionAdventureSummary(totals: MissionAdventureTotals) {
    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                MissionStatTile(stringResource(R.string.recap_distance), totals.distanceMeters.toMissionPlanDistance())
                MissionStatTile(stringResource(R.string.recap_ascent), "↑ ${totals.ascentMeters.roundToInt()} m")
                MissionStatTile(stringResource(R.string.recap_walking), totals.walkingSeconds.toMissionPlanDuration())
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                MissionStatTile(stringResource(R.string.recap_burn_per_person), totals.activityKcal.kcalOrDash())
                MissionStatTile(stringResource(R.string.recap_meals_to_pack), totals.packedMeals.toString())
                MissionStatTile(
                    stringResource(R.string.recap_nights_to_book),
                    totals.unbookedNights.toString(),
                    highlighted = totals.unbookedNights > 0,
                )
            }
            Text(
                stringResource(
                    R.string.recap_meal_breakdown,
                    totals.breakfasts,
                    totals.lunches,
                    totals.dinners,
                    totals.providedMeals,
                ),
                style = MaterialTheme.typography.bodySmall,
            )
            Text(
                stringResource(R.string.adventure_day_counts, totals.hikingDays, totals.restDays, totals.nights),
                style = MaterialTheme.typography.bodySmall,
            )
            MissionAdventureOutstanding(totals)
            Text(
                stringResource(R.string.recap_energy_hint),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun MissionRecapActions(
    uiState: MissionPlanUiState,
    onUpdateWeather: () -> Unit,
    planOnMap: Boolean,
    onPlanAcrossDays: () -> Unit,
) {
    val weather = uiState.weatherByDayId.values
    val loading = weather.any(MissionDayWeatherUiState::isLoading)
    val savedAt = weather.flatMap { it.samples }.mapNotNull { it.forecast?.fetchedAtEpochMillis }.maxOrNull()
    val canUpdate = uiState.planDays.any { it.hasForecastDate() }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onUpdateWeather, enabled = canUpdate && !loading, modifier = Modifier.weight(1f)) {
                if (loading) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Default.CloudDownload, contentDescription = null)
                }
                Text(stringResource(R.string.recap_update_weather), Modifier.padding(start = 8.dp))
            }
            OutlinedButton(onClick = onPlanAcrossDays, modifier = Modifier.weight(1f)) {
                Icon(Icons.Default.Map, contentDescription = null)
                Text(
                    stringResource(if (planOnMap) R.string.recap_plan_on_map else R.string.stage_plan_across_days),
                    Modifier.padding(start = 8.dp),
                )
            }
        }
        Text(
            savedAt?.let { stringResource(R.string.recap_weather_saved, it.toMissionWeatherUpdatedText()) }
                ?: stringResource(R.string.recap_weather_not_loaded),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun MissionAdventureOutstanding(totals: MissionAdventureTotals) {
    if (totals.missingRoutes > 0) {
        Text(
            stringResource(
                R.string.adventure_incomplete_distance,
                totals.missingRoutes,
            ),
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodySmall,
        )
    }
    if (totals.unbookedNights > 0) {
        Text(
            stringResource(
                R.string.adventure_nights_to_book,
                totals.unbookedNights,
            ),
            style = MaterialTheme.typography.bodySmall,
        )
    }
    if (totals.unplannedItems > 0) {
        Text(
            stringResource(
                R.string.adventure_unplanned_items,
                totals.unplannedItems,
            ),
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

/** Shared by the list layout and the drag maths, so a dragged row moves by whole row pitches. */
private val RECAP_ROW_SPACING = 8.dp
