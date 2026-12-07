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

@Suppress(
    "LongMethod",
    "LongParameterList",
    "CyclomaticComplexMethod",
) // This screen wires the trip list, day editor, and existing route dialogs.
@Composable
internal fun TripPlanScreen(
    uiState: TripPlanUiState,
    gpxLibrary: TripGpxLibrary,
    onBack: () -> Unit,
    onSaveTrip: (String?, TripUpdate) -> Unit,
    onSelectTrip: (String) -> Unit,
    onAddBlankDay: (Boolean) -> Unit,
    onAssignRoute: (String, TripRouteSource) -> Unit,
    onImportRoute: (String, Uri) -> Unit,
    onCreateRoute: (String) -> Unit,
    onSetToday: (TripPlanDayUi) -> Unit,
    onChangeDay: (String, (TripPlanDay) -> TripPlanDayUpdate) -> Unit,
    onMoveDay: (String, Int) -> Unit,
    onRemoveDay: (String) -> Unit,
    onLoadDayWeather: (String, Boolean) -> Unit,
    onRetry: () -> Unit,
    /** Uses one library GPX for every hiking day of the open trip; the host then shows it on the map. */
    onPlanTripRoute: (TripRouteSource) -> Unit = {},
    onImportTripRoute: (Uri) -> Unit = {},
    /** A GPX chosen elsewhere (the map's route tools) that is waiting for its trip. */
    pendingRouteId: String? = null,
    onPendingRouteConsumed: () -> Unit = {},
    onLoadAllWeather: () -> Unit = {},
    onDuplicateTrip: (String, TripDuplicate) -> Unit = { _, _ -> },
    onDeleteTrip: (String) -> Unit = {},
    onDeleteTrips: (Set<String>) -> Unit = {},
    /** Prepares the plan text and day GPX files of these trips for the share sheet. */
    onShareTrips: (Set<String>, (TripShare?) -> Unit) -> Unit = { _, _ -> },
    /** Opens the map's route builder for a new GPX that the open trip then uses for every hiking day. */
    onCreateTripRoute: (() -> Unit)? = null,
    /** Whether the trip list was on screen when the user last left; null before the first visit. */
    showTripList: Boolean? = null,
    onShowTripListChange: (Boolean) -> Unit = {},
    /** Opens the trip as the map's Trip tab, on a given day when one is named. */
    onOpenOnMap: ((Trip, String?) -> Unit)? = null,
    /** Opens one day in the map's Hike panel. */
    onOpenDayHike: (TripPlanDayUi) -> Unit = {},
    /** Ticks a day as done on the map, where the hiker can point at their real stop. */
    onMarkDayDone: ((String) -> Unit)? = null,
    /** Inserts a day off before a hiking day, moving the stages back; the callback gets the new day's id. */
    onInsertDayOff: (String, (String) -> Unit) -> Unit = { _, _ -> },
    /** Creates a new trip and splits the GPX loaded in its popup across its days. */
    onCreateTripWithRoute: (TripUpdate, String) -> Unit = { _, _ -> },
    /** Saves a GPX file into the Library from the New trip popup; the callback gets its route or null. */
    onImportGpx: (TripRouteSource, (RouteLibraryRoute?) -> Unit) -> Unit = { _, done -> done(null) },
    /** Leaves Trip Plan straight for the map, with the side menu closed. */
    onClose: (() -> Unit)? = null,
) {
    val routes = gpxLibrary.routes
    var showTrips by rememberSaveable {
        mutableStateOf(showTripList ?: (uiState.selectedTripId == null))
    }
    // The host keeps it, so coming back to Trip Plan reopens the list or the trip the user left.
    LaunchedEffect(showTrips) { onShowTripListChange(showTrips) }
    var sheetDayId by rememberSaveable(uiState.selectedTripId) { mutableStateOf<String?>(null) }
    val dragState = rememberTripDayDragState()
    val rowSpacingPx = with(LocalDensity.current) { RECAP_ROW_SPACING.roundToPx() }
    var editTrip by remember { mutableStateOf(false) }
    var duplicateTrip by remember { mutableStateOf<Trip?>(null) }
    var deleteTrip by remember { mutableStateOf<Trip?>(null) }
    var selectedTrips by remember { mutableStateOf<Set<String>?>(null) }
    var deleteTrips by remember { mutableStateOf<Set<String>?>(null) }
    val context = LocalContext.current
    val shareTrips: (Set<String>) -> Unit = { ids ->
        onShareTrips(ids) { share ->
            if (share == null) {
                Toast.makeText(context, R.string.trip_share_failed, Toast.LENGTH_SHORT).show()
            } else {
                context.startActivity(tripShareIntent(context, share))
            }
        }
    }
    var doneDayId by rememberSaveable { mutableStateOf<String?>(null) }
    var tripToEdit by remember { mutableStateOf<Trip?>(null) }
    var routeDayId by rememberSaveable { mutableStateOf<String?>(null) }
    var importDayId by rememberSaveable { mutableStateOf<String?>(null) }
    var detailsDayId by rememberSaveable { mutableStateOf<String?>(null) }
    var removeDayId by rememberSaveable { mutableStateOf<String?>(null) }
    var showTripLonger by rememberSaveable { mutableStateOf(false) }
    var pickTripRoute by rememberSaveable { mutableStateOf(false) }
    var confirmReplaceRoutes by rememberSaveable { mutableStateOf(false) }
    val tripImportLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) onImportTripRoute(uri)
        }
    val importLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            val dayId = importDayId
            importDayId = null
            if (uri != null && dayId != null) onImportRoute(dayId, uri)
        }
    val trip = uiState.selectedTrip
    val listVisible = showTrips || trip == null
    BackHandler(enabled = !listVisible && !editTrip) { showTrips = true }
    BackHandler(enabled = listVisible && selectedTrips != null) { selectedTrips = null }
    // Ticks of trips that were deleted meanwhile are dropped.
    LaunchedEffect(uiState.trips) {
        val ids = uiState.trips.map(Trip::id).toSet()
        selectedTrips = selectedTrips?.intersect(ids)?.takeIf { it.isNotEmpty() }
    }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val selecting = selectedTrips.takeIf { listVisible }
        if (selecting != null) {
            TripSelectionBar(
                selected = selecting,
                onClose = { selectedTrips = null },
                onShare = { shareTrips(selecting) },
                onDelete = { deleteTrips = selecting },
            )
        } else {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilledTonalIconButton(onClick = { if (listVisible) onBack() else showTrips = true }) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        stringResource(R.string.common_back_to_home_content_description),
                    )
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        if (listVisible) stringResource(R.string.trip_list) else requireNotNull(trip).name,
                        style = MaterialTheme.typography.titleLarge,
                    )
                    if (!listVisible) {
                        Text(
                            requireNotNull(trip).tripSchedule(uiState.planDays.size),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (!listVisible) {
                    TripMenu(
                        onEdit = {
                            tripToEdit = trip
                            editTrip = true
                        },
                        onLoadRoute = {
                            if (uiState.planDays.any { it.routeId != null }) {
                                confirmReplaceRoutes = true
                            } else {
                                pickTripRoute = true
                            }
                        },
                        onDuplicate = { duplicateTrip = trip },
                        onDelete = { deleteTrip = trip },
                    )
                }
                onClose?.let { close ->
                    IconButton(onClick = close, modifier = Modifier.testTag("trip-plan-close")) {
                        Icon(Icons.Default.Close, stringResource(R.string.common_action_close))
                    }
                }
            }
        }
        uiState.message?.let { message ->
            Text(message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            TextButton(onClick = onRetry) { Text(stringResource(R.string.trip_plan_try_again)) }
        }
        if (uiState.isLoading) {
            CircularProgressIndicator()
        } else if (listVisible) {
            TripList(
                uiState = uiState,
                pendingRouteWaiting = pendingRouteId != null,
                selection = TripSelection(selectedTrips) { selectedTrips = it },
                actions =
                    TripListActions(
                        onOpen = { item ->
                            onSelectTrip(item.id)
                            showTrips = false
                        },
                        onOpenOnMap = onOpenOnMap?.let { open -> { item -> open(item, null) } },
                        onEdit = { item ->
                            tripToEdit = item
                            editTrip = true
                        },
                        onDuplicate = { item -> duplicateTrip = item },
                        onShare = shareTrips,
                        onDelete = { item -> deleteTrip = item },
                    ),
                onNew = {
                    tripToEdit = null
                    editTrip = true
                },
            )
        } else {
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(RECAP_ROW_SPACING)) {
                item {
                    Column(Modifier.padding(bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        val totals = uiState.tripTotals()
                        // First row so it sits right under the title; it disappears once a route is set.
                        if (totals.hikingDays > 0 && uiState.planDays.none { it.routeId != null }) {
                            TripLoadRouteCard(
                                totals.hikingDays,
                                onCreate = onCreateTripRoute,
                                onChooseFromLibrary = { pickTripRoute = true },
                                onImportFromStorage = { tripImportLauncher.launch(arrayOf("*/*")) },
                            )
                        }
                        requireNotNull(trip).notes?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                        TripRecapActions(
                            uiState = uiState,
                            onUpdateWeather = onLoadAllWeather,
                            onPlanOnMap = onOpenOnMap?.let { open -> { open(trip, null) } },
                        )
                        TripSummary(totals)
                        TripOverviewProgressLine(uiState)
                    }
                }
                items(uiState.planDays, key = TripPlanDay::id) { day ->
                    TripDayDragRow(day, uiState.planDays, dragState, rowSpacingPx, onMoveDay) { displayed, lifted ->
                        TripDayRow(
                            day = displayed,
                            routeDay = uiState.days.firstOrNull { it.day.id == day.id },
                            weather = uiState.weatherFor(day),
                            weatherLocation = uiState.restLocations[day.id],
                            restDayKcal = uiState.restDayKcal,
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
                        ) { Text(stringResource(R.string.trip_add_hike)) }
                        TextButton(
                            onClick = { onAddBlankDay(true) },
                        ) { Text(stringResource(R.string.trip_add_rest)) }
                    }
                }
            }
        }
    }
    val sheetIndex = uiState.planDays.indexOfFirst { it.id == sheetDayId }
    if (sheetIndex >= 0 && trip != null && !listVisible) {
        val day = uiState.planDays[sheetIndex]
        val routeDay = uiState.days.firstOrNull { it.day.id == day.id }
        TripDaySheet(
            page =
                TripDaySheetPage(
                    day = day,
                    routeDay = routeDay,
                    weather = uiState.weatherFor(day),
                    weatherLocation = uiState.restLocations[day.id],
                    selected = day.id == uiState.selectedDayId,
                ),
            people = trip.people,
            restDayKcal = uiState.restDayKcal,
            dayCount = uiState.planDays.size,
            actions =
                TripDaySheetActions(
                    onUpdate = { onChangeDay(day.id, it) },
                    onChooseRoute = { routeDayId = day.id },
                    onDetails = { detailsDayId = day.id },
                    onChangeArrival = {
                        sheetDayId = null
                        onOpenOnMap?.invoke(trip, day.id)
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
    val routeToConfirm = routeWaiting?.takeUnless { listVisible || editTrip }
    if (routeToConfirm != null && trip != null) {
        TripUseRouteDialog(
            message =
                stringResource(
                    if (uiState.planDays.any { it.routeId != null }) {
                        R.string.trip_use_route_replace
                    } else {
                        R.string.trip_use_route
                    },
                    routeWaiting.displayName,
                    trip.name,
                ),
            onDismiss = onPendingRouteConsumed,
            onConfirm = {
                onPendingRouteConsumed()
                onPlanTripRoute(TripRouteSource.Library(routeWaiting.id))
            },
        )
    }
    if (confirmReplaceRoutes) {
        TripUseRouteDialog(
            message = stringResource(R.string.trip_load_route_replace),
            onDismiss = { confirmReplaceRoutes = false },
            onConfirm = {
                confirmReplaceRoutes = false
                pickTripRoute = true
            },
        )
    }
    if (pickTripRoute && trip != null) {
        TripRoutePicker(
            title = stringResource(R.string.trip_load_route),
            choices = gpxLibrary.choices,
            onPick = { item ->
                pickTripRoute = false
                item.tripRouteSource()?.let(onPlanTripRoute)
            },
            onImport = {
                pickTripRoute = false
                tripImportLauncher.launch(arrayOf("*/*"))
            },
            onCreate = null,
            onDismiss = { pickTripRoute = false },
        )
    }
    uiState.planDays.firstOrNull { it.id == doneDayId }?.let { doneDay ->
        TripDayDoneDialog(
            day = doneDay,
            range = null,
            arrival = TripDayDoneArrival(),
            actions = TripDayDoneActions(),
            onDismiss = { doneDayId = null },
            onConfirm = { arrival ->
                onChangeDay(doneDay.id) { it.completedAt(arrival) }
                doneDayId = null
            },
        )
    }
    duplicateTrip?.let { original ->
        TripDuplicateTripDialog(
            trip = original,
            onDismiss = { duplicateTrip = null },
            onDuplicate = { copy ->
                onDuplicateTrip(original.id, copy)
                duplicateTrip = null
                sheetDayId = null
            },
        )
    }
    deleteTrips?.let { doomed ->
        TripDeleteTripsDialog(
            count = doomed.size,
            tripIds = doomed,
            onDismiss = { deleteTrips = null },
            onDelete = {
                onDeleteTrips(doomed)
                deleteTrips = null
                selectedTrips = null
                sheetDayId = null
                showTrips = true
            },
        )
    }
    deleteTrip?.let { doomed ->
        TripDeleteTripDialog(
            trip = doomed,
            onDismiss = { deleteTrip = null },
            onDelete = {
                onDeleteTrip(doomed.id)
                deleteTrip = null
                sheetDayId = null
                showTrips = true
            },
        )
    }
    if (editTrip) {
        TripEditor(
            trip = tripToEdit,
            existingDays = if (tripToEdit == null) 0 else uiState.planDays.size,
            onDismiss = { editTrip = false },
            onSave = { update, routeId ->
                val editing = tripToEdit
                if (editing == null && routeId != null) {
                    onCreateTripWithRoute(update, routeId)
                } else {
                    onSaveTrip(editing?.id, update)
                }
                showTrips = false
                editTrip = false
            },
            gpxPick = TripGpxPick(gpxLibrary.choices, onImportGpx).takeIf { tripToEdit == null },
        )
    }
    routeDayId?.let { id ->
        TripRoutePicker(
            title = stringResource(R.string.trip_choose_route),
            choices = gpxLibrary.choices,
            onPick = { item ->
                item.tripRouteSource()?.let { onAssignRoute(id, it) }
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
        TripDayDetailsEditor(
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
            title = { Text(stringResource(R.string.trip_day_off_added_title)) },
            text = { Text(stringResource(R.string.trip_day_off_added_message)) },
            confirmButton = {
                TextButton(onClick = { showTripLonger = false }) { Text(stringResource(R.string.common_action_ok)) }
            },
        )
    }
    removeDayId?.let { id ->
        AlertDialog(
            onDismissRequest = { removeDayId = null },
            title = { Text(stringResource(R.string.trip_plan_remove)) },
            text = { Text(stringResource(R.string.trip_remove_day_message)) },
            confirmButton = {
                TextButton(onClick = {
                    onRemoveDay(id)
                    removeDayId = null
                    if (sheetDayId == id) sheetDayId = null
                }) { Text(stringResource(R.string.trip_plan_remove)) }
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
private fun Trip.tripSchedule(dayCount: Int): String =
    listOfNotNull(
        listOfNotNull(startDate?.tripPlanDateLabel(), endDate?.tripPlanDateLabel())
            .joinToString(" – ")
            .takeIf(String::isNotEmpty),
        pluralStringResource(R.plurals.trip_day_count, dayCount, dayCount),
        pluralStringResource(R.plurals.trip_hiker_count, people, people),
    ).joinToString(" · ")

@Suppress("LongParameterList") // One picker serves a single day and the whole trip.
@Composable
internal fun TripRoutePicker(
    title: String,
    choices: List<PhoneLibraryItem>,
    onPick: (PhoneLibraryItem) -> Unit,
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
                    Button(onClick = onImport, modifier = Modifier.testTag("trip-import-gpx")) {
                        Text(stringResource(R.string.trip_import_gpx))
                    }
                    onCreate?.let { create ->
                        OutlinedButton(onClick = create) { Text(stringResource(R.string.trip_create_route)) }
                    }
                }
                if (choices.isNotEmpty()) {
                    Text(
                        stringResource(R.string.trip_library_routes),
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
                LazyColumn(Modifier.heightIn(max = 360.dp)) {
                    items(choices, key = PhoneLibraryItem::key) { item ->
                        TripRoutePickerRow(item) { onPick(item) }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_action_cancel)) } },
    )
}

/** The first thing a new trip needs: its GPX, drawn on the map or loaded, split across the hiking days. */
@Composable
private fun TripLoadRouteCard(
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
            Text(stringResource(R.string.trip_load_route_title), style = MaterialTheme.typography.titleMedium)
            Text(
                pluralStringResource(R.plurals.trip_load_route_message, hikingDays, hikingDays),
                style = MaterialTheme.typography.bodySmall,
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                onCreate?.let { create ->
                    OutlinedButton(onClick = create, modifier = Modifier.weight(1f).testTag("trip-create-gpx")) {
                        Icon(Icons.Default.Edit, contentDescription = null)
                        Text(stringResource(R.string.trip_create_gpx), Modifier.padding(start = 8.dp))
                    }
                }
                // Same two sources as the Hike tab's import menu: the Library or a file from phone storage.
                Box(Modifier.weight(1f)) {
                    Button(
                        onClick = { loadMenuOpen = true },
                        modifier = Modifier.fillMaxWidth().testTag("trip-load-gpx"),
                    ) {
                        Icon(Icons.Default.Route, contentDescription = null)
                        Text(stringResource(R.string.trip_load_route), Modifier.padding(start = 8.dp))
                    }
                    DropdownMenu(expanded = loadMenuOpen, onDismissRequest = { loadMenuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.library_choose_gpx)) },
                            leadingIcon = { Icon(Icons.Default.Route, contentDescription = null) },
                            onClick = {
                                loadMenuOpen = false
                                onChooseFromLibrary()
                            },
                            modifier = Modifier.testTag("trip-load-gpx-library"),
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.library_import_from_storage)) },
                            leadingIcon = { Icon(Icons.Default.UploadFile, contentDescription = null) },
                            onClick = {
                                loadMenuOpen = false
                                onImportFromStorage()
                            },
                            modifier = Modifier.testTag("trip-load-gpx-storage"),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TripUseRouteDialog(
    message: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.trip_load_route)) },
        text = { Text(message) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(stringResource(R.string.common_action_continue)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_action_cancel)) } },
    )
}

@Composable
private fun TripRecapActions(
    uiState: TripPlanUiState,
    onUpdateWeather: () -> Unit,
    onPlanOnMap: (() -> Unit)?,
) {
    val weather = uiState.weatherByDayId.values
    val loading = weather.any(TripDayWeatherUiState::isLoading)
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
            savedAt?.let { stringResource(R.string.recap_weather_saved, it.toTripWeatherUpdatedText()) }
                ?: stringResource(R.string.recap_weather_not_loaded),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * Shared by the list layout and the drag maths, so a dragged row moves by whole row pitches. Zero: day rows sit
 * flush, each with its own divider.
 */
private val RECAP_ROW_SPACING = 0.dp

/** Name, then the same distance, climb, descent and time line as the route's Library row. */
@Composable
private fun TripRoutePickerRow(
    item: PhoneLibraryItem,
    onPick: () -> Unit,
) {
    val recording =
        when (item) {
            is PhoneLibraryItem.Gpx -> item.route.isRecording
            is PhoneLibraryItem.FolderGpx -> item.item.isRecording
            else -> false
        }
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onPick)
            .padding(vertical = 8.dp)
            .testTag("trip-route-${(item as? PhoneLibraryItem.Gpx)?.route?.id ?: item.key}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            if (recording) Icons.Default.Timeline else Icons.Default.Route,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
        )
        Column(Modifier.weight(1f)) {
            Text(
                item.title,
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
