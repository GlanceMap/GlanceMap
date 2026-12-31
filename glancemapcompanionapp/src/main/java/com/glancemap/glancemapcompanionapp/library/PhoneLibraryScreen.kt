package com.glancemap.glancemapcompanionapp.library

import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.MapLibraryAction
import com.glancemap.glancemapcompanionapp.map.tools.MapToolsPanelActions
import com.glancemap.glancemapcompanionapp.map.tools.MapToolsPanelState
import com.glancemap.glancemapcompanionapp.routes.RouteLibraryRoute
import com.glancemap.glancemapcompanionapp.routes.RouteLibraryUiState
import com.glancemap.glancemapcompanionapp.routes.climbAndDescent
import kotlin.math.roundToInt

@Suppress("LongParameterList") // Keeps the existing explicit inputs unchanged.
@Composable
internal fun PhoneLibraryScreen(
    routes: RouteLibraryUiState,
    mapState: MapToolsPanelState,
    mapActions: MapToolsPanelActions,
    actions: PhoneLibraryActions,
    filter: PhoneLibraryFilter,
    searchOpen: Boolean = false,
    checkpointsContent: @Composable (PhoneLibraryTripPoiFolders) -> Unit = {},
) {
    val model: PhoneLibraryViewModel = viewModel(factory = PhoneLibraryViewModel.Factory)
    val local by model.uiState.collectAsStateWithLifecycle()
    val sourceItems =
        remember(routes.routes, local.items, mapState.gpx.items, mapState.poi.sources, mapState.maps.offlineMaps) {
            val liveMaps = libraryOfflineMapItems(mapState.maps.offlineMaps, local.items)
            phoneLibraryItems(
                routes.routes,
                local.items.filterNot { it is PhoneLibraryItem.OfflineMap } + liveMaps,
                mapState.poi.sources,
                mapState.gpx.items,
            )
        }
    LibraryRefreshEffects(mapState, model::refresh)
    LibraryPanelContent(
        checkpointsContent = checkpointsContent,
        state =
            PhoneLibraryListState(
                items =
                    rememberPhoneLibraryGpxSummaries(
                        sourceItems,
                        mapState.gpx.settings,
                        local.organization,
                    ),
                filter = filter,
                isLoading = routes.isLoading || local.isLoading,
                isImporting = routes.isImporting || local.isImporting,
                message = routes.message ?: local.message,
                organization = local.organization,
                searchOpen = searchOpen,
            ),
        mapState = mapState,
        mapActions = mapActions,
        actions =
            actions.copy(
                organization =
                    PhoneLibraryOrganizationActions(
                        enabled = local.organizationReady,
                        onCreateFolder = model::createFolder,
                        onRenameFolder = model::renameFolder,
                        onDeleteFolder = model::deleteFolder,
                        onDeleteReceivedGpx = { deletePhoneLibraryReceivedGpx(it, model::refresh) },
                        onMoveItem = model::moveItem,
                        onActivity = model::setActivity,
                    ),
                onRefresh = {
                    model.refresh()
                    actions.onRefresh()
                    if (mapState.gpx.hasSelectedFolder) mapActions.onRescanGpxFolder()
                    if (mapState.maps.hasSelectedFolder) mapActions.maps.onRescanFolder()
                },
                onImportOfflineFiles = { uris, section ->
                    model.importOfflineFiles(uris, section, mapActions.maps.onOfflineDataChanged)
                },
            ),
    )
}

@Suppress("CyclomaticComplexMethod", "LongMethod") // Keeps the existing branch order unchanged.
@Composable
internal fun LibraryPanelContent(
    state: PhoneLibraryListState,
    mapState: MapToolsPanelState,
    mapActions: MapToolsPanelActions,
    actions: PhoneLibraryActions,
    checkpointsContent: @Composable (PhoneLibraryTripPoiFolders) -> Unit = {},
) {
    var browse by rememberSaveable(stateSaver = phoneLibraryBrowseSaver) { mutableStateOf(PhoneLibraryBrowseState()) }
    var checkpointsOpen by rememberSaveable { mutableStateOf(false) }
    val trips = actions.trips
    val showTrips = browse.trips && state.filter == PhoneLibraryFilter.GPX && trips != null
    var selectedKey by rememberSaveable { mutableStateOf<String?>(null) }
    var moveKeys by rememberSaveable { mutableStateOf<List<String>?>(null) }
    var selectedKeys by rememberSaveable { mutableStateOf<List<String>?>(null) }
    var appearanceTarget by remember { mutableStateOf<PhoneLibraryGpxAppearanceTarget?>(null) }
    val appearanceActions =
        actions.copy(
            onGpxAppearance = { item ->
                selectedKey = null
                val folderId = state.organization.entry(item).folderId
                appearanceTarget = PhoneLibraryGpxAppearanceTarget(item.organizationKey(), item.title, false, folderId)
            },
            onFolderGpxAppearance = { folder ->
                appearanceTarget = PhoneLibraryGpxAppearanceTarget(folder.id, folder.name, true, folder.parentId)
            },
        )
    val addingActions =
        libraryAddingActions(appearanceActions) {
            browse = PhoneLibraryBrowseState(offlineSection = browse.offlineSection)
        }
    // Adding a map goes back to the tab's whole list; adding a route or POI leaves the open folder and filters.
    val adding =
        rememberLibraryAddButtons(
            state,
            if (state.filter == PhoneLibraryFilter.MAPS) addingActions else actions,
            browse.folderId,
        )
    val sort = rememberPhoneLibrarySort(state.filter)
    val scroll = rememberLibraryListScroll(state.filter, browse)
    val onMapKeys = if (browse.onMapOnly) phoneLibraryOnMapState(state.items, mapState).shownKeys else emptySet()
    val onWatchKeys = rememberLibraryOnWatchKeys(state, actions)
    val chipKeys = PhoneLibraryChipKeys(onMapKeys, onWatchKeys)
    val visible =
        remember(state.items, state.filter, browse, state.organization, sort.sort, chipKeys) {
            browsePhoneLibraryItems(state.items, state.filter, browse, state.organization, chipKeys)
                .sortedForLibrary(sort.sort)
        }
    LaunchedEffect(state.filter, state.organization) {
        if (state.organization.folder(browse.folderId)?.category != state.filter) {
            browse = browse.copy(folderId = null)
        }
    }
    val openPoiSource = mapState.poi.sources.firstOrNull { it.fileName == browse.poiFile }
    LaunchedEffect(state.filter, openPoiSource == null) {
        if (state.filter != PhoneLibraryFilter.POIS || openPoiSource == null) {
            browse = browse.copy(poiFile = null, poiCategoryId = null)
        }
    }
    BackHandler(enabled = browse.poiFile != null) { browse = browse.poiParent(openPoiSource) }
    LaunchedEffect(state.searchOpen) {
        if (!state.searchOpen) browse = browse.copy(query = "")
    }
    BackHandler(enabled = state.filter == PhoneLibraryFilter.BUNDLES && browse.folderId == null) {
        actions.onFilterChanged(PhoneLibraryFilter.MAPS)
    }
    BackHandler(enabled = browse.folderId != null) { browse = state.organization.parentBrowse(browse) }
    BackHandler(enabled = checkpointsOpen && state.filter == PhoneLibraryFilter.POIS) { checkpointsOpen = false }
    BackHandler(enabled = showTrips) { browse = browse.copy(trips = false) }
    LaunchedEffect(showTrips) { if (showTrips) selectedKeys = null }
    BackHandler(enabled = selectedKeys != null) { selectedKeys = null }
    LaunchedEffect(state.filter) { selectedKeys = null }
    val selection =
        PhoneLibrarySelection(
            keys = selectedKeys?.toSet(),
            onToggle = { item -> selectedKeys = selectedKeys?.toSet().toggled(item.key).toList() },
            onSelectAll = { items -> selectedKeys = items.map(PhoneLibraryItem::key) },
            onClear = { selectedKeys = null },
            onMove = {
                moveKeys = selectedKeys
                selectedKeys = null
            },
        )
    val rename = rememberPhoneLibraryRouteRename()
    val rowActions =
        addingActions.copy(
            onRenameItem = rename::open,
            onMoveItem = { item -> moveKeys = listOf(item.key) },
            onSelectItem = { item -> selectedKeys = listOf(item.key) },
        )
    val browser =
        PhoneLibraryBrowserPresentation(
            browse,
            PhoneLibraryBrowserActions(
                onBrowse = { browse = it },
                onCheckpoints = { checkpointsOpen = true },
                tripsAvailable = trips != null,
            ) { item ->
                // A POI file opens like a folder, onto its categories.
                if (item is PhoneLibraryItem.Pois) {
                    browse = browse.copy(poiFile = item.source.fileName, poiCategoryId = null, query = "")
                } else {
                    selectedKey = item.key
                }
            },
            scroll,
            state.items,
            selection = selection,
            sort = sort.sort,
            onSort = sort.onSort,
            onWatchKeys = onWatchKeys,
            adding = adding,
        )
    val listState = state.copy(items = visible)
    val folderHost = PhoneLibraryFolderRowHost(state, mapState, mapActions, rowActions)
    val menuState = listState.copy(tripsShown = showTrips).takeIf { libraryListMenuShown(it.filter) }
    PublishLibraryListMenu(menuState, mapState, mapActions, actions, browser)
    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
        if (checkpointsOpen && state.filter == PhoneLibraryFilter.POIS) {
            LibraryPoiGrouping(
                checkpoints = true,
                Modifier.padding(vertical = 8.dp),
                section = browse.poiSection,
                onSection = { browse = browse.copy(poiSection = it) },
            ) { checkpointsOpen = false }
            // A trip's POI folder opens like any other folder; Back returns to the POIs list.
            val tripFolders =
                phoneLibraryTripPoiFolders(trips, folderHost) { folder ->
                    checkpointsOpen = false
                    browse = PhoneLibraryBrowseState(folderId = folder.id, offlineSection = browse.offlineSection)
                }
            Box(Modifier.weight(1f)) { checkpointsContent(tripFolders) }
        } else if (showTrips) {
            LibraryTripRoutes(trips, folderHost, browse, onWatchKeys.size) { browse = it }
        } else {
            LibraryBrowserWithAdd(listState, mapState, mapActions, rowActions, browser)
        }
    }
    state.items.firstOrNull { it.key == selectedKey }?.let { item ->
        LibraryItemDetails(
            item = item,
            actions =
                appearanceActions.copy(onMoveItem = { selected ->
                    selectedKey = null
                    moveKeys = listOf(selected.key)
                }),
            onOpenOfflineMap = mapActions.maps.onSelectOffline,
            onDismiss = { selectedKey = null },
            organization = state.organization,
        )
    }
    LibraryRouteRenameDialog(rename, state.items, actions.onRenameRoute)
    moveKeys?.let { keys ->
        val moving = state.items.filter { it.key in keys }
        if (moving.isNotEmpty()) LibraryMoveDialog(moving, state.organization, actions.organization) { moveKeys = null }
    }
    appearanceTarget?.let { target ->
        LibraryGpxAppearanceDialog(target, state.organization, mapState.gpx, mapActions) { appearanceTarget = null }
    }
}

private fun libraryAddingActions(
    actions: PhoneLibraryActions,
    onAdd: () -> Unit,
): PhoneLibraryActions =
    actions.copy(
        onImportGpx = { uri, recorded, exportId ->
            onAdd()
            actions.onImportGpx(uri, recorded, exportId)
        },
        onMapAction = { action ->
            onAdd()
            actions.onMapAction(action)
        },
        onImportOfflineFiles = { uris, section ->
            onAdd()
            actions.onImportOfflineFiles(uris, section)
        },
    )

internal fun LazyListScope.libraryEntries(
    state: PhoneLibraryListState,
    mapState: MapToolsPanelState,
    mapActions: MapToolsPanelActions,
    actions: PhoneLibraryActions,
    browser: PhoneLibraryBrowserPresentation,
) {
    val selection = browser.selection
    // The POIs tab always shows "My creation", which carries its own empty state.
    if (state.items.isEmpty() && state.filter != PhoneLibraryFilter.POIS) {
        item(key = "empty") {
            if (state.isLoading || (state.filter == PhoneLibraryFilter.GPX && mapState.gpx.isLoading)) {
                CircularProgressIndicator()
            } else {
                Text(stringResource(R.string.library_entries_empty), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.library_entries_empty_description))
            }
        }
    }
    val sections =
        if (state.filter == PhoneLibraryFilter.POIS) {
            phoneLibraryPoiSections(state.items, browser.browse)
        } else {
            sortedMapOf(compareBy(PhoneLibraryPoiSection::ordinal), PhoneLibraryPoiSection.FILES to state.items)
        }
    sections.forEach { (section, sectionItems) ->
        if (state.filter == PhoneLibraryFilter.POIS) {
            item(key = "poi-section/${section.name}") {
                Text(stringResource(section.label), style = MaterialTheme.typography.labelLarge)
            }
            if (section == PhoneLibraryPoiSection.MY_CREATION && sectionItems.isEmpty()) {
                item(key = "poi-my-creation-empty") {
                    LibraryMyCreationEmptyRow { actions.onMapAction(MapLibraryAction.ADD_POI) }
                }
            }
        }
        items(sectionItems, key = PhoneLibraryItem::key) { item ->
            LibraryItemRow(
                PhoneLibraryRowState(
                    item = item,
                    // The offline data rescan can take a while; map toggles do not depend on it.
                    enabled = !state.isImporting,
                    organization = state.organization,
                    guidanceEnabled = !actions.guidanceActive && actions.guidanceStartingKey == null,
                    guidanceLoading = actions.guidanceStartingKey == item.key,
                    selected = selection.keys?.let { item.key in it }?.takeIf { item.filter == PhoneLibraryFilter.GPX },
                    onToggleSelected = selection.onToggle,
                    onSelect = actions.onSelectItem,
                    onMoveToFolder = actions.onMoveItem.takeIf { item.filter.hasFolders },
                    watchKnown = actions.watchKnown,
                    onWatch = item.key in browser.onWatchKeys,
                    routeUri = actions.routeUri,
                    onStartGuidance = actions.onStartGuidance,
                    onSendGpx = { item -> actions.onSendGpx(listOf(item)) },
                    onOpenGpxInNewHikeTab = actions.onOpenGpxInNewHikeTab,
                    onGpxAppearance = actions.onGpxAppearance,
                    onRename = actions.onRenameItem,
                    onDeleteRoute = actions.onDeleteRoute,
                ),
                mapState,
                mapActions,
            ) { browser.navigation.onDetails(item) }
        }
    }
}

@Composable
internal fun LibraryMessage(state: PhoneLibraryListState) {
    state.message?.let { Text(it, color = MaterialTheme.colorScheme.error) }
}

@Composable
internal fun LibrarySearch(
    query: String,
    modifier: Modifier = Modifier,
    onQuery: (String) -> Unit,
) {
    OutlinedTextField(
        value = query,
        onValueChange = onQuery,
        modifier = modifier.fillMaxWidth().testTag("library-search"),
        placeholder = { Text(stringResource(R.string.library_search)) },
        trailingIcon = {
            if (query.isNotEmpty()) {
                IconButton(onClick = { onQuery("") }) {
                    Icon(Icons.Filled.Close, stringResource(R.string.library_clear_search))
                }
            }
        },
        singleLine = true,
    )
}

@Composable
internal fun libraryItemSummary(item: PhoneLibraryItem): String =
    when (item) {
        is PhoneLibraryItem.Gpx -> libraryRouteSummary(item.route, item.activityEstimateSeconds)
        is PhoneLibraryItem.FolderGpx -> libraryFolderSummary(item)
        is PhoneLibraryItem.ReceivedGpx -> libraryReceivedSummary(item)
        is PhoneLibraryItem.Pois ->
            if (item.source.isReadable) {
                val count = item.source.visibilityCount(null)
                stringResource(R.string.library_folder_count, count.shown, count.total)
            } else {
                stringResource(R.string.library_poi_unreadable)
            }
        is PhoneLibraryItem.OfflineMap ->
            item.sizeBytes?.let {
                stringResource(
                    R.string.library_offline_summary,
                    Formatter.formatShortFileSize(LocalContext.current, it),
                )
            } ?: stringResource(R.string.map_source_offline_label)
        is PhoneLibraryItem.Bundle ->
            stringResource(R.string.library_bundle_summary)
        is PhoneLibraryItem.OfflineData ->
            stringResource(
                R.string.library_offline_component,
                stringResource(item.section.label),
                Formatter.formatShortFileSize(LocalContext.current, item.sizeBytes),
            )
    }

/** Every route shows the same stats: recordings their recorded time, planned routes their estimate (~). */
@Composable
private fun libraryRouteSummary(
    route: RouteLibraryRoute,
    activityEstimateSeconds: Double?,
): String {
    val stats = route.summary
    val distance =
        stringResource(
            R.string.library_route_summary,
            libraryDistance(stats.distanceMeters),
            climbAndDescent(stats.elevationGainMeters, stats.elevationLossMeters),
        )
    val time =
        if (route.isRecording) {
            stats.recordedDurationSeconds?.takeIf { it > 0.0 }?.let(::libraryCompactDuration)
        } else {
            (activityEstimateSeconds ?: stats.estimatedDurationSeconds).takeIf { it > 0.0 }?.let {
                stringResource(R.string.library_route_estimated_time, libraryCompactDuration(it))
            }
        }
    return time?.let { stringResource(R.string.library_kind_summary, distance, it) } ?: distance
}

/** Short enough for one line: "21 min" or "6 h 10". */
internal fun libraryCompactDuration(seconds: Double): String {
    val totalMinutes = (seconds / 60.0).roundToInt().coerceAtLeast(1)
    val hours = totalMinutes / 60
    val minutes = totalMinutes % 60
    return if (hours == 0) "$totalMinutes min" else "$hours h ${minutes.toString().padStart(2, '0')}"
}

/** Scans the phone again when offline data changes, and whenever an offline download stops. */
@Composable
private fun LibraryRefreshEffects(
    mapState: MapToolsPanelState,
    refresh: () -> Unit,
) {
    LaunchedEffect(
        mapState.maps.elevationFolderSync,
        mapState.maps.routingFolderSync,
        mapState.maps.offlineMapAvailability,
        mapState.maps.offlineDataVersion,
        mapState.maps.offlineMaps.map { it.rendererIdentity },
        mapState.general.storageLocation,
    ) { refresh() }
    LibraryOfflineDownloadFinishedEffect(mapState.maps.offlineDataDownloadBusy, refresh)
}
