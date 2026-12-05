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
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.SaveableStateHolder
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.hike.PhoneHikeCheckpointLibrary
import com.glancemap.glancemapcompanionapp.hike.PhoneHikeViewModel
import com.glancemap.glancemapcompanionapp.library.PhoneLibraryActions
import com.glancemap.glancemapcompanionapp.library.PhoneLibraryFilter
import com.glancemap.glancemapcompanionapp.library.PhoneLibraryHeader
import com.glancemap.glancemapcompanionapp.library.PhoneLibraryHeaderActions
import com.glancemap.glancemapcompanionapp.library.PhoneLibraryHeaderMenuSlot
import com.glancemap.glancemapcompanionapp.library.PhoneLibraryItem
import com.glancemap.glancemapcompanionapp.library.PhoneLibraryMissions
import com.glancemap.glancemapcompanionapp.library.PhoneLibraryScreen
import com.glancemap.glancemapcompanionapp.library.PhoneLibraryWatchSync
import com.glancemap.glancemapcompanionapp.library.PhoneWatchActivitySyncHost
import com.glancemap.glancemapcompanionapp.map.MapLibraryAction
import com.glancemap.glancemapcompanionapp.map.guidance.PhoneGuidanceStart
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPoiViewModel
import com.glancemap.glancemapcompanionapp.map.tools.MapTool
import com.glancemap.glancemapcompanionapp.map.tools.MapToolsPanelActions
import com.glancemap.glancemapcompanionapp.map.tools.MapToolsPanelState
import com.glancemap.glancemapcompanionapp.routes.MissionAdventure
import com.glancemap.glancemapcompanionapp.routes.MissionLibraryCheckpoint
import com.glancemap.glancemapcompanionapp.routes.MissionPlanUiState
import com.glancemap.glancemapcompanionapp.routes.MissionPlanViewModel
import com.glancemap.glancemapcompanionapp.routes.RouteLibraryUiState
import com.glancemap.glancemapcompanionapp.routes.RouteLibraryViewModel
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
    val missionPlanViewModel: MissionPlanViewModel,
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
    /** Selects the adventure first when another one is open, then runs the action. */
    val openFromLibraryMission: (String, () -> Unit) -> Unit,
    val openMissionOnMap: (MissionAdventure, String?) -> Unit,
    /** Centres the map on that day's night stop. */
    val onFocusNight: (dayId: String) -> Unit,
    val onSendToWatch: () -> Unit,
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
    val missionPlanUiState by inputs.missionPlanViewModel.uiState.collectAsStateWithLifecycle()
    val uiState by inputs.viewModel.uiState.collectAsStateWithLifecycle()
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
        PhoneLibraryScreen(
            checkpointsContent = { scope.LibraryCheckpoints(missionPlanUiState, routeLibraryUiState) },
            routes = routeLibraryUiState,
            mapState = mapState,
            mapActions = mapActions,
            filter = library.filter,
            searchOpen = library.searchOpen,
            actions =
                scope
                    .libraryActions(missionPlanUiState, routeLibraryUiState, watchKnown)
                    .withPoiActions(inputs.phoneMapPoiViewModel)
                    .withGuidance(scope) { missionPlanUiState },
        )
    }
    inputs.watchSync?.let { PhoneWatchActivitySyncHost(it) }
}

@Composable
private fun PhoneLibraryPanelScope.LibraryCheckpoints(
    missionPlanUiState: MissionPlanUiState,
    routeLibraryUiState: RouteLibraryUiState,
) {
    val missions = missionPlanUiState.adventures
    val days = missionPlanUiState.libraryDays
    val routes = routeLibraryUiState.routes
    val checkpoints by produceState<List<MissionLibraryCheckpoint>?>(
        null,
        missions,
        days,
        routes,
    ) {
        value = null
        value = inputs.missionPlanViewModel.libraryCheckpoints(missions, days, routes)
    }
    PhoneHikeCheckpointLibrary(
        inputs.hikeController,
        checkpoints,
        onInspectNight = { night ->
            actions.openFromLibraryMission(night.adventure.id) {
                actions.openMissionOnMap(night.adventure, night.day.id)
                actions.onFocusNight(night.day.id)
                mapActions.onOpenTool(MapTool.HIKE)
            }
        },
    ) { mapActions.onOpenTool(MapTool.HIKE) }
}

private fun PhoneLibraryPanelScope.libraryActions(
    missionPlanUiState: MissionPlanUiState,
    routeLibraryUiState: RouteLibraryUiState,
    watchKnown: Boolean,
): PhoneLibraryActions {
    val hikeController = inputs.hikeController
    val routeLibraryViewModel = inputs.routeLibraryViewModel
    return PhoneLibraryActions(
        headerMenu = library.headerMenu,
        watchSync = inputs.watchSync,
        missions =
            PhoneLibraryMissions(
                missionPlanUiState.adventures,
                missionPlanUiState.libraryDays,
                routeLibraryUiState.routes,
            ) { day, route ->
                actions.openFromLibraryMission(requireNotNull(day.adventureId)) {
                    hikeController.openMissionDay(day, route)
                    mapActions.onOpenTool(MapTool.HIKE)
                }
            },
        onPreviewGpx = { item ->
            hikeController.openFromLibrary(item)
            mapActions.onOpenTool(MapTool.HIKE)
        },
        onOpenGpxInNewHikeTab = { item ->
            hikeController.openNewTab(item)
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
        onUseRoute = { id ->
            hikeController.useLibraryRoute(id)
            routeLibraryViewModel.selectRoute(id)
            mapActions.onOpenTool(MapTool.HIKE)
        },
        onOpenMapTools = mapActions.onOpenTool,
        onOpenSettings = mapActions.onFeatureSettings,
        onMapAction = { action -> runMapLibraryAction(action, mapActions) },
        onSendGpx = { id -> sendLibraryGpx(id) },
        onFilterChanged = { library.filter = it },
    )
}

private fun PhoneLibraryActions.withPoiActions(phoneMapPoiViewModel: PhoneMapPoiViewModel): PhoneLibraryActions =
    copy(
        onPoiCategoriesVisible = phoneMapPoiViewModel::setCategoriesVisible,
        loadCategoryPois = phoneMapPoiViewModel::categoryPois,
        onPoiVisible = phoneMapPoiViewModel::setSinglePoiVisible,
        onRenameUserPoi = { poi, name ->
            phoneMapPoiViewModel.renameUserPoi(poi, name)
        },
        onDeleteUserPoi = { poi -> phoneMapPoiViewModel.deleteUserPoi(poi) },
    )

/** Start on a Library GPX; [missionPlanUiState] is read when the route loads. */
private fun PhoneLibraryActions.withGuidance(
    scope: PhoneLibraryPanelScope,
    missionPlanUiState: () -> MissionPlanUiState,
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
                        selectedDay = missionPlanUiState().selectedDay,
                        routeLibraryViewModel = inputs.routeLibraryViewModel,
                    )
                }) {
                    inputs.hikeController.selectToday()
                    scope.mapActions.onOpenTool(MapTool.HIKE)
                }
            if (started && item is PhoneLibraryItem.Gpx) inputs.routeLibraryViewModel.selectRoute(item.route.id)
        },
    )
}

private fun runMapLibraryAction(
    action: MapLibraryAction,
    mapActions: MapToolsPanelActions,
) {
    when (action) {
        MapLibraryAction.ADD_POI -> mapActions.onAddPoi()
        MapLibraryAction.IMPORT_MAP -> mapActions.maps.onImportMap()
        MapLibraryAction.DOWNLOAD_BUNDLE -> mapActions.onOpenBundleDownload()
    }
}

private fun PhoneLibraryPanelScope.sendLibraryGpx(id: String) {
    coroutineScope.launch {
        val uri =
            withContext(Dispatchers.IO) {
                runCatching { inputs.routeLibraryViewModel.contentUriFor(id) }.getOrNull()
            }
        if (uri == null) {
            Toast
                .makeText(
                    context,
                    R.string.library_gpx_unavailable,
                    Toast.LENGTH_SHORT,
                ).show()
        } else {
            inputs.viewModel.selectFilesForTransfer(context, listOf(uri))
            actions.onSendToWatch()
        }
    }
}
