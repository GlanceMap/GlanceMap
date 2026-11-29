@file:Suppress("FunctionNaming")

package com.glancemap.glancemapcompanionapp.routes

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.library.PhoneLibraryItem
import com.glancemap.glancemapcompanionapp.library.libraryItemSummary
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
    onChangeDay: (String, (MissionPlanDay) -> MissionPlanDayUpdate) -> Unit,
    onMoveDay: (String, Int) -> Unit,
    onRemoveDay: (String) -> Unit,
    onLoadDayWeather: (String, Boolean) -> Unit,
    onRetry: () -> Unit,
    /** Uses one library GPX for every hiking day of the open adventure; the host then shows it on the map. */
    onPlanAdventureRoute: (String) -> Unit = {},
    onImportAdventureRoute: (Uri) -> Unit = {},
    /** A GPX chosen elsewhere (the map's route tools) that is waiting for its adventure. */
    pendingRouteId: String? = null,
    onPendingRouteConsumed: () -> Unit = {},
    onLoadAllWeather: () -> Unit = {},
    onDuplicateAdventure: (String, MissionAdventureDuplicate) -> Unit = { _, _ -> },
    onDeleteAdventure: (String) -> Unit = {},
    onDeleteAdventures: (Set<String>) -> Unit = {},
    /** Prepares the plan text and day GPX files of these adventures for the share sheet. */
    onShareAdventures: (Set<String>, (MissionAdventureShare?) -> Unit) -> Unit = { _, _ -> },
    /** Opens the map's route builder for a new GPX that the open adventure then uses for every hiking day. */
    onCreateAdventureRoute: (() -> Unit)? = null,
    /** Whether the adventure list was on screen when the user last left; null before the first visit. */
    showAdventureList: Boolean? = null,
    onShowAdventureListChange: (Boolean) -> Unit = {},
    /** Opens the adventure as the map's Mission tab, on a given day when one is named. */
    onOpenOnMap: ((MissionAdventure, String?) -> Unit)? = null,
    /** Opens one day in the map's Hike panel. */
    onOpenDayHike: (MissionPlanDayUi) -> Unit = {},
    /** Ticks a day as done on the map, where the hiker can point at their real stop. */
    onMarkDayDone: ((String) -> Unit)? = null,
    /** Inserts a day off before a hiking day, moving the stages back; the callback gets the new day's id. */
    onInsertDayOff: (String, (String) -> Unit) -> Unit = { _, _ -> },
    /** Leaves Mission Plan straight for the map, with the side menu closed. */
    onClose: (() -> Unit)? = null,
) {
    var showAdventures by rememberSaveable {
        mutableStateOf(showAdventureList ?: (uiState.selectedAdventureId == null))
    }
    // The host keeps it, so coming back to Mission Plan reopens the list or the adventure the user left.
    LaunchedEffect(showAdventures) { onShowAdventureListChange(showAdventures) }
    var sheetDayId by rememberSaveable(uiState.selectedAdventureId) { mutableStateOf<String?>(null) }
    val dragState = rememberMissionDayDragState()
    val rowSpacingPx = with(LocalDensity.current) { RECAP_ROW_SPACING.roundToPx() }
    var editAdventure by remember { mutableStateOf(false) }
    var duplicateAdventure by remember { mutableStateOf<MissionAdventure?>(null) }
    var deleteAdventure by remember { mutableStateOf<MissionAdventure?>(null) }
    var selectedAdventures by remember { mutableStateOf<Set<String>?>(null) }
    var deleteAdventures by remember { mutableStateOf<Set<String>?>(null) }
    val context = LocalContext.current
    val shareAdventures: (Set<String>) -> Unit = { ids ->
        onShareAdventures(ids) { share ->
            if (share == null) {
                Toast.makeText(context, R.string.adventure_share_failed, Toast.LENGTH_SHORT).show()
            } else {
                context.startActivity(missionAdventureShareIntent(context, share))
            }
        }
    }
    var doneDayId by rememberSaveable { mutableStateOf<String?>(null) }
    var adventureToEdit by remember { mutableStateOf<MissionAdventure?>(null) }
    var routeDayId by rememberSaveable { mutableStateOf<String?>(null) }
    var importDayId by rememberSaveable { mutableStateOf<String?>(null) }
    var detailsDayId by rememberSaveable { mutableStateOf<String?>(null) }
    var removeDayId by rememberSaveable { mutableStateOf<String?>(null) }
    var showTripLonger by rememberSaveable { mutableStateOf(false) }
    var pickAdventureRoute by rememberSaveable { mutableStateOf(false) }
    var confirmReplaceRoutes by rememberSaveable { mutableStateOf(false) }
    val adventureImportLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) onImportAdventureRoute(uri)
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
    BackHandler(enabled = listVisible && selectedAdventures != null) { selectedAdventures = null }
    // Ticks of adventures that were deleted meanwhile are dropped.
    LaunchedEffect(uiState.adventures) {
        val ids = uiState.adventures.map(MissionAdventure::id).toSet()
        selectedAdventures = selectedAdventures?.intersect(ids)?.takeIf { it.isNotEmpty() }
    }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val selecting = selectedAdventures.takeIf { listVisible }
        if (selecting != null) {
            MissionAdventureSelectionBar(
                selected = selecting,
                onClose = { selectedAdventures = null },
                onShare = { shareAdventures(selecting) },
                onDelete = { deleteAdventures = selecting },
            )
        } else {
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
                Column(Modifier.weight(1f)) {
                    Text(
                        if (listVisible) stringResource(R.string.adventure_list) else requireNotNull(adventure).name,
                        style = MaterialTheme.typography.titleLarge,
                    )
                    if (!listVisible) {
                        Text(
                            requireNotNull(adventure).adventureSchedule(uiState.planDays.size),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (!listVisible) {
                    MissionAdventureMenu(
                        onEdit = {
                            adventureToEdit = adventure
                            editAdventure = true
                        },
                        onLoadRoute = {
                            if (uiState.planDays.any { it.routeId != null }) {
                                confirmReplaceRoutes = true
                            } else {
                                pickAdventureRoute = true
                            }
                        },
                        onDuplicate = { duplicateAdventure = adventure },
                        onDelete = { deleteAdventure = adventure },
                    )
                }
                onClose?.let { close ->
                    IconButton(onClick = close, modifier = Modifier.testTag("mission-plan-close")) {
                        Icon(Icons.Default.Close, stringResource(R.string.common_action_close))
                    }
                }
            }
        }
        uiState.message?.let { message ->
            Text(message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            TextButton(onClick = onRetry) { Text(stringResource(R.string.mission_plan_try_again)) }
        }
        if (uiState.isLoading) {
            CircularProgressIndicator()
        } else if (listVisible) {
            MissionAdventureList(
                uiState = uiState,
                pendingRouteWaiting = pendingRouteId != null,
                selection = MissionAdventureSelection(selectedAdventures) { selectedAdventures = it },
                actions =
                    MissionAdventureListActions(
                        onOpen = { item ->
                            onSelectAdventure(item.id)
                            showAdventures = false
                        },
                        onOpenOnMap = onOpenOnMap?.let { open -> { item -> open(item, null) } },
                        onEdit = { item ->
                            adventureToEdit = item
                            editAdventure = true
                        },
                        onDuplicate = { item -> duplicateAdventure = item },
                        onShare = shareAdventures,
                        onDelete = { item -> deleteAdventure = item },
                    ),
                onNew = {
                    adventureToEdit = null
                    editAdventure = true
                },
            )
        } else {
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(RECAP_ROW_SPACING)) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        val totals = uiState.adventureTotals()
                        // First row so it sits right under the title; it disappears once a route is set.
                        if (totals.hikingDays > 0 && uiState.planDays.none { it.routeId != null }) {
                            MissionLoadRouteCard(
                                totals.hikingDays,
                                onCreate = onCreateAdventureRoute,
                                onChooseFromLibrary = { pickAdventureRoute = true },
                                onImportFromStorage = { adventureImportLauncher.launch(arrayOf("*/*")) },
                            )
                        }
                        requireNotNull(adventure).notes?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                        MissionRecapActions(
                            uiState = uiState,
                            onUpdateWeather = onLoadAllWeather,
                            onPlanOnMap = onOpenOnMap?.let { open -> { open(adventure, null) } },
                        )
                        MissionAdventureSummary(totals)
                        MissionTripProgressLine(uiState)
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
            page =
                MissionDaySheetPage(
                    day = day,
                    routeDay = routeDay,
                    weather = uiState.weatherFor(day),
                    weatherLocation = uiState.restLocations[day.id],
                    selected = day.id == uiState.selectedDayId,
                ),
            people = adventure.people,
            restDayKcal = uiState.restDayKcal,
            dayCount = uiState.planDays.size,
            actions =
                MissionDaySheetActions(
                    onUpdate = { onChangeDay(day.id, it) },
                    onChooseRoute = { routeDayId = day.id },
                    onDetails = { detailsDayId = day.id },
                    onChangeArrival = {
                        sheetDayId = null
                        onOpenOnMap?.invoke(adventure, day.id)
                    },
                    onLoadWeather = { force -> onLoadDayWeather(day.id, force) },
                    onSetToday = {
                        sheetDayId = null
                        routeDay?.let(onSetToday)
                    },
                    onOpenHike = {
                        sheetDayId = null
                        routeDay?.let(onOpenDayHike)
                    },
                    onRemove = { removeDayId = day.id },
                    onToggleDone = {
                        when {
                            day.completed -> onChangeDay(day.id) { it.toUpdate().copy(completed = false) }
                            onMarkDayDone != null -> {
                                sheetDayId = null
                                onMarkDayDone(day.id)
                            }
                            else -> doneDayId = day.id
                        }
                    },
                    onDismiss = { sheetDayId = null },
                    onPreviousDay =
                        uiState.planDays.getOrNull(sheetIndex - 1)?.let { previous -> { sheetDayId = previous.id } },
                    onNextDay = uiState.planDays.getOrNull(sheetIndex + 1)?.let { next -> { sheetDayId = next.id } },
                    onMakeDayOff = {
                        onInsertDayOff(day.id) { restDayId ->
                            sheetDayId = restDayId
                            showTripLonger = true
                        }
                    },
                ),
        )
    }
    val routeWaiting = routes.firstOrNull { it.id == pendingRouteId }
    LaunchedEffect(pendingRouteId, routes) {
        if (pendingRouteId != null && routes.isNotEmpty() && routeWaiting == null) onPendingRouteConsumed()
    }
    val routeToConfirm = routeWaiting?.takeUnless { listVisible || editAdventure }
    if (routeToConfirm != null && adventure != null) {
        MissionUseRouteDialog(
            message =
                stringResource(
                    if (uiState.planDays.any { it.routeId != null }) {
                        R.string.adventure_use_route_replace
                    } else {
                        R.string.adventure_use_route
                    },
                    routeWaiting.displayName,
                    adventure.name,
                ),
            onDismiss = onPendingRouteConsumed,
            onConfirm = {
                onPendingRouteConsumed()
                onPlanAdventureRoute(routeWaiting.id)
            },
        )
    }
    if (confirmReplaceRoutes) {
        MissionUseRouteDialog(
            message = stringResource(R.string.adventure_load_route_replace),
            onDismiss = { confirmReplaceRoutes = false },
            onConfirm = {
                confirmReplaceRoutes = false
                pickAdventureRoute = true
            },
        )
    }
    if (pickAdventureRoute && adventure != null) {
        MissionRoutePicker(
            title = stringResource(R.string.adventure_load_route),
            routes = routes,
            onPick = {
                pickAdventureRoute = false
                onPlanAdventureRoute(it)
            },
            onImport = {
                pickAdventureRoute = false
                adventureImportLauncher.launch(arrayOf("*/*"))
            },
            onCreate = null,
            onDismiss = { pickAdventureRoute = false },
        )
    }
    uiState.planDays.firstOrNull { it.id == doneDayId }?.let { doneDay ->
        MissionDayDoneDialog(
            day = doneDay,
            range = null,
            arrival = MissionDayDoneArrival(),
            actions = MissionDayDoneActions(),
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
    deleteAdventures?.let { doomed ->
        MissionDeleteAdventuresDialog(
            count = doomed.size,
            onDismiss = { deleteAdventures = null },
            onDelete = {
                onDeleteAdventures(doomed)
                deleteAdventures = null
                selectedAdventures = null
                sheetDayId = null
                showAdventures = true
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
            title = stringResource(R.string.adventure_choose_route),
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
            onSave = { edit ->
                onChangeDay(day.id, edit)
                detailsDayId = null
            },
        )
    }
    if (showTripLonger) {
        AlertDialog(
            onDismissRequest = { showTripLonger = false },
            title = { Text(stringResource(R.string.adventure_day_off_added_title)) },
            text = { Text(stringResource(R.string.adventure_day_off_added_message)) },
            confirmButton = {
                TextButton(onClick = { showTripLonger = false }) { Text(stringResource(R.string.common_action_ok)) }
            },
        )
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

/** One line under the title: "27 Nov – 4 Dec · 8 days · 1 hiker". */
@Composable
private fun MissionAdventure.adventureSchedule(dayCount: Int): String =
    listOfNotNull(
        listOfNotNull(startDate?.missionPlanDateLabel(), endDate?.missionPlanDateLabel())
            .joinToString(" – ")
            .takeIf(String::isNotEmpty),
        pluralStringResource(R.plurals.adventure_day_count, dayCount, dayCount),
        pluralStringResource(R.plurals.adventure_hiker_count, people, people),
    ).joinToString(" · ")

@Suppress("LongParameterList") // One picker serves a single day and the whole adventure.
@Composable
private fun MissionRoutePicker(
    title: String,
    routes: List<RouteLibraryRoute>,
    onPick: (String) -> Unit,
    onImport: () -> Unit,
    onCreate: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onImport, modifier = Modifier.testTag("mission-import-gpx")) {
                        Text(stringResource(R.string.adventure_import_gpx))
                    }
                    onCreate?.let { create ->
                        OutlinedButton(onClick = create) { Text(stringResource(R.string.adventure_create_route)) }
                    }
                }
                if (routes.isNotEmpty()) {
                    Text(
                        stringResource(R.string.adventure_library_routes),
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
                LazyColumn(Modifier.heightIn(max = 360.dp)) {
                    items(routes, key = RouteLibraryRoute::id) { route ->
                        MissionRoutePickerRow(route) { onPick(route.id) }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_action_cancel)) } },
    )
}

/** The first thing a new adventure needs: its GPX, drawn on the map or loaded, split across the hiking days. */
@Composable
private fun MissionLoadRouteCard(
    hikingDays: Int,
    onCreate: (() -> Unit)?,
    onChooseFromLibrary: () -> Unit,
    onImportFromStorage: () -> Unit,
) {
    var loadMenuOpen by remember { mutableStateOf(false) }
    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.adventure_load_route_title), style = MaterialTheme.typography.titleMedium)
            Text(
                pluralStringResource(R.plurals.adventure_load_route_message, hikingDays, hikingDays),
                style = MaterialTheme.typography.bodySmall,
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                onCreate?.let { create ->
                    OutlinedButton(onClick = create, modifier = Modifier.weight(1f).testTag("adventure-create-gpx")) {
                        Icon(Icons.Default.Edit, contentDescription = null)
                        Text(stringResource(R.string.adventure_create_gpx), Modifier.padding(start = 8.dp))
                    }
                }
                // Same two sources as the Hike tab's import menu: the Library or a file from phone storage.
                Box(Modifier.weight(1f)) {
                    Button(
                        onClick = { loadMenuOpen = true },
                        modifier = Modifier.fillMaxWidth().testTag("adventure-load-gpx"),
                    ) {
                        Icon(Icons.Default.Route, contentDescription = null)
                        Text(stringResource(R.string.adventure_load_route), Modifier.padding(start = 8.dp))
                    }
                    DropdownMenu(expanded = loadMenuOpen, onDismissRequest = { loadMenuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.library_choose_gpx)) },
                            leadingIcon = { Icon(Icons.Default.Route, contentDescription = null) },
                            onClick = {
                                loadMenuOpen = false
                                onChooseFromLibrary()
                            },
                            modifier = Modifier.testTag("adventure-load-gpx-library"),
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.library_import_from_storage)) },
                            leadingIcon = { Icon(Icons.Default.UploadFile, contentDescription = null) },
                            onClick = {
                                loadMenuOpen = false
                                onImportFromStorage()
                            },
                            modifier = Modifier.testTag("adventure-load-gpx-storage"),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MissionUseRouteDialog(
    message: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.adventure_load_route)) },
        text = { Text(message) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(stringResource(R.string.common_action_continue)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_action_cancel)) } },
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
                MissionStatTile(
                    stringResource(R.string.day_sheet_up_down),
                    "↑${totals.ascentMeters.roundToInt()} ↓${totals.descentMeters.roundToInt()} m",
                )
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
    onPlanOnMap: (() -> Unit)?,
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
            onPlanOnMap?.let { plan ->
                OutlinedButton(onClick = plan, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.Map, contentDescription = null)
                    Text(stringResource(R.string.recap_plan_on_map), Modifier.padding(start = 8.dp))
                }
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

/** Name, then the same distance, climb, descent and time line as the route's Library row. */
@Composable
private fun MissionRoutePickerRow(
    route: RouteLibraryRoute,
    onPick: () -> Unit,
) {
    val item = PhoneLibraryItem.Gpx(route)
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onPick)
            .padding(vertical = 8.dp)
            .testTag("mission-route-${route.id}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            if (route.isRecording) Icons.Default.Timeline else Icons.Default.Route,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
        )
        Column(Modifier.weight(1f)) {
            Text(
                route.displayName,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                libraryItemSummary(item),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
