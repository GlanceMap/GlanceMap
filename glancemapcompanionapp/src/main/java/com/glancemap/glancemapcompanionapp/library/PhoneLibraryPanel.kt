package com.glancemap.glancemapcompanionapp.library

import android.content.Context
import android.content.res.Resources
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.SaveableStateHolder
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.hike.PhoneHikeCheckpointLibrary
import com.glancemap.glancemapcompanionapp.hike.PhoneHikeViewModel
import com.glancemap.glancemapcompanionapp.hike.uri
import com.glancemap.glancemapcompanionapp.library.PhoneLibraryActions
import com.glancemap.glancemapcompanionapp.library.PhoneLibraryFilter
import com.glancemap.glancemapcompanionapp.library.PhoneLibraryHeader
import com.glancemap.glancemapcompanionapp.library.PhoneLibraryHeaderActions
import com.glancemap.glancemapcompanionapp.library.PhoneLibraryHeaderMenuSlot
import com.glancemap.glancemapcompanionapp.library.PhoneLibraryItem
import com.glancemap.glancemapcompanionapp.library.PhoneLibraryScreen
import com.glancemap.glancemapcompanionapp.library.PhoneLibraryTrips
import com.glancemap.glancemapcompanionapp.library.PhoneLibraryWatchSync
import com.glancemap.glancemapcompanionapp.library.PhoneWatchActivitySyncHost
import com.glancemap.glancemapcompanionapp.map.MapLibraryAction
import com.glancemap.glancemapcompanionapp.map.guidance.PhoneGuidanceStart
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPoiViewModel
import com.glancemap.glancemapcompanionapp.map.routetools.PhoneSnapTrailsSection
import com.glancemap.glancemapcompanionapp.map.routetools.PhoneSnapTrailsViewModel
import com.glancemap.glancemapcompanionapp.map.tools.MapTool
import com.glancemap.glancemapcompanionapp.map.tools.MapToolsPanelActions
import com.glancemap.glancemapcompanionapp.map.tools.MapToolsPanelState
import com.glancemap.glancemapcompanionapp.routes.RouteLibraryViewModel
import com.glancemap.glancemapcompanionapp.routes.TripLibraryViewModel
import com.glancemap.glancemapcompanionapp.routes.TripPlanUiState
import com.glancemap.glancemapcompanionapp.routes.TripPlanViewModel
import com.glancemap.glancemapcompanionapp.transfer.FileTransferViewModel
import com.glancemap.glancemapcompanionapp.transfer.rememberPhoneWatchKnown
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The Library page's filter, search, header menu and saved list positions, kept while other pages are open. */
@Stable
internal class PhoneLibraryPanelState(
    filterState: MutableState<PhoneLibraryFilter>,
    searchOpenState: MutableState<Boolean>,
    val headerMenu: PhoneLibraryHeaderMenuSlot,
    val saveableState: SaveableStateHolder,
) {
    var filter by filterState
    var searchOpen by searchOpenState

    /** The Library header sits outside the panel content, so its settings tap is handed to the panel. */
    var settingsRequest by mutableStateOf<MapTool?>(null)
}

@Composable
internal fun rememberPhoneLibraryPanelState(): PhoneLibraryPanelState {
    val filter = rememberSaveable { mutableStateOf(PhoneLibraryFilter.GPX) }
    val searchOpen = rememberSaveable { mutableStateOf(false) }
    val headerMenu = remember { PhoneLibraryHeaderMenuSlot() }
    val saveableState = rememberSaveableStateHolder()
    return remember(filter, searchOpen, headerMenu, saveableState) {
        PhoneLibraryPanelState(filter, searchOpen, headerMenu, saveableState)
    }
}

/** The models the Library page acts on, and what it shows from the screen around it. */
internal data class PhoneLibraryPanelInputs(
    val viewModel: FileTransferViewModel,
    val routeLibraryViewModel: RouteLibraryViewModel,
    val tripPlanViewModel: TripPlanViewModel,
    val phoneMapPoiViewModel: PhoneMapPoiViewModel,
    val hikeController: PhoneHikeViewModel,
    val watchSync: PhoneLibraryWatchSync?,
    val watchEnabled: Boolean,
    val guidanceStart: PhoneGuidanceStart,
    val guidanceActive: Boolean,
    /** The screen's scope, so sending a GPX finishes even if the Library is left meanwhile. */
    val coroutineScope: CoroutineScope,
)

/** Where the Library page leads outside the map panel. */
internal data class PhoneLibraryPanelActions(
    val onSendToWatch: () -> Unit,
    val onDownloadPois: () -> Unit,
)

/** Everything the Library page's actions read, gathered so each action builder stays small. */
private data class PhoneLibraryPanelScope(
    val library: PhoneLibraryPanelState,
    val inputs: PhoneLibraryPanelInputs,
    val actions: PhoneLibraryPanelActions,
    val mapActions: MapToolsPanelActions,
    val context: Context,
    val resources: Resources,
    val coroutineScope: CoroutineScope,
)

@Composable
internal fun PhoneLibraryPanelHeader(library: PhoneLibraryPanelState) {
    PhoneLibraryHeader(
        library.filter,
        actions =
            PhoneLibraryHeaderActions(
                searchOpen = library.searchOpen,
                onToggleSearch = { library.searchOpen = !library.searchOpen },
                menu = library.headerMenu,
                onSettings = { tool -> library.settingsRequest = tool },
            ),
    ) { library.filter = it }
}

@Composable
internal fun PhoneLibraryPanel(
    mapState: MapToolsPanelState,
    mapActions: MapToolsPanelActions,
    library: PhoneLibraryPanelState,
    inputs: PhoneLibraryPanelInputs,
    actions: PhoneLibraryPanelActions,
) {
    val routeLibraryUiState by inputs.routeLibraryViewModel.uiState.collectAsStateWithLifecycle()
    val tripPlanUiState by inputs.tripPlanViewModel.uiState.collectAsStateWithLifecycle()
    val tripLibrary: TripLibraryViewModel = viewModel(factory = TripLibraryViewModel.Factory)
    val tripFolders by tripLibrary.folders.collectAsStateWithLifecycle()
    val uiState by inputs.viewModel.uiState.collectAsStateWithLifecycle()
    val snapTrails: PhoneSnapTrailsViewModel = viewModel(factory = PhoneSnapTrailsViewModel.Factory)
    val scope =
        PhoneLibraryPanelScope(
            library = library,
            inputs = inputs,
            actions = actions,
            mapActions = mapActions,
            context = LocalContext.current,
            resources = LocalResources.current,
            coroutineScope = inputs.coroutineScope,
        )
    LaunchedEffect(library.settingsRequest) {
        library.settingsRequest?.let { tool ->
            library.settingsRequest = null
            mapActions.onFeatureSettings(tool)
        }
    }
    library.saveableState.SaveableStateProvider("phone-library") {
        val watchKnown =
            rememberPhoneWatchKnown(
                reachableNow = uiState.availableWatches.isNotEmpty(),
                watchEnabled = inputs.watchEnabled,
            )
        PhoneSnapTrailsSection(snapTrails, mapState.general.settings.isMetric, mapActions.onOpenBundleDownload) {
            PhoneLibraryScreen(
                checkpointsContent = { tripPoiFolders ->
                    PhoneHikeCheckpointLibrary(inputs.hikeController, tripPoiFolders) {
                        mapActions.onOpenTool(MapTool.HIKE)
                    }
                },
                routes = routeLibraryUiState,
                mapState = mapState,
                mapActions = mapActions,
                filter = library.filter,
                searchOpen = library.searchOpen,
                actions =
                    scope
                        .libraryActions(PhoneLibraryTrips(tripPlanUiState.trips, tripFolders), watchKnown)
                        .withPoiActions(inputs.phoneMapPoiViewModel)
                        .withGuidance(scope) { tripPlanUiState }
                        .withSnapToTrails(snapTrails, mapState),
            )
        }
    }
    inputs.watchSync?.let { PhoneWatchActivitySyncHost(it) }
}

private fun PhoneLibraryPanelScope.libraryActions(
    trips: PhoneLibraryTrips,
    watchKnown: Boolean,
): PhoneLibraryActions {
    val hikeController = inputs.hikeController
    val routeLibraryViewModel = inputs.routeLibraryViewModel
    return PhoneLibraryActions(
        headerMenu = library.headerMenu,
        watchSync = inputs.watchSync,
        trips = trips,
        onOpenGpxInNewHikeTab = { item ->
            hikeController.openNewTab(item)
            mapActions.onOpenTool(MapTool.HIKE)
        },
        onOpenTrip = { trip ->
            hikeController.openTrip(trip.id, trip.name)
            mapActions.onOpenTool(MapTool.HIKE)
        },
        onRefresh = {
            routeLibraryViewModel.refresh()
            inputs.phoneMapPoiViewModel.refresh()
        },
        onImportGpx = routeLibraryViewModel::importLibraryGpx,
        onRenameRoute = routeLibraryViewModel::renameRoute,
        onDeleteRoute = routeLibraryViewModel::deleteRoute,
        watchKnown = watchKnown,
        routeUri = { id ->
            withContext(Dispatchers.IO) {
                runCatching { routeLibraryViewModel.contentUriFor(id) }.getOrNull()
            }
        },
        onOpenMapTools = mapActions.onOpenTool,
        onOpenSettings = mapActions.onFeatureSettings,
        onMapAction = { action -> runMapLibraryAction(action, mapActions, actions.onDownloadPois) },
        onSendGpx = { item -> sendLibraryGpx(item) },
        onFilterChanged = { library.filter = it },
    )
}

private fun PhoneLibraryActions.withPoiActions(phoneMapPoiViewModel: PhoneMapPoiViewModel): PhoneLibraryActions =
    copy(
        onPoiCategoriesVisible = phoneMapPoiViewModel::setCategoriesVisible,
        onPoiCategoriesFar = phoneMapPoiViewModel.farCategories::setCategoriesFar,
        loadCategoryPois = phoneMapPoiViewModel::categoryPois,
        onPoiVisible = phoneMapPoiViewModel::setSinglePoiVisible,
        onRenameUserPoi = { poi, name ->
            phoneMapPoiViewModel.renameUserPoi(poi, name)
        },
        onDeleteUserPoi = phoneMapPoiViewModel::deleteUserPoi,
    )

/** Start on a Library GPX; [tripPlanUiState] is read when the route loads. */
private fun PhoneLibraryActions.withGuidance(
    scope: PhoneLibraryPanelScope,
    tripPlanUiState: () -> TripPlanUiState,
): PhoneLibraryActions {
    val inputs = scope.inputs
    return copy(
        guidanceStartingKey = inputs.guidanceStart.startingKey,
        guidanceActive = inputs.guidanceActive,
        onStartGuidance = { item ->
            val started =
                inputs.guidanceStart.launch(item.key, {
                    phoneLibraryGuidanceDraft(
                        item = item,
                        context = scope.context,
                        resources = scope.resources,
                        selectedDay = tripPlanUiState().selectedDay,
                        routeLibraryViewModel = inputs.routeLibraryViewModel,
                    )
                }) {
                    inputs.hikeController.selectActive()
                    scope.mapActions.onOpenTool(MapTool.HIKE)
                }
            if (started && item is PhoneLibraryItem.Gpx) inputs.routeLibraryViewModel.selectRoute(item.route.id)
        },
    )
}

private fun runMapLibraryAction(
    action: MapLibraryAction,
    mapActions: MapToolsPanelActions,
    onDownloadPois: () -> Unit,
) {
    when (action) {
        MapLibraryAction.ADD_POI -> mapActions.onAddPoi()
        MapLibraryAction.DOWNLOAD_POI -> onDownloadPois()
        MapLibraryAction.IMPORT_MAP -> mapActions.maps.onImportMap()
        MapLibraryAction.DOWNLOAD_BUNDLE -> mapActions.onOpenBundleDownload()
    }
}

/** A saved route goes through the Library's content URI; a folder or received GPX is sent as its own file. */
private fun PhoneLibraryPanelScope.sendLibraryGpx(item: PhoneLibraryItem) {
    PhoneLibraryGpxWatchSender(context, coroutineScope, inputs.routeLibraryViewModel, inputs.viewModel)
        .send(item, actions.onSendToWatch)
}

/** Hands a Library GPX to Send to watch: [onSelected] then opens that page. Also used by the map's GPX card. */
internal class PhoneLibraryGpxWatchSender(
    private val context: Context,
    private val scope: CoroutineScope,
    private val routeLibraryViewModel: RouteLibraryViewModel,
    private val transfer: FileTransferViewModel,
) {
    fun send(
        item: PhoneLibraryItem,
        onSelected: () -> Unit,
    ) {
        scope.launch {
            val uri =
                if (item is PhoneLibraryItem.Gpx) {
                    withContext(Dispatchers.IO) {
                        runCatching { routeLibraryViewModel.contentUriFor(item.route.id) }.getOrNull()
                    }
                } else {
                    item.watchGpxFile()?.uri()
                }
            if (uri == null) {
                Toast
                    .makeText(
                        context,
                        R.string.library_gpx_unavailable,
                        Toast.LENGTH_SHORT,
                    ).show()
            } else {
                transfer.selectFilesForTransfer(context, listOf(uri))
                onSelected()
            }
        }
    }
}
