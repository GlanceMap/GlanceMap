@file:Suppress(
    "CyclomaticComplexMethod",
    "FunctionName",
    "FunctionNaming",
    "LongMethod",
    "LongParameterList",
    "MaxLineLength",
    "TooManyFunctions",
)

package com.glancemap.glancemapcompanionapp.filepicker

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.util.Log
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.UnfoldMore
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.glancemap.glancemapcompanionapp.CompanionAdaptiveSpec
import com.glancemap.glancemapcompanionapp.FileTransferViewModel
import com.glancemap.glancemapcompanionapp.GeneratedPhoneFile
import com.glancemap.glancemapcompanionapp.PrivacyPolicyActivity
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.RefugesImportDialog
import com.glancemap.glancemapcompanionapp.RoutingDownloadDialog
import com.glancemap.glancemapcompanionapp.activehike.LiveHikeDashboardScreen
import com.glancemap.glancemapcompanionapp.activehike.LiveHikeDashboardWaitingScreen
import com.glancemap.glancemapcompanionapp.activehike.LiveWatchEndedRecording
import com.glancemap.glancemapcompanionapp.activehike.watchRecRequestEffect
import com.glancemap.glancemapcompanionapp.companionAdaptiveSpec
import com.glancemap.glancemapcompanionapp.diagnostics.CompanionJourneyDiagnostics
import com.glancemap.glancemapcompanionapp.gpxopen.PhoneGpxOpenHost
import com.glancemap.glancemapcompanionapp.gpxopen.PhoneGpxOpenHostActions
import com.glancemap.glancemapcompanionapp.gpxopen.PhoneGpxOpenViewModel
import com.glancemap.glancemapcompanionapp.gpxopen.PhoneGpxOpenWatch
import com.glancemap.glancemapcompanionapp.gpxopen.phoneGpxOpenPois
import com.glancemap.glancemapcompanionapp.hike.PhoneHikeCheckpointLibrary
import com.glancemap.glancemapcompanionapp.hike.PhoneHikeMissionDayDone
import com.glancemap.glancemapcompanionapp.hike.PhoneHikeRouteActions
import com.glancemap.glancemapcompanionapp.hike.PhoneHikeStartAction
import com.glancemap.glancemapcompanionapp.hike.PhoneHikeTabActions
import com.glancemap.glancemapcompanionapp.hike.PhoneHikeTabCallbacks
import com.glancemap.glancemapcompanionapp.hike.PhoneHikeTabRow
import com.glancemap.glancemapcompanionapp.hike.PhoneHikeViewModel
import com.glancemap.glancemapcompanionapp.hike.PhoneHikeWatchTarget
import com.glancemap.glancemapcompanionapp.hike.PhoneHikeWorkspace
import com.glancemap.glancemapcompanionapp.hike.missionSource
import com.glancemap.glancemapcompanionapp.hike.phoneHikeGpxFile
import com.glancemap.glancemapcompanionapp.hike.phoneHikeGuidanceDraft
import com.glancemap.glancemapcompanionapp.hike.phoneHikeSendToWatchState
import com.glancemap.glancemapcompanionapp.hike.phoneHikeWatchTarget
import com.glancemap.glancemapcompanionapp.hike.tabSection
import com.glancemap.glancemapcompanionapp.hike.uri
import com.glancemap.glancemapcompanionapp.library.PhoneLibraryActions
import com.glancemap.glancemapcompanionapp.library.PhoneLibraryFilter
import com.glancemap.glancemapcompanionapp.library.PhoneLibraryHeaderActions
import com.glancemap.glancemapcompanionapp.library.PhoneLibraryHeaderMenuSlot
import com.glancemap.glancemapcompanionapp.library.PhoneLibraryItem
import com.glancemap.glancemapcompanionapp.library.PhoneLibraryMissions
import com.glancemap.glancemapcompanionapp.library.phoneLibraryGpxPicker
import com.glancemap.glancemapcompanionapp.library.phoneLibraryHeader
import com.glancemap.glancemapcompanionapp.library.phoneLibraryScreen
import com.glancemap.glancemapcompanionapp.library.phoneWatchActivitySyncHost
import com.glancemap.glancemapcompanionapp.library.rememberPhoneLibraryWatchSync
import com.glancemap.glancemapcompanionapp.livetracking.LiveTrackingScreen
import com.glancemap.glancemapcompanionapp.map.CompanionMapScreen
import com.glancemap.glancemapcompanionapp.map.MapLibraryAction
import com.glancemap.glancemapcompanionapp.map.MapNavigationActions
import com.glancemap.glancemapcompanionapp.map.MapTool
import com.glancemap.glancemapcompanionapp.map.PhoneGeneralSettingsPreferences
import com.glancemap.glancemapcompanionapp.map.PhoneGuidanceDraftStore
import com.glancemap.glancemapcompanionapp.map.PhoneGuidanceMessage
import com.glancemap.glancemapcompanionapp.map.PhoneGuidanceRouteDraft
import com.glancemap.glancemapcompanionapp.map.PhoneGuidanceSessionStore
import com.glancemap.glancemapcompanionapp.map.PhoneGuidanceStartGate
import com.glancemap.glancemapcompanionapp.map.PhoneGuidanceUiState
import com.glancemap.glancemapcompanionapp.map.PhoneMapGpxSettingsPreferences
import com.glancemap.glancemapcompanionapp.map.PhoneMapGpxSource
import com.glancemap.glancemapcompanionapp.map.PhoneMapGpxViewModel
import com.glancemap.glancemapcompanionapp.map.PhoneMapLegendView
import com.glancemap.glancemapcompanionapp.map.PhoneMapLocationContext
import com.glancemap.glancemapcompanionapp.map.PhoneMapPoiViewModel
import com.glancemap.glancemapcompanionapp.map.PhoneOfflineBundlePopupRequests
import com.glancemap.glancemapcompanionapp.map.PhoneOfflineThemeCatalog
import com.glancemap.glancemapcompanionapp.map.PhoneRecordingService
import com.glancemap.glancemapcompanionapp.map.PhoneSettingsCloseRequest
import com.glancemap.glancemapcompanionapp.map.phoneGuidanceEtaConfig
import com.glancemap.glancemapcompanionapp.map.phoneMapLegendViewsSaver
import com.glancemap.glancemapcompanionapp.routes.CompanionGpxRouteParser
import com.glancemap.glancemapcompanionapp.routes.MissionAdventure
import com.glancemap.glancemapcompanionapp.routes.MissionAdventureShareExporter
import com.glancemap.glancemapcompanionapp.routes.MissionArrivalPickHost
import com.glancemap.glancemapcompanionapp.routes.MissionLibraryCheckpoint
import com.glancemap.glancemapcompanionapp.routes.MissionNightMapPickEffect
import com.glancemap.glancemapcompanionapp.routes.MissionNightPreview
import com.glancemap.glancemapcompanionapp.routes.MissionPlanDayUi
import com.glancemap.glancemapcompanionapp.routes.MissionPlanScreen
import com.glancemap.glancemapcompanionapp.routes.MissionPlanUiState
import com.glancemap.glancemapcompanionapp.routes.MissionPlanViewModel
import com.glancemap.glancemapcompanionapp.routes.MissionRouteSource
import com.glancemap.glancemapcompanionapp.routes.MissionTripActions
import com.glancemap.glancemapcompanionapp.routes.MissionTripPanel
import com.glancemap.glancemapcompanionapp.routes.RouteLibraryUiState
import com.glancemap.glancemapcompanionapp.routes.RouteLibraryViewModel
import com.glancemap.glancemapcompanionapp.routes.completedAt
import com.glancemap.glancemapcompanionapp.routes.liveHikeWeatherContext
import com.glancemap.glancemapcompanionapp.routes.matchesActiveHike
import com.glancemap.glancemapcompanionapp.routes.missionAdventureUpdateForRoute
import com.glancemap.glancemapcompanionapp.routes.movableNightAt
import com.glancemap.glancemapcompanionapp.routes.rememberMissionArrivalPickState
import com.glancemap.glancemapcompanionapp.routes.rememberMissionNightMapPickState
import com.glancemap.glancemapcompanionapp.routes.toUpdate
import com.glancemap.glancemapcompanionapp.routes.tripMapLayer
import com.glancemap.glancemapcompanionapp.routes.tripStages
import com.glancemap.glancemapcompanionapp.routes.withSelectedNight
import com.glancemap.glancemapcompanionapp.transfer.PhoneWatchUsage
import com.glancemap.glancemapcompanionapp.transfer.rememberPhoneWatchKnown
import com.glancemap.glancemapcompanionapp.weather.LocationWeatherViewModel
import com.glancemap.glancemapcompanionapp.weather.RouteWeatherScreenState
import com.glancemap.glancemapcompanionapp.weather.WeatherForecast
import com.glancemap.glancemapcompanionapp.weather.WeatherForecastLocation
import com.glancemap.glancemapcompanionapp.weather.WeatherHistoryActions
import com.glancemap.glancemapcompanionapp.weather.WeatherSource
import com.glancemap.glancemapcompanionapp.weather.rememberCurrentWeatherRequest
import com.glancemap.glancemapcompanionapp.weather.routeWeatherScreen
import com.glancemap.shared.transfer.ActiveHikePhase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.lifecycle.viewmodel.compose.viewModel as composeViewModel

@Suppress("TooGenericExceptionCaught") // Keeps the existing failure handling unchanged.
@Composable
internal fun FilePickerScreen(
    viewModel: FileTransferViewModel,
    routeLibraryViewModel: RouteLibraryViewModel,
    missionPlanViewModel: MissionPlanViewModel,
    phoneMapPoiViewModel: PhoneMapPoiViewModel,
    openSendToWatchToken: Long = 0L,
    openLiveTrackingToken: Long = 0L,
    watchGpxSaveToken: Long = 0L,
    watchGpxSaveFiles: List<GeneratedPhoneFile> = emptyList(),
) {
    val context = LocalContext.current
    val fileSaveTextResources = LocalResources.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val hikeController: PhoneHikeViewModel = composeViewModel()
    val hikeSeed by remember(hikeController) {
        hikeController.state.map { it.ready to it.data.todayId }.distinctUntilChanged()
    }.collectAsState(initial = false to null)

    val uiState by viewModel.uiState.collectAsState()
    val activeHikeSnapshot by viewModel.activeHikeSnapshot.collectAsState()
    val endedRecording by viewModel.endedRecording.collectAsState()
    val liveHikeSyncEnabled by viewModel.liveHikeSyncEnabled.collectAsState()
    val routeLibraryUiState by routeLibraryViewModel.uiState.collectAsState()
    val phoneMapPoiUiState by phoneMapPoiViewModel.uiState.collectAsState()
    val locationWeatherViewModel: LocationWeatherViewModel = composeViewModel()
    val locationWeatherState by locationWeatherViewModel.controller.state.collectAsState()
    val missionPlanUiState by missionPlanViewModel.uiState.collectAsState()
    // The adventure open as the Hike panel's Mission tab, while that tab is selected.
    val missionTabId by remember(hikeController) {
        hikeController.state
            .map { hike -> hike.data.missionAdventureId.takeIf { hike.data.missionSelected } }
            .distinctUntilChanged()
    }.collectAsState(initial = null)
    var missionTabDayId by rememberSaveable { mutableStateOf<String?>(null) }
    var missionLibraryNightFocus by remember { mutableStateOf<Pair<String, String>?>(null) }
    val missionArrivalPick = rememberMissionArrivalPickState()
    val missionNightPick = rememberMissionNightMapPickState()
    val missionBaseLayer =
        remember(
            missionTabId,
            missionPlanUiState.days,
            missionPlanUiState.planDays,
            missionTabDayId,
            missionLibraryNightFocus,
        ) {
            missionTabId?.takeIf { it == missionPlanUiState.selectedAdventureId }?.let {
                val layer = missionPlanUiState.tripStages().tripMapLayer(missionTabDayId)
                val nightFocus = missionLibraryNightFocus
                val marker = layer.dayMarkers.firstOrNull { (dayId, _) -> dayId == nightFocus?.first }?.second
                if (nightFocus != null && marker != null) {
                    layer.copy(focus = marker.point, focusKey = nightFocus.second)
                } else {
                    layer
                }
            }
        }
    // A night dragged on the trip profile moves its moon on the map live. After a drop the preview stays until
    // the saved plan redraws the days, so the moon does not jump back to its old place in between.
    var missionNightPreview by remember { mutableStateOf<MissionNightPreview?>(null) }
    var missionNightMoveSaving by remember { mutableStateOf(false) }
    LaunchedEffect(missionPlanUiState.days, missionPlanUiState.message) {
        missionNightMoveSaving = false
        missionNightPreview = null
    }
    val missionLayer =
        remember(missionBaseLayer, missionNightPreview, missionNightPick.dayId) {
            missionBaseLayer?.withNightAt(missionNightPreview)?.withSelectedNight(missionNightPick.dayId)
        }
    val phoneGuidanceState by PhoneGuidanceSessionStore.state.collectAsState()
    LaunchedEffect(hikeSeed, routeLibraryUiState.selectedRouteId, missionPlanUiState.selectedDay?.day?.id) {
        routeLibraryUiState.selectedRouteId?.takeIf { hikeSeed.first && hikeSeed.second == null }?.let { id ->
            hikeController.seedToday(id, missionPlanUiState.selectedDay?.takeIf { it.route.id == id })
        }
    }
    val lastTransferGpx =
        remember(uiState.selectedFileUris, uiState.selectedFileDisplayNames) {
            uiState.selectedFileUris
                .zip(uiState.selectedFileDisplayNames)
                .lastOrNull { (_, name) -> name.endsWith(".gpx", ignoreCase = true) }
        }
    val isImportingRefuges by viewModel.isImportingRefuges.collectAsState()
    val poiImportProgress by viewModel.poiImportProgress.collectAsState()
    val isDownloadingRouting by viewModel.isDownloadingRouting.collectAsState()
    val routingDownloadProgress by viewModel.routingDownloadProgress.collectAsState()
    val lastRefugesRequest by viewModel.lastRefugesRequest.collectAsState()
    val lastRoutingRequest by viewModel.lastRoutingRequest.collectAsState()
    val refugesRegionPresets by viewModel.refugesRegionPresets.collectAsState()
    val useDetailedRefugesRegionPresets by viewModel.useDetailedRefugesRegionPresets.collectAsState()
    val watchInstalledMaps by viewModel.watchInstalledMaps.collectAsState()
    val watchInstalledCoverageAreas by viewModel.watchInstalledCoverageAreas.collectAsState()
    val isLoadingWatchInstalledMaps by viewModel.isLoadingWatchInstalledMaps.collectAsState()
    val watchInstalledMapsStatusMessage by viewModel.watchInstalledMapsStatusMessage.collectAsState()
    val lastImportedPoiFile by viewModel.lastImportedPoiFile.collectAsState()
    val lastRoutingDownloadedFiles by viewModel.lastRoutingDownloadedFiles.collectAsState()
    val debugCaptureState by viewModel.debugCaptureState.collectAsState()
    val canRefreshLastRefuges = lastRefugesRequest?.bbox?.isNotBlank() == true
    val canRefreshLastRouting = lastRoutingRequest?.bbox?.isNotBlank() == true

    LaunchedEffect(lastImportedPoiFile?.uri) {
        if (lastImportedPoiFile != null) phoneMapPoiViewModel.refresh()
    }

    val launchDialog = remember(context) { companionLaunchDialog(context) }
    var showCancelDialog by remember { mutableStateOf(false) }
    var quickGuideMode by remember { mutableStateOf(QuickGuideMode.GENERAL) }
    var showHowToDialog by remember { mutableStateOf(false) }
    var showWelcomeSheet by remember(launchDialog) { mutableStateOf(launchDialog == CompanionLaunchDialog.WELCOME) }
    var showWhatsNewDialog by remember(launchDialog) { mutableStateOf(launchDialog == CompanionLaunchDialog.WHATS_NEW) }
    var showDebugDialog by remember { mutableStateOf(false) }
    var mapGpsOff by rememberSaveable { mutableStateOf(false) }
    var watchEnabled by remember { mutableStateOf(PhoneWatchUsage.isEnabled(context)) }
    var activeHomeArea by rememberSaveable {
        mutableStateOf(
            initialCompanionHomeArea(openLiveTrackingToken, openSendToWatchToken),
        )
    }
    LaunchedEffect(watchEnabled, activeHomeArea) {
        if (!watchEnabled && activeHomeArea.requiresWatch) activeHomeArea = CompanionHomeArea.MAP
    }
    LaunchedEffect(Unit) {
        // Keeps the watch receivers in step with the saved choice, e.g. after a backup restore.
        withContext(Dispatchers.IO) { PhoneWatchUsage.applyWatchListeners(context, PhoneWatchUsage.isEnabled(context)) }
    }
    var discoveryMenuRequest by rememberSaveable { mutableStateOf(0L) }
    var pendingMissionRouteDayId by rememberSaveable { mutableStateOf<String?>(null) }
    var missionPendingRouteId by rememberSaveable { mutableStateOf<String?>(null) }
    // "Create GPX" on a new adventure: the route drawn on the map is then used for its hiking days.
    var pendingMissionAdventureRoute by rememberSaveable { mutableStateOf(false) }
    // Mission Plan reopens on the adventure list or the adventure the user last left it on.
    var missionPlanShowList by rememberSaveable { mutableStateOf<Boolean?>(null) }
    var showRefugesDialog by remember { mutableStateOf(false) }
    var showRoutingMenu by remember { mutableStateOf(false) }
    var showThemeLegendMenu by remember { mutableStateOf(false) }
    var showRoutingDialog by remember { mutableStateOf(false) }
    var showManagePhoneFilesDialog by remember { mutableStateOf(false) }
    var showMapSourcesMenu by remember { mutableStateOf(false) }
    var showRefugesMenu by remember { mutableStateOf(false) }
    var pendingSinglePhoneSave by remember { mutableStateOf<GeneratedPhoneFile?>(null) }
    var pendingFolderPhoneSave by remember { mutableStateOf<List<GeneratedPhoneFile>>(emptyList()) }
    val coroutineScope = rememberCoroutineScope()
    var guidanceStartingKey by remember { mutableStateOf<String?>(null) }
    val guidanceStartGate = remember { PhoneGuidanceStartGate() }
    DisposableEffect(guidanceStartGate) {
        onDispose { guidanceStartGate.invalidate() }
    }
    LaunchedEffect(phoneGuidanceState.session, phoneGuidanceState.message) {
        if (phoneGuidanceState.session != null || phoneGuidanceState.message == PhoneGuidanceMessage.FAILED) {
            guidanceStartGate.completeCurrent()
            guidanceStartingKey = null
        }
    }
    // Start on a Library GPX and Start in the Hike header share this; returns false when another start is in progress.
    val launchGuidance: (String, suspend () -> PhoneGuidanceRouteDraft, () -> Unit) -> Boolean =
        launch@{ key, loadRoute, onStarted ->
            val alreadyActive =
                phoneGuidanceState.session != null || phoneGuidanceState.message == PhoneGuidanceMessage.LOADING
            if (guidanceStartingKey != null || alreadyActive) return@launch false
            val generation = guidanceStartGate.begin(alreadyActive = alreadyActive) ?: return@launch false
            guidanceStartingKey = key
            coroutineScope.launch {
                var serviceStarted = false
                try {
                    check(PhoneMapLocationContext.hasPermission(context)) {
                        fileSaveTextResources.getString(R.string.phone_guidance_location_permission_required)
                    }
                    val routeDraft = withContext(Dispatchers.IO) { loadRoute() }
                    if (!guidanceStartGate.isCurrent(generation)) return@launch
                    withContext(Dispatchers.IO) { PhoneGuidanceDraftStore(context).saveRoute(routeDraft) }
                    if (!guidanceStartGate.isCurrent(generation)) return@launch
                    PhoneGuidanceSessionStore.publish(PhoneGuidanceUiState(message = PhoneGuidanceMessage.LOADING))
                    PhoneRecordingService.request(context, PhoneRecordingService.ACTION_GUIDANCE_START)
                    serviceStarted = true
                    onStarted()
                } catch (error: Exception) {
                    if (guidanceStartGate.isCurrent(generation)) {
                        PhoneGuidanceSessionStore.publish(PhoneGuidanceUiState(message = PhoneGuidanceMessage.FAILED))
                        Toast
                            .makeText(
                                context,
                                error.message ?: fileSaveTextResources.getString(R.string.phone_guidance_start_failed),
                                Toast.LENGTH_LONG,
                            ).show()
                    }
                } finally {
                    if (!serviceStarted && guidanceStartGate.complete(generation)) guidanceStartingKey = null
                }
            }
            true
        }
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    watchRecRequestEffect(
        isActive = {
            watchEnabled &&
                liveHikeSyncEnabled &&
                (activeHomeArea == CompanionHomeArea.LIVE_HIKE || drawerState.isOpen)
        },
        screenOpen = activeHomeArea == CompanionHomeArea.LIVE_HIKE,
        update = activeHikeSnapshot,
        onRequest = viewModel::requestActiveHikeSnapshot,
    )
    var libraryMapTool by rememberSaveable { mutableStateOf<MapTool?>(null) }
    val gpxOpenModel: PhoneGpxOpenViewModel = composeViewModel()
    val gpxOpenState by gpxOpenModel.uiState.collectAsState()
    val mapPois =
        remember(phoneMapPoiUiState.pois, gpxOpenState.preview) {
            phoneMapPoiUiState.pois + phoneGpxOpenPois(gpxOpenState.preview)
        }
    val openMissionOnMap: (MissionAdventure, String?) -> Unit = { adventure, dayId ->
        hikeController.openMission(adventure.id, adventure.name)
        missionTabDayId = dayId
        missionLibraryNightFocus = null
        libraryMapTool = MapTool.HIKE
        activeHomeArea = CompanionHomeArea.MAP
    }
    val openFromLibraryMission: (String, () -> Unit) -> Unit = { id, open ->
        if (missionPlanUiState.selectedAdventureId == id) open() else missionPlanViewModel.selectAdventure(id, open)
    }
    val sendHikeRouteToWatch: (PhoneHikeWatchTarget) -> Unit = { target ->
        val send = { uri: Uri? ->
            if (uri == null) {
                Toast.makeText(context, R.string.library_gpx_unavailable, Toast.LENGTH_SHORT).show()
            } else {
                viewModel.selectFilesForTransfer(context, listOf(uri))
                activeHomeArea = CompanionHomeArea.SEND_TO_WATCH
            }
        }
        if (target.day != null) {
            missionPlanViewModel.prepareDayForTransfer(target.day, send)
        } else {
            coroutineScope.launch {
                send(
                    withContext(Dispatchers.IO) {
                        runCatching { routeLibraryViewModel.contentUriFor(target.routeId) }.getOrNull()
                    },
                )
            }
        }
    }
    // Picking the real stop needs the Mission tab's map; leaving it returns to the "day done" dialog.
    LaunchedEffect(missionTabId, activeHomeArea) {
        if (missionTabId == null || activeHomeArea != CompanionHomeArea.MAP) {
            missionArrivalPick.pickingOnMap = false
            missionNightPick.cancel()
        }
    }
    MissionNightMapPickEffect(
        state = missionNightPick,
        hikeController = hikeController,
        locate = missionPlanViewModel::arrivalNear,
        onMove = { dayId, gpxEndMeters ->
            missionPlanViewModel.changeDay(dayId) { day -> day.toUpdate().copy(endDistanceMeters = gpxEndMeters) }
        },
        onOffTrack = {
            Toast.makeText(context, R.string.mission_night_pick_off_track, Toast.LENGTH_SHORT).show()
        },
    )
    // The map already knows how to hand one tapped point to the Hike panel; the Mission tab borrows that.
    LaunchedEffect(missionArrivalPick.pickingOnMap) {
        if (missionArrivalPick.pickingOnMap) {
            hikeController.pickMapPoint(missionArrivalPick::onMapTap)
            // Back, or closing the panel, cancels the pick on the map's side.
            hikeController.state.first { !it.pickingCheckpoint }
            missionArrivalPick.pickingOnMap = false
        } else {
            hikeController.cancelMapPoint()
        }
    }
    var libraryFilter by rememberSaveable { mutableStateOf(PhoneLibraryFilter.GPX) }
    var librarySearchOpen by rememberSaveable { mutableStateOf(false) }
    val libraryHeaderMenu = remember { PhoneLibraryHeaderMenuSlot() }
    val libraryWatchSync = rememberPhoneLibraryWatchSync(watchEnabled, routeLibraryUiState)

    // The Library header sits outside the panel content, so its settings tap is handed to the panel.
    var librarySettingsRequest by remember { mutableStateOf<MapTool?>(null) }
    val librarySaveableState = rememberSaveableStateHolder()
    val mapSaveableState = rememberSaveableStateHolder()
    var mapLegendViews by rememberSaveable(stateSaver = phoneMapLegendViewsSaver) {
        mutableStateOf(emptyList<PhoneMapLegendView>())
    }
    var contentSettingsTool by rememberSaveable { mutableStateOf(MapTool.SETTINGS) }
    var settingsReturnToGeneral by rememberSaveable { mutableStateOf(false) }
    var showGpxPicker by rememberSaveable { mutableStateOf(false) }
    var pickGpxForHikeTab by rememberSaveable { mutableStateOf(false) }
    var weatherPointSelection by rememberSaveable { mutableStateOf(false) }
    val returnToMapMenu: () -> Unit = {
        libraryMapTool = null
        activeHomeArea = CompanionHomeArea.MAP
        // Back from a menu page lands on the menu as it was left, without sliding it in again.
        coroutineScope.launch { drawerState.snapTo(DrawerValue.Open) }
    }
    var phoneStoredFilesSummary by remember { mutableStateOf(emptyPhoneStoredFilesSummary()) }
    var isLoadingPhoneStoredFiles by remember { mutableStateOf(false) }
    var isClearingPhoneStoredFiles by remember { mutableStateOf(false) }
    var phoneStoredFilesRefreshToken by remember { mutableIntStateOf(0) }

    val returnFromSettings: () -> Unit = {
        if (settingsReturnToGeneral) {
            contentSettingsTool = MapTool.SETTINGS
            settingsReturnToGeneral = false
        } else {
            returnToMapMenu()
        }
    }
    BackHandler(enabled = activeHomeArea != CompanionHomeArea.MAP) {
        when (activeHomeArea) {
            CompanionHomeArea.SETTINGS -> returnFromSettings()
            CompanionHomeArea.MAP_LEGEND -> activeHomeArea = CompanionHomeArea.MAP
            else -> returnToMapMenu()
        }
    }
    if (showGpxPicker) {
        val gpxModel: PhoneMapGpxViewModel = composeViewModel()
        val gpxState by gpxModel.uiState.collectAsState()
        phoneLibraryGpxPicker(
            state = routeLibraryUiState,
            gpxItems = gpxState.items,
            onPick = { item ->
                (item as? PhoneLibraryItem.Gpx)?.route?.id?.let(routeLibraryViewModel::selectRoute)
                if (pickGpxForHikeTab) {
                    hikeController.openNewTab(item)
                } else {
                    hikeController.openFromLibrary(item)
                }
                showGpxPicker = false
                pickGpxForHikeTab = false
            },
            onDismiss = { showGpxPicker = false },
        )
    }

    // The initial destination is already applied above; recreation must not replay launch intents.
    var handledSendToWatchToken by remember { mutableStateOf(openSendToWatchToken) }
    var handledLiveTrackingToken by remember { mutableStateOf(openLiveTrackingToken) }
    LaunchedEffect(launchDialog) {
        if (launchDialog != null) {
            markCompanionLaunchVersionHandled(context)
        }
    }

    LaunchedEffect(openSendToWatchToken) {
        if (openSendToWatchToken != handledSendToWatchToken && openSendToWatchToken != 0L) {
            activeHomeArea = CompanionHomeArea.SEND_TO_WATCH
        }
        handledSendToWatchToken = openSendToWatchToken
    }

    val bundlePopupRequested by PhoneOfflineBundlePopupRequests.isRequested.collectAsState()
    LaunchedEffect(bundlePopupRequested) {
        // The bundle popup belongs to the map, so a request from the notification brings the map forward.
        if (bundlePopupRequested && !activeHomeArea.usesMapDestination()) activeHomeArea = CompanionHomeArea.MAP
    }

    LaunchedEffect(openLiveTrackingToken) {
        if (openLiveTrackingToken != handledLiveTrackingToken && openLiveTrackingToken != 0L) {
            activeHomeArea = CompanionHomeArea.LIVE_TRACKING
        }
        handledLiveTrackingToken = openLiveTrackingToken
    }

    val openLegendPdfLabel = stringResource(R.string.map_legend_action_open_pdf)
    val openThemeWebsiteLabel = stringResource(R.string.map_legend_action_open_website)
    val openDayLegendPdfLabel = stringResource(R.string.map_legend_action_open_day_pdf)
    val openNightLegendPdfLabel = stringResource(R.string.map_legend_action_open_night_pdf)
    val openThemeDiscussionLabel = stringResource(R.string.map_legend_action_open_discussion)
    val mapDownloadSources = rememberMapDownloadSources()
    val themeLegendSources =
        remember(
            openLegendPdfLabel,
            openThemeWebsiteLabel,
            openDayLegendPdfLabel,
            openNightLegendPdfLabel,
            openThemeDiscussionLabel,
        ) {
            listOf(
                ThemeLegendSource(
                    label = "Elevate",
                    links =
                        listOf(
                            ThemeLegendLink(
                                label = openLegendPdfLabel,
                                url = "https://www.openandromaps.org/wp-content/users/tobias/Elevate.pdf",
                            ),
                            ThemeLegendLink(
                                label = openThemeWebsiteLabel,
                                url = "https://www.openandromaps.org/en/legend/elevate-mountain-hike-theme",
                            ),
                        ),
                ),
                ThemeLegendSource(
                    label = "Elevate Winter",
                    links =
                        listOf(
                            ThemeLegendLink(
                                label = openLegendPdfLabel,
                                url = "https://www.openandromaps.org/wp-content/users/tobias/Elevate.pdf",
                            ),
                            ThemeLegendLink(
                                label = openThemeWebsiteLabel,
                                url = "https://www.senotto.de/Tipps_Tricks/GPS/OAM_Winter/OAM_Elevate_Winter.htm",
                            ),
                        ),
                ),
                ThemeLegendSource(
                    label = "Hike, Ride & Sight",
                    links =
                        listOf(
                            ThemeLegendLink(
                                label = openLegendPdfLabel,
                                url = "http://j.seydoux.free.fr/locus/Hike,%20Ride%20&%20Sight!.pdf",
                            ),
                            ThemeLegendLink(
                                label = openThemeWebsiteLabel,
                                url = "http://j.seydoux.free.fr/locus/hrs.html",
                            ),
                        ),
                ),
                ThemeLegendSource(
                    label = "Voluntary",
                    links =
                        listOf(
                            ThemeLegendLink(
                                label = openLegendPdfLabel,
                                url =
                                    "https://ftp.gwdg.de/pub/misc/openstreetmap/openandromaps/" +
                                        "themes/voluntary/downloads/Voluntary%20Key.pdf",
                            ),
                            ThemeLegendLink(
                                label = openThemeWebsiteLabel,
                                url = "https://voluntary.nichesite.org/",
                            ),
                        ),
                ),
                ThemeLegendSource(
                    label = "OS Map",
                    links =
                        listOf(
                            ThemeLegendLink(
                                label = openDayLegendPdfLabel,
                                url =
                                    "https://drive.google.com/uc?export=download&" +
                                        "id=1PE0eBzJnGMbDs9a_V_uhQQa0db5RK-Zs",
                            ),
                            ThemeLegendLink(
                                label = openNightLegendPdfLabel,
                                url =
                                    "https://drive.google.com/uc?export=download&" +
                                        "id=1OwAeuBtYN-XxjGkpOs3SrdYAUwYXDets",
                            ),
                            ThemeLegendLink(
                                label = openThemeDiscussionLabel,
                                url = "https://forum.locusmap.eu/index.php?topic=7000.msg59948#msg59948",
                            ),
                        ),
                ),
                ThemeLegendSource(
                    label = "OpenHiking",
                    links =
                        listOf(
                            ThemeLegendLink(
                                label = openThemeWebsiteLabel,
                                url = "https://www.openhiking.eu/en/downloads/mapsforge-maps",
                            ),
                        ),
                ),
                ThemeLegendSource(
                    label = "French Kiss",
                    links =
                        listOf(
                            ThemeLegendLink(
                                label = openThemeWebsiteLabel,
                                url = "https://xctrack.org/AboutMaps.html",
                            ),
                        ),
                ),
                ThemeLegendSource(
                    label = "Tiramisu",
                    links =
                        listOf(
                            ThemeLegendLink(
                                label = openLegendPdfLabel,
                                url =
                                    "https://raw.githubusercontent.com/IgorMagellan/Tiramisu/main/" +
                                        "Tiramisu_3_Legend.pdf",
                            ),
                            ThemeLegendLink(
                                label = openThemeWebsiteLabel,
                                url = "https://github.com/IgorMagellan/Tiramisu",
                            ),
                        ),
                ),
                ThemeLegendSource(
                    label = "Mapsforge",
                    links =
                        listOf(
                            ThemeLegendLink(
                                label = openThemeWebsiteLabel,
                                url =
                                    "https://github.com/mapsforge/mapsforge/tree/master/" +
                                        "mapsforge-themes/src/main/resources/assets",
                            ),
                        ),
                ),
            )
        }
    var selectedThemeLegend by remember { mutableStateOf(themeLegendSources.first()) }
    // --- Permission Handling ---
    var hasNotificationPermission by remember {
        mutableStateOf(
            hasNotificationPermission(context),
        )
    }
    // Wear OS Data Layer discovery/transfer does not need a user-facing Bluetooth grant.
    var hasBluetoothConnectPermission by remember { mutableStateOf(true) }

    val permissionLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.RequestMultiplePermissions(),
        ) { permissions ->
            hasNotificationPermission =
                permissions[Manifest.permission.POST_NOTIFICATIONS] ?: hasNotificationPermission
        }

    val saveSingleFileLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.CreateDocument("*/*"),
        ) { destinationUri ->
            val pendingFile = pendingSinglePhoneSave
            pendingSinglePhoneSave = null
            if (destinationUri == null || pendingFile == null) return@rememberLauncherForActivityResult
            coroutineScope.launch {
                val message =
                    withContext(Dispatchers.IO) {
                        saveGeneratedFileToUri(
                            context = context,
                            source = pendingFile,
                            destinationUri = destinationUri,
                        )
                    }
                Toast.makeText(context, message, Toast.LENGTH_LONG).show()
            }
        }

    val saveFolderLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.OpenDocumentTree(),
        ) { treeUri ->
            val pendingFiles = pendingFolderPhoneSave
            pendingFolderPhoneSave = emptyList()
            if (treeUri == null || pendingFiles.isEmpty()) return@rememberLauncherForActivityResult
            coroutineScope.launch {
                val message =
                    withContext(Dispatchers.IO) {
                        saveGeneratedFilesToTree(
                            context = context,
                            files = pendingFiles,
                            treeUri = treeUri,
                        )
                    }
                Toast.makeText(context, message, Toast.LENGTH_LONG).show()
            }
        }

    val saveGeneratedFilesOnPhone: (List<GeneratedPhoneFile>) -> Unit =
        remember(
            context,
            saveSingleFileLauncher,
            saveFolderLauncher,
        ) {
            { files ->
                when {
                    files.isEmpty() -> {
                        Toast
                            .makeText(
                                context,
                                fileSaveTextResources.getString(R.string.phone_files_no_file_available_to_save),
                                Toast.LENGTH_SHORT,
                            ).show()
                    }

                    files.size == 1 -> {
                        val file = files.first()
                        pendingFolderPhoneSave = emptyList()
                        pendingSinglePhoneSave = file
                        saveSingleFileLauncher.launch(file.fileName)
                    }

                    else -> {
                        pendingSinglePhoneSave = null
                        pendingFolderPhoneSave = files
                        saveFolderLauncher.launch(null)
                    }
                }
            }
        }

    LaunchedEffect(watchGpxSaveToken) {
        if (watchGpxSaveToken != 0L && watchGpxSaveFiles.isNotEmpty()) {
            saveGeneratedFilesOnPhone(watchGpxSaveFiles)
        }
    }

    val requestMissingPermissions = {
        if (Build.VERSION.SDK_INT >= 33 && !hasNotificationPermission) {
            permissionLauncher.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS))
        }
    }

    LaunchedEffect(Unit) {
        viewModel.loadRefugesDefaults(context)
        if (launchDialog != CompanionLaunchDialog.WELCOME) {
            requestMissingPermissions()
        }
    }

    LaunchedEffect(activeHomeArea) {
        when (activeHomeArea) {
            CompanionHomeArea.SEND_TO_WATCH -> {
                if (shouldAutoOpenSendToWatchGuide(context)) {
                    markSendToWatchGuideShown(context)
                    quickGuideMode = QuickGuideMode.TRANSFER
                    showHowToDialog = true
                }
            }

            CompanionHomeArea.LIVE_TRACKING -> {
                if (shouldAutoOpenLiveTrackingGuide(context)) {
                    markLiveTrackingGuideShown(context)
                    quickGuideMode = QuickGuideMode.LIVE_TRACKING
                    showHowToDialog = true
                }
            }

            CompanionHomeArea.LIBRARY,
            CompanionHomeArea.DISCOVER_ROUTES,
            CompanionHomeArea.HOME,
            CompanionHomeArea.LIVE_HIKE,
            CompanionHomeArea.MAP,
            CompanionHomeArea.MAP_LEGEND,
            CompanionHomeArea.MISSION_PLAN,
            CompanionHomeArea.ROUTES,
            CompanionHomeArea.ROUTE_WEATHER,
            CompanionHomeArea.SETTINGS,
            -> Unit
        }
    }

    LaunchedEffect(showRefugesDialog, showRoutingDialog) {
        if (!showRefugesDialog && !showRoutingDialog) return@LaunchedEffect
        if (showRefugesDialog) {
            viewModel.resetPoiImportProgress()
        }
        if (showRoutingDialog) {
            viewModel.resetRoutingDownloadProgress()
        }
        viewModel.findWatchNodes()
    }

    LaunchedEffect(showRefugesDialog, showRoutingDialog, uiState.selectedWatch?.id) {
        if (!showRefugesDialog && !showRoutingDialog) return@LaunchedEffect
        if (uiState.selectedWatch != null) {
            viewModel.refreshWatchInstalledMaps(
                context = context,
                showToastIfUnavailable = false,
            )
        }
    }

    LaunchedEffect(showManagePhoneFilesDialog, phoneStoredFilesRefreshToken) {
        if (!showManagePhoneFilesDialog) return@LaunchedEffect
        isLoadingPhoneStoredFiles = true
        phoneStoredFilesSummary =
            withContext(Dispatchers.IO) {
                loadPhoneStoredFilesSummary(context)
            }
        isLoadingPhoneStoredFiles = false
    }

    // --- Service Binding with Lifecycle ---
    DisposableEffect(lifecycleOwner) {
        val observer =
            LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_START -> {
                        // Without a watch there is nothing to search for or transfer to.
                        if (PhoneWatchUsage.isEnabled(context)) {
                            viewModel.bindService(context)
                            viewModel.findWatchNodes()
                        }
                    }

                    Lifecycle.Event.ON_RESUME -> {
                        hasNotificationPermission = hasNotificationPermission(context)
                        hasBluetoothConnectPermission = true
                    }

                    Lifecycle.Event.ON_STOP -> {
                        viewModel.unbindService(context)
                    }

                    else -> Unit
                }
            }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // --- Multi-file Picker ---
    val multiPickerLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.OpenMultipleDocuments(),
        ) { uris: List<Uri> ->
            if (uris.isNullOrEmpty()) return@rememberLauncherForActivityResult

            // persist best-effort
            uris.forEach {
                runCatching {
                    context.contentResolver.takePersistableUriPermission(
                        it,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION,
                    )
                }
            }

            viewModel.loadFilesFromUris(context, uris)
        }

    // --- File type validation (light UI-side check) ---
    val isAllowedSelection = uiState.selectedFileUris.isNotEmpty()

    val transferSessionActive = uiState.isTransferring || uiState.isPaused
    val uiLocked = transferSessionActive || isImportingRefuges || isDownloadingRouting
    val cancellingTransfer =
        uiState.statusMessage.contains("Cancelling", ignoreCase = true) ||
            uiState.progressText.contains("Stopping current transfer", ignoreCase = true)
    val waitingForReconnect =
        !uiState.isPaused &&
            uiState.progressText.contains("Waiting for watch reconnect", ignoreCase = true)
    val fontScale = LocalDensity.current.fontScale

    BoxWithConstraints(
        modifier =
            Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        val windowWidth = maxWidth
        val windowHeight = maxHeight

        val adaptive =
            remember(windowWidth, windowHeight, fontScale) {
                companionAdaptiveSpec(
                    windowWidth = windowWidth,
                    windowHeight = windowHeight,
                    fontScale = fontScale,
                )
            }
        val isCompactScreen = adaptive.isCompactScreen
        val enablePageScroll = adaptive.enablePageScroll
        val useCompactPageLayout = adaptive.useCompactPageLayout

        val pageScrollState = rememberScrollState()
        val historyListState = rememberLazyListState()

        LaunchedEffect(uiState.history.firstOrNull()?.id) {
            if (uiState.history.isNotEmpty()) {
                historyListState.scrollToItem(0)
            }
        }

        companionNavigationDrawer(
            drawerState = drawerState,
            state =
                CompanionMenuState(
                    activeArea = activeHomeArea,
                    debugCaptureActive = debugCaptureState.active,
                    watchSnapshot = activeHikeSnapshot?.snapshot,
                    mapGpsOff = mapGpsOff,
                    watchEnabled = watchEnabled,
                ),
            actions =
                CompanionMenuActions(
                    onNavigate = { area ->
                        libraryMapTool = null
                        if (area == CompanionHomeArea.DISCOVER_ROUTES) discoveryMenuRequest += 1L
                        if (area == CompanionHomeArea.SETTINGS) {
                            contentSettingsTool = MapTool.SETTINGS
                            settingsReturnToGeneral = false
                        }
                        if (area == CompanionHomeArea.LIVE_HIKE) {
                            CompanionJourneyDiagnostics.liveHikeDashboardOpened(activeHikeSnapshot?.snapshot)
                        }
                        activeHomeArea = area
                        coroutineScope.launch { drawerState.close() }
                    },
                    onDebug = {
                        showDebugDialog = true
                    },
                    onQuickGuide = {
                        quickGuideMode = QuickGuideMode.GENERAL
                        showHowToDialog = true
                    },
                    onCreditsLegal = {
                        context.startActivity(PrivacyPolicyActivity.creditsAndLegalIntent(context))
                    },
                    onWhatsNew = {
                        showWhatsNewDialog = true
                        coroutineScope.launch { drawerState.close() }
                    },
                    onMapGpsOffChanged = { enabled -> mapGpsOff = enabled },
                    onWatchEnabledChanged = { enabled ->
                        watchEnabled = enabled
                        PhoneWatchUsage.setEnabled(context, enabled)
                        if (enabled) {
                            viewModel.bindService(context)
                            viewModel.findWatchNodes()
                        } else {
                            viewModel.unbindService(context)
                        }
                    },
                ),
        ) {
            MissionArrivalPickHost(
                state = missionArrivalPick,
                uiState = missionPlanUiState,
                locate = missionPlanViewModel::arrivalNear,
                onComplete = { dayId, arrivalMeters ->
                    missionPlanViewModel.changeDay(dayId) { it.completedAt(arrivalMeters) }
                },
            )
            RetainedMapDestination(
                area = activeHomeArea,
                mapContent = { mapVisible ->
                    mapSaveableState.SaveableStateProvider("phone-map") {
                        CompanionMapScreen(
                            missionLayer = missionLayer,
                            onMissionLongPress = { point, reachMeters ->
                                val stages = missionPlanUiState.tripStages()
                                val dayId = missionLayer?.movableNightAt(stages, point, reachMeters)
                                if (dayId != null && !missionArrivalPick.pickingOnMap) {
                                    missionNightPick.select(dayId, reachMeters)
                                }
                                dayId != null
                            },
                            mapGpsOff = mapGpsOff,
                            isVisible = mapVisible,
                            weatherPointSelection = weatherPointSelection && mapVisible,
                            onWeatherPointSelected = { point, label ->
                                if (weatherPointSelection) {
                                    weatherPointSelection = false
                                    locationWeatherViewModel.controller.load(
                                        WeatherForecastLocation(
                                            point.latitude,
                                            point.longitude,
                                            null,
                                            label?.takeIf(String::isNotBlank)?.take(200)
                                                ?: fileSaveTextResources.getString(R.string.weather_selected_location),
                                        ),
                                    )
                                    activeHomeArea = CompanionHomeArea.ROUTE_WEATHER
                                }
                            },
                            onCancelWeatherPoint = {
                                weatherPointSelection = false
                                activeHomeArea = CompanionHomeArea.ROUTE_WEATHER
                            },
                            gpxSources =
                                routeLibraryUiState.routes.map { route ->
                                    PhoneMapGpxSource(
                                        id = route.id,
                                        displayName = route.displayName,
                                        isRecording = route.isRecording,
                                        libraryKey =
                                            route.sourceExportId?.let {
                                                "export/$it"
                                            } ?: "gpx/${route.id}",
                                    )
                                },
                            initiallyEnabledGpxId = routeLibraryUiState.selectedRouteId,
                            gpxSourcesLoading = routeLibraryUiState.isLoading,
                            pois = mapPois,
                            openedGpxFiles = gpxOpenState.preview,
                            poiSources = phoneMapPoiUiState.sources,
                            onPoiViewportChanged = phoneMapPoiViewModel::onViewportChanged,
                            onPoiVisibilityChanged = phoneMapPoiViewModel::setPoiVisible,
                            onPoiSourceVisibilityChanged = phoneMapPoiViewModel::setSourceVisible,
                            onRenamePoiSource = phoneMapPoiViewModel::renameSource,
                            onDeletePoiSource = phoneMapPoiViewModel::deleteSource,
                            onPoiDataChanged = phoneMapPoiViewModel::refresh,
                            onRenameRoute = routeLibraryViewModel::renameRoute,
                            onDeleteRoute = routeLibraryViewModel::deleteRoute,
                            onRouteSaved = routeLibraryViewModel::refresh,
                            onPlanAcrossDays = { routeId ->
                                pendingMissionRouteDayId = null
                                pendingMissionAdventureRoute = false
                                missionPendingRouteId = routeId ?: routeLibraryUiState.selectedRouteId
                                libraryMapTool = null
                                activeHomeArea = CompanionHomeArea.MISSION_PLAN
                            },
                            onPlannedRouteFinished =
                                when {
                                    pendingMissionRouteDayId != null -> { routeId ->
                                        val dayId = pendingMissionRouteDayId
                                        if (routeId != null && dayId != null) {
                                            missionPlanViewModel.assignRoute(dayId, routeId)
                                        }
                                        pendingMissionRouteDayId = null
                                        libraryMapTool = null
                                        activeHomeArea = CompanionHomeArea.MISSION_PLAN
                                    }
                                    pendingMissionAdventureRoute -> { routeId ->
                                        if (routeId != null) missionPlanViewModel.planAdventureRoute(routeId) {}
                                        pendingMissionAdventureRoute = false
                                        missionPlanShowList = false
                                        libraryMapTool = null
                                        activeHomeArea = CompanionHomeArea.MISSION_PLAN
                                    }
                                    else -> null
                                },
                            onOpenMenu = {
                                weatherPointSelection = false
                                pendingMissionRouteDayId = null
                                pendingMissionAdventureRoute = false
                                if (activeHomeArea == CompanionHomeArea.SETTINGS && PhoneSettingsCloseRequest.consume()) {
                                    settingsReturnToGeneral = false
                                    libraryMapTool = null
                                    activeHomeArea = CompanionHomeArea.MAP
                                    coroutineScope.launch { drawerState.close() }
                                } else if (activeHomeArea == CompanionHomeArea.SETTINGS) {
                                    returnFromSettings()
                                } else {
                                    coroutineScope.launch { drawerState.open() }
                                }
                            },
                            initialTool =
                                when (activeHomeArea) {
                                    CompanionHomeArea.SETTINGS -> contentSettingsTool
                                    CompanionHomeArea.LIBRARY -> MapTool.LIBRARY
                                    CompanionHomeArea.DISCOVER_ROUTES -> MapTool.GPX
                                    CompanionHomeArea.HOME, CompanionHomeArea.ROUTES -> MapTool.HIKE
                                    else -> libraryMapTool
                                },
                            hikeController = hikeController,
                            initialDiscoveryRequest =
                                discoveryMenuRequest.takeIf { activeHomeArea == CompanionHomeArea.DISCOVER_ROUTES },
                            initialToolSettings =
                                activeHomeArea == CompanionHomeArea.SETTINGS &&
                                    contentSettingsTool != MapTool.SETTINGS,
                            libraryHeaderContent = {
                                phoneLibraryHeader(
                                    libraryFilter,
                                    actions =
                                        PhoneLibraryHeaderActions(
                                            searchOpen = librarySearchOpen,
                                            onToggleSearch = { librarySearchOpen = !librarySearchOpen },
                                            menu = libraryHeaderMenu,
                                            onSettings = { tool -> librarySettingsRequest = tool },
                                        ),
                                ) { libraryFilter = it }
                            },
                            libraryContent = { mapState, mapActions ->
                                LaunchedEffect(librarySettingsRequest) {
                                    librarySettingsRequest?.let { tool ->
                                        librarySettingsRequest = null
                                        mapActions.onFeatureSettings(tool)
                                    }
                                }
                                librarySaveableState.SaveableStateProvider("phone-library") {
                                    phoneLibraryScreen(
                                        checkpointsContent = {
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
                                                value = missionPlanViewModel.libraryCheckpoints(missions, days, routes)
                                            }
                                            PhoneHikeCheckpointLibrary(
                                                hikeController,
                                                checkpoints,
                                                onInspectNight = { night ->
                                                    openFromLibraryMission(night.adventure.id) {
                                                        openMissionOnMap(night.adventure, night.day.id)
                                                        missionLibraryNightFocus = night.day.id to "library-night/${System.nanoTime()}"
                                                        mapActions.onOpenTool(MapTool.HIKE)
                                                    }
                                                },
                                            ) { mapActions.onOpenTool(MapTool.HIKE) }
                                        },
                                        routes = routeLibraryUiState,
                                        mapState = mapState,
                                        mapActions = mapActions,
                                        filter = libraryFilter,
                                        searchOpen = librarySearchOpen,
                                        actions =
                                            PhoneLibraryActions(
                                                headerMenu = libraryHeaderMenu,
                                                watchSync = libraryWatchSync,
                                                missions =
                                                    PhoneLibraryMissions(
                                                        missionPlanUiState.adventures,
                                                        missionPlanUiState.libraryDays,
                                                        routeLibraryUiState.routes,
                                                    ) { day, route ->
                                                        openFromLibraryMission(requireNotNull(day.adventureId)) {
                                                            hikeController.openMissionDay(day, route)
                                                            mapActions.onOpenTool(MapTool.HIKE)
                                                        }
                                                    },
                                                onPoiCategoriesVisible = phoneMapPoiViewModel::setCategoriesVisible,
                                                loadCategoryPois = phoneMapPoiViewModel::categoryPois,
                                                onPoiVisible = phoneMapPoiViewModel::setSinglePoiVisible,
                                                onRenameUserPoi = { poi, name ->
                                                    phoneMapPoiViewModel.renameUserPoi(poi, name)
                                                },
                                                onDeleteUserPoi = { poi -> phoneMapPoiViewModel.deleteUserPoi(poi) },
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
                                                    phoneMapPoiViewModel.refresh()
                                                },
                                                onImportGpx = routeLibraryViewModel::importLibraryGpx,
                                                onRenameRoute = routeLibraryViewModel::renameRoute,
                                                onDeleteRoute = routeLibraryViewModel::deleteRoute,
                                                watchKnown =
                                                    rememberPhoneWatchKnown(
                                                        reachableNow = uiState.availableWatches.isNotEmpty(),
                                                        watchEnabled = watchEnabled,
                                                    ),
                                                routeUri = { id ->
                                                    withContext(Dispatchers.IO) {
                                                        runCatching { routeLibraryViewModel.contentUriFor(id) }.getOrNull()
                                                    }
                                                },
                                                guidanceStartingKey = guidanceStartingKey,
                                                guidanceActive =
                                                    phoneGuidanceState.session != null ||
                                                        phoneGuidanceState.message == PhoneGuidanceMessage.LOADING,
                                                onStartGuidance = { item ->
                                                    val started =
                                                        launchGuidance(item.key, {
                                                            val routeInputs =
                                                                when (item) {
                                                                    is PhoneLibraryItem.Gpx -> {
                                                                        val missionDay =
                                                                            missionPlanUiState.selectedDay
                                                                                ?.takeIf {
                                                                                    it.route.id ==
                                                                                        item.route.id
                                                                                }
                                                                        val uri =
                                                                            missionDay?.let { selected ->
                                                                                routeLibraryViewModel
                                                                                    .contentUriFor(
                                                                                        selected.day,
                                                                                    )
                                                                            }
                                                                                ?: routeLibraryViewModel.contentUriFor(
                                                                                    item.route.id,
                                                                                )
                                                                        val parsed =
                                                                            uri?.let { source ->
                                                                                context.contentResolver
                                                                                    .openInputStream(source)
                                                                                    ?.use(
                                                                                        CompanionGpxRouteParser::parse,
                                                                                    )
                                                                            }
                                                                                ?: error(
                                                                                    fileSaveTextResources.getString(
                                                                                        R.string.library_gpx_unavailable,
                                                                                    ),
                                                                                )
                                                                        Triple(
                                                                            item.route.displayName,
                                                                            parsed.points,
                                                                            missionDay?.day?.startDistanceMeters
                                                                                ?: 0.0,
                                                                        )
                                                                    }
                                                                    is PhoneLibraryItem.FolderGpx ->
                                                                        Triple(
                                                                            item.item.displayName,
                                                                            item.item.track.points,
                                                                            0.0,
                                                                        )
                                                                    is PhoneLibraryItem.ReceivedGpx -> {
                                                                        val parsed =
                                                                            item.file
                                                                                .inputStream()
                                                                                .use(
                                                                                    CompanionGpxRouteParser::parse,
                                                                                )
                                                                        Triple(item.title, parsed.points, 0.0)
                                                                    }
                                                                    else ->
                                                                        error(
                                                                            fileSaveTextResources.getString(
                                                                                R.string.phone_guidance_route_unavailable,
                                                                            ),
                                                                        )
                                                                }
                                                            require(routeInputs.second.size >= 2) {
                                                                fileSaveTextResources.getString(R.string.phone_guidance_route_unavailable)
                                                            }
                                                            val general = PhoneGeneralSettingsPreferences(context).load()
                                                            val gpx = PhoneMapGpxSettingsPreferences(context).load()
                                                            PhoneGuidanceRouteDraft(
                                                                trackId = item.key,
                                                                trackTitle = routeInputs.first,
                                                                points = routeInputs.second,
                                                                routeOffsetMeters = routeInputs.third,
                                                                activityProfile = general.activityProfile.storageValue,
                                                                etaConfig = phoneGuidanceEtaConfig(gpx, general),
                                                            )
                                                        }) {
                                                            hikeController.selectToday()
                                                            mapActions.onOpenTool(MapTool.HIKE)
                                                        }
                                                    if (started && item is PhoneLibraryItem.Gpx) routeLibraryViewModel.selectRoute(item.route.id)
                                                },
                                                onUseRoute = { id ->
                                                    hikeController.useLibraryRoute(id)
                                                    routeLibraryViewModel.selectRoute(id)
                                                    mapActions.onOpenTool(MapTool.HIKE)
                                                },
                                                onOpenMapTools = mapActions.onOpenTool,
                                                onOpenSettings = mapActions.onFeatureSettings,
                                                onMapAction = { action ->
                                                    when (action) {
                                                        MapLibraryAction.ADD_POI -> mapActions.onAddPoi()
                                                        MapLibraryAction.IMPORT_MAP -> mapActions.maps.onImportMap()
                                                        MapLibraryAction.DOWNLOAD_BUNDLE ->
                                                            mapActions
                                                                .onOpenBundleDownload()
                                                    }
                                                },
                                                onSendGpx = { id ->
                                                    coroutineScope.launch {
                                                        val uri =
                                                            withContext(Dispatchers.IO) {
                                                                runCatching { routeLibraryViewModel.contentUriFor(id) }.getOrNull()
                                                            }
                                                        if (uri == null) {
                                                            Toast
                                                                .makeText(
                                                                    context,
                                                                    R.string.library_gpx_unavailable,
                                                                    Toast.LENGTH_SHORT,
                                                                ).show()
                                                        } else {
                                                            viewModel.selectFilesForTransfer(context, listOf(uri))
                                                            activeHomeArea = CompanionHomeArea.SEND_TO_WATCH
                                                        }
                                                    }
                                                },
                                                onFilterChanged = { libraryFilter = it },
                                            ),
                                    )
                                }
                                libraryWatchSync?.let { phoneWatchActivitySyncHost(it) }
                            },
                            hikeHeaderAction = {
                                PhoneHikeTabRow(
                                    hikeController,
                                    PhoneHikeTabActions(
                                        onOpenAsToday = {
                                            pickGpxForHikeTab = false
                                            showGpxPicker = true
                                        },
                                        onOpenNewTab = {
                                            pickGpxForHikeTab = true
                                            showGpxPicker = true
                                        },
                                        onImport = routeLibraryViewModel::importRoute,
                                        importing = routeLibraryUiState.isImporting,
                                    ),
                                )
                            },
                            hikeContent = hikeContent@{
                                missionTabId?.let { adventureId ->
                                    MissionTripPanel(
                                        uiState = missionPlanUiState,
                                        missionAdventureId = adventureId,
                                        selectedDayId = missionTabDayId,
                                        actions =
                                            MissionTripActions(
                                                onSelectDay = {
                                                    missionLibraryNightFocus = null
                                                    missionTabDayId = it
                                                },
                                                onOpenDay = hikeController::openMissionDay,
                                                onMoveNight = { dayId, gpxEndMeters ->
                                                    missionNightMoveSaving = true
                                                    missionPlanViewModel.changeDay(dayId) { day ->
                                                        day.toUpdate().copy(endDistanceMeters = gpxEndMeters)
                                                    }
                                                },
                                                onPreviewNight = { preview ->
                                                    if (preview != null || !missionNightMoveSaving) {
                                                        missionNightPreview = preview
                                                    }
                                                },
                                                onMarkDone = missionArrivalPick::begin,
                                                onReopenDay = { dayId ->
                                                    missionPlanViewModel.changeDay(dayId) { day ->
                                                        day.toUpdate().copy(completed = false)
                                                    }
                                                },
                                                onRebalance = missionPlanViewModel::rebalanceRemainingDays,
                                                onRemoveDay = missionPlanViewModel::removeDay,
                                                onOpenPlan = {
                                                    missionPlanShowList = false
                                                    activeHomeArea = CompanionHomeArea.MISSION_PLAN
                                                },
                                                onUseAdventure = { missionPlanViewModel.selectAdventure(adventureId) },
                                            ),
                                        arrivalPick = missionArrivalPick,
                                        nightPick = missionNightPick,
                                    )
                                    return@hikeContent
                                }
                                CompanionTodayHikeContent(
                                    hikeController = hikeController,
                                    start =
                                        PhoneHikeStartAction(guidanceStartingKey) { route ->
                                            launchGuidance(route.trackId, { phoneHikeGuidanceDraft(route) }) {}
                                        },
                                    libraryState = routeLibraryUiState,
                                    missionPlanUiState = missionPlanUiState,
                                    watchEnabled = watchEnabled,
                                    callbacks =
                                        PhoneHikeTabCallbacks(
                                            onSendRoute = sendHikeRouteToWatch,
                                            onSendFile = { file ->
                                                viewModel.selectFilesForTransfer(context, listOf(file.uri()))
                                                activeHomeArea = CompanionHomeArea.SEND_TO_WATCH
                                            },
                                            onPlanMission = { source, request, startTime ->
                                                missionPlanViewModel.createAdventureFromRoute(
                                                    source,
                                                    missionAdventureUpdateForRoute(
                                                        request.name,
                                                        request.startDate,
                                                        request.days,
                                                        startTime,
                                                        request.stageSplit,
                                                    ),
                                                ) { adventure ->
                                                    if (source is MissionRouteSource.File) routeLibraryViewModel.refresh()
                                                    openMissionOnMap(adventure, null)
                                                }
                                            },
                                            onMissionOverview = { adventureId ->
                                                missionPlanUiState.adventures
                                                    .firstOrNull { it.id == adventureId }
                                                    ?.let { openMissionOnMap(it, null) }
                                            },
                                            // Done opens the Mission tab on that day, where the "day done" dialog
                                            // can also pick the real stop on the map.
                                            onMissionDayDone = { adventureId, dayId ->
                                                missionPlanUiState.adventures
                                                    .firstOrNull { it.id == adventureId }
                                                    ?.let { adventure ->
                                                        openMissionOnMap(adventure, dayId)
                                                        missionArrivalPick.begin(dayId)
                                                    }
                                            },
                                            onReopenMissionDay = { dayId ->
                                                missionPlanViewModel.changeDay(dayId) { day ->
                                                    day.toUpdate().copy(completed = false)
                                                }
                                            },
                                        ),
                                )
                            },
                            navigation =
                                MapNavigationActions(
                                    onOpenSettings = { tool ->
                                        contentSettingsTool = tool
                                        settingsReturnToGeneral = true
                                    },
                                    onMapLegend = { views ->
                                        mapLegendViews = views
                                        activeHomeArea = CompanionHomeArea.MAP_LEGEND
                                    },
                                ),
                        )
                    }
                },
                pageModifier =
                    Modifier
                        .fillMaxSize()
                        .then(
                            if (
                                activeHomeArea in
                                setOf(
                                    CompanionHomeArea.MAP,
                                    CompanionHomeArea.LIBRARY,
                                    CompanionHomeArea.SETTINGS,
                                    CompanionHomeArea.HOME,
                                    CompanionHomeArea.ROUTES,
                                    CompanionHomeArea.DISCOVER_ROUTES,
                                )
                            ) {
                                Modifier
                            } else {
                                Modifier.padding(adaptive.pagePadding)
                            },
                        ),
            ) {
                when (activeHomeArea) {
                    CompanionHomeArea.ROUTE_WEATHER -> {
                        var weatherHistoryVersion by remember { mutableIntStateOf(0) }
                        val savedForecasts by produceState(
                            emptyList<WeatherForecast>(),
                            locationWeatherState.weather.forecast,
                            weatherHistoryVersion,
                        ) {
                            value = locationWeatherViewModel.savedForecasts()
                        }
                        // Reopening Weather keeps what it last showed; with nothing to show (first visit,
                        // or after the app restarted) it opens the newest saved forecast.
                        val showsNothing =
                            !locationWeatherState.isLocating &&
                                locationWeatherState.location == null &&
                                locationWeatherState.weather.forecast == null &&
                                locationWeatherState.weather.message == null
                        LaunchedEffect(savedForecasts, showsNothing) {
                            val newest = savedForecasts.firstOrNull()
                            if (showsNothing && newest != null) {
                                locationWeatherViewModel.controller.showSaved(newest)
                            }
                        }
                        val currentWeatherRequest =
                            rememberCurrentWeatherRequest { granted ->
                                if (granted) {
                                    locationWeatherViewModel.controller.current()
                                } else {
                                    locationWeatherViewModel.controller.locationDenied()
                                }
                            }
                        LifecycleStartEffect(locationWeatherViewModel) {
                            onStopOrDispose { locationWeatherViewModel.controller.cancel() }
                        }
                        // Before a place is chosen nothing is selected; asking for Here names it while locating.
                        val askedForHere =
                            locationWeatherState.isLocating || locationWeatherState.weather.message != null
                        routeWeatherScreen(
                            state =
                                RouteWeatherScreenState(
                                    placeLabel =
                                        locationWeatherState.location?.label
                                            ?: fileSaveTextResources
                                                .getString(R.string.weather_current_location)
                                                .takeIf { askedForHere },
                                    isLocating = locationWeatherState.isLocating,
                                    isSavedSnapshot = locationWeatherState.isSavedSnapshot,
                                    savedForecasts = savedForecasts,
                                    weather = locationWeatherState.weather,
                                ),
                            onBack = returnToMapMenu,
                            onChooseSource = { source ->
                                when (source) {
                                    WeatherSource.HERE -> currentWeatherRequest()
                                    WeatherSource.MAP -> {
                                        weatherPointSelection = true
                                        libraryMapTool = null
                                        activeHomeArea = CompanionHomeArea.MAP
                                    }
                                }
                            },
                            historyActions =
                                WeatherHistoryActions(
                                    onOpen = { forecast ->
                                        locationWeatherViewModel.controller.showSaved(forecast)
                                    },
                                    onClear = {
                                        coroutineScope.launch {
                                            val cleared = locationWeatherViewModel.clearSavedForecasts()
                                            if (cleared && locationWeatherState.isSavedSnapshot) {
                                                locationWeatherViewModel.controller.clear()
                                            }
                                            if (!cleared) {
                                                Toast
                                                    .makeText(
                                                        context,
                                                        R.string.route_weather_clear_history_failed,
                                                        Toast.LENGTH_LONG,
                                                    ).show()
                                            }
                                            weatherHistoryVersion += 1
                                        }
                                    },
                                ),
                            onLoadWeather = { forceRefresh ->
                                val location = locationWeatherState.location
                                if (location == null) {
                                    currentWeatherRequest()
                                } else {
                                    locationWeatherViewModel.controller.load(location, forceRefresh)
                                }
                            },
                        )
                    }

                    CompanionHomeArea.MISSION_PLAN -> {
                        MissionPlanScreen(
                            uiState = missionPlanUiState,
                            routes = routeLibraryUiState.routes,
                            onBack = returnToMapMenu,
                            onSaveAdventure = missionPlanViewModel::saveAdventure,
                            onSelectAdventure = missionPlanViewModel::selectAdventure,
                            onAddBlankDay = missionPlanViewModel::addBlankDay,
                            onAssignRoute = missionPlanViewModel::assignRoute,
                            onImportRoute = { dayId, uri ->
                                missionPlanViewModel.importDayRoute(dayId, uri, routeLibraryViewModel::refresh)
                            },
                            onCreateRoute = { dayId ->
                                pendingMissionAdventureRoute = false
                                pendingMissionRouteDayId = dayId
                                libraryMapTool = MapTool.GPX_TOOLS
                                activeHomeArea = CompanionHomeArea.MAP
                            },
                            onSetToday = { dayUi ->
                                hikeController.setMissionDay(dayUi)
                                libraryMapTool = MapTool.HIKE
                                missionPlanViewModel.selectDay(dayUi.day.id)
                                routeLibraryViewModel.selectRoute(dayUi.route.id)
                                activeHomeArea = CompanionHomeArea.MAP
                            },
                            onChangeDay = missionPlanViewModel::changeDay,
                            onMoveDay = missionPlanViewModel::moveDay,
                            onRemoveDay = missionPlanViewModel::removeDay,
                            onLoadDayWeather = missionPlanViewModel::loadDayWeather,
                            onRetry = missionPlanViewModel::refresh,
                            // The adventure stays on screen; "Plan on map" opens it on the map when wanted.
                            onPlanAdventureRoute = { routeId -> missionPlanViewModel.planAdventureRoute(routeId) {} },
                            onImportAdventureRoute = { uri ->
                                missionPlanViewModel.importAdventureRoute(uri, routeLibraryViewModel::refresh)
                            },
                            onCreateAdventureRoute = {
                                pendingMissionRouteDayId = null
                                pendingMissionAdventureRoute = true
                                libraryMapTool = MapTool.GPX_TOOLS
                                activeHomeArea = CompanionHomeArea.MAP
                            },
                            showAdventureList = missionPlanShowList,
                            onShowAdventureListChange = { missionPlanShowList = it },
                            pendingRouteId = missionPendingRouteId,
                            onPendingRouteConsumed = { missionPendingRouteId = null },
                            onLoadAllWeather = missionPlanViewModel::loadAllWeather,
                            onDuplicateAdventure = missionPlanViewModel::duplicateAdventure,
                            onDeleteAdventure = missionPlanViewModel::deleteAdventure,
                            onDeleteAdventures = missionPlanViewModel::deleteAdventures,
                            onShareAdventures = { ids, onReady ->
                                coroutineScope.launch {
                                    val share =
                                        runCatching {
                                            withContext(Dispatchers.IO) {
                                                MissionAdventureShareExporter(context.applicationContext).export(ids)
                                            }
                                        }.onFailure { if (it is CancellationException) throw it }
                                            .getOrNull()
                                    onReady(share)
                                }
                            },
                            onOpenOnMap = openMissionOnMap,
                            onOpenDayHike = { dayUi ->
                                hikeController.openMissionDay(dayUi)
                                libraryMapTool = MapTool.HIKE
                                activeHomeArea = CompanionHomeArea.MAP
                            },
                            onMarkDayDone = { dayId ->
                                missionPlanUiState.selectedAdventure?.let { openMissionOnMap(it, dayId) }
                                missionArrivalPick.begin(dayId)
                            },
                            onInsertDayOff = missionPlanViewModel::insertDayOff,
                            onCreateAdventureWithRoute = { update, routeId ->
                                missionPlanViewModel.createAdventureFromRoute(
                                    MissionRouteSource.Library(routeId),
                                    update,
                                ) {}
                            },
                            onImportGpx = { uri, done ->
                                missionPlanViewModel.importLibraryRoute(uri) { route ->
                                    routeLibraryViewModel.refresh()
                                    done(route)
                                }
                            },
                            onClose = {
                                libraryMapTool = null
                                activeHomeArea = CompanionHomeArea.MAP
                                coroutineScope.launch { drawerState.snapTo(DrawerValue.Closed) }
                            },
                        )
                    }

                    CompanionHomeArea.LIVE_HIKE -> {
                        val onSyncEnabledChanged: (Boolean) -> Unit = { enabled ->
                            viewModel.setLiveHikeSyncEnabled(context, enabled)
                        }
                        val runningUpdate =
                            activeHikeSnapshot?.takeIf { it.snapshot.phase != ActiveHikePhase.IDLE }
                                ?: endedRecording?.last
                        runningUpdate?.let { update ->
                            val activeMissionDay =
                                missionPlanUiState.selectedDay?.takeIf { dayUi ->
                                    dayUi.matchesActiveHike(update.snapshot)
                                }
                            val weather =
                                activeMissionDay?.let { dayUi ->
                                    missionPlanUiState.weatherByDayId[dayUi.day.id]
                                        ?.takeIf { state ->
                                            state.plannedDate == dayUi.day.plannedDate &&
                                                state.plannedStartTime == dayUi.day.plannedStartTime
                                        }
                                }
                            LiveHikeDashboardScreen(
                                update = update,
                                endedRecording =
                                    endedRecording?.let { LiveWatchEndedRecording(it, viewModel::clearEndedRecording) },
                                weather = activeMissionDay?.liveHikeWeatherContext(weather),
                                onLoadWeather =
                                    activeMissionDay?.let { dayUi ->
                                        { forceRefresh ->
                                            missionPlanViewModel.loadDayWeather(dayUi.day.id, forceRefresh)
                                        }
                                    },
                                onSyncEnabledChanged = onSyncEnabledChanged,
                                onBack = returnToMapMenu,
                            )
                        } ?: LiveHikeDashboardWaitingScreen(
                            syncEnabled = liveHikeSyncEnabled,
                            watchIdle = liveHikeSyncEnabled && activeHikeSnapshot != null,
                            onSyncEnabledChanged = onSyncEnabledChanged,
                            onBack = returnToMapMenu,
                        )
                    }

                    CompanionHomeArea.LIVE_TRACKING -> {
                        LiveTrackingScreen(
                            onBack = returnToMapMenu,
                            onOpenQuickGuide = {
                                quickGuideMode = QuickGuideMode.LIVE_TRACKING
                                showHowToDialog = true
                            },
                            lastTransferGpxUri = lastTransferGpx?.first,
                            lastTransferGpxName = lastTransferGpx?.second.orEmpty(),
                        )
                    }

                    CompanionHomeArea.MAP,
                    CompanionHomeArea.LIBRARY,
                    CompanionHomeArea.SETTINGS,
                    CompanionHomeArea.HOME,
                    CompanionHomeArea.ROUTES,
                    CompanionHomeArea.DISCOVER_ROUTES,
                    -> Unit

                    CompanionHomeArea.MAP_LEGEND -> {
                        CompanionMapLegendScreen(
                            adaptive = adaptive,
                            selectedThemeLegend = selectedThemeLegend,
                            mapViews =
                                mapLegendViews.map { view ->
                                    val themeLabel = view.themeId?.let { PhoneOfflineThemeCatalog.themeFor(it).label }
                                    view.label to
                                        ThemeLegendSource(
                                            label = view.sourceLabel,
                                            links =
                                                themeLegendSources
                                                    .firstOrNull { it.label == themeLabel }
                                                    ?.links
                                                    .orEmpty(),
                                        )
                                },
                            themeLegendSources = themeLegendSources,
                            showThemeLegendMenu = showThemeLegendMenu,
                            onShowThemeLegendMenuChange = { showThemeLegendMenu = it },
                            onThemeLegendSelected = { selectedThemeLegend = it },
                            onOpenLink = { openCompanionUrl(context, it) },
                            onOpenHelp = {
                                quickGuideMode = QuickGuideMode.MAP_LEGEND
                                showHowToDialog = true
                            },
                            onBack = { activeHomeArea = CompanionHomeArea.MAP },
                        )
                    }

                    CompanionHomeArea.SEND_TO_WATCH -> {
                        Row(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = adaptive.helpIconButtonSize),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            FilledTonalIconButton(
                                onClick = returnToMapMenu,
                                modifier = Modifier.size(adaptive.helpIconButtonSize),
                                colors = companionTonalIconButtonColors(),
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription =
                                        stringResource(R.string.common_back_to_home_content_description),
                                    modifier = Modifier.size(adaptive.helpIconSize),
                                )
                            }
                            Text(
                                text = stringResource(R.string.transfer_title_send_to_watch),
                                style =
                                    if (isCompactScreen) {
                                        MaterialTheme.typography.titleSmall
                                    } else {
                                        MaterialTheme.typography.headlineSmall
                                    },
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            FilledTonalIconButton(
                                onClick = {
                                    quickGuideMode = QuickGuideMode.TRANSFER
                                    showHowToDialog = true
                                },
                                modifier = Modifier.size(adaptive.helpIconButtonSize),
                                colors = companionTonalIconButtonColors(),
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.MenuBook,
                                    contentDescription =
                                        stringResource(R.string.common_quick_guide_content_description),
                                    modifier = Modifier.size(adaptive.helpIconSize),
                                )
                            }
                        }

                        if (showManagePhoneFilesDialog) {
                            ManagePhoneFilesDialog(
                                context = context,
                                viewModel = viewModel,
                                uiState = uiState,
                                uiLocked = uiLocked,
                                isLoadingPhoneStoredFiles = isLoadingPhoneStoredFiles,
                                isClearingPhoneStoredFiles = isClearingPhoneStoredFiles,
                                onIsClearingPhoneStoredFilesChange = { isClearingPhoneStoredFiles = it },
                                phoneStoredFilesSummary = phoneStoredFilesSummary,
                                onRefreshRequested = { phoneStoredFilesRefreshToken += 1 },
                                onDismiss = { showManagePhoneFilesDialog = false },
                                coroutineScope = coroutineScope,
                            )
                        }

                        Spacer(modifier = Modifier.height(adaptive.titleGap))

                        Box(
                            modifier =
                                Modifier
                                    .weight(1f)
                                    .fillMaxWidth(),
                        ) {
                            Column(
                                modifier =
                                    if (enablePageScroll) {
                                        Modifier
                                            .fillMaxWidth()
                                            .verticalScroll(pageScrollState)
                                            .padding(end = 10.dp)
                                    } else {
                                        Modifier.fillMaxWidth()
                                    },
                            ) {
                                FilePickerDownloadSection(
                                    context = context,
                                    adaptive = adaptive,
                                    uiLocked = uiLocked,
                                    hasNotificationPermission = hasNotificationPermission,
                                    hasBluetoothConnectPermission = hasBluetoothConnectPermission,
                                    canRefreshLastRefuges = canRefreshLastRefuges,
                                    canRefreshLastRouting = canRefreshLastRouting,
                                    mapDownloadSources = mapDownloadSources,
                                    showMapSourcesMenu = showMapSourcesMenu,
                                    onShowMapSourcesMenuChange = { showMapSourcesMenu = it },
                                    showRefugesMenu = showRefugesMenu,
                                    onShowRefugesMenuChange = { showRefugesMenu = it },
                                    showRoutingMenu = showRoutingMenu,
                                    onShowRoutingMenuChange = { showRoutingMenu = it },
                                    onRequestMissingPermissions = requestMissingPermissions,
                                    onShowManagePhoneFiles = { showManagePhoneFilesDialog = true },
                                    onShowRefugesDialog = { showRefugesDialog = true },
                                    onShowRoutingDialog = { showRoutingDialog = true },
                                    onRefreshLastRefuges = {
                                        viewModel.refreshLastRefuges(
                                            context = context,
                                            appendToSelection = true,
                                        )
                                    },
                                    onRefreshLastRouting = {
                                        viewModel.refreshLastRouting(
                                            context = context,
                                            appendToSelection = true,
                                        )
                                    },
                                )

                                Spacer(modifier = Modifier.height(adaptive.sectionGap))

                                SectionCard(
                                    title = stringResource(R.string.transfer_section_select_files_title),
                                    headerAction = {
                                        TextButton(
                                            onClick = { viewModel.clearSelectedFiles() },
                                            enabled = uiState.selectedFileUris.isNotEmpty() && !uiLocked,
                                        ) {
                                            Text(stringResource(R.string.common_action_clear))
                                        }
                                    },
                                    modifier =
                                        if (useCompactPageLayout) {
                                            Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 120.dp)
                                        } else {
                                            Modifier.fillMaxWidth()
                                        },
                                ) {
                                    Column(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
                                    ) {
                                        Button(
                                            onClick = { multiPickerLauncher.launch(arrayOf("*/*")) },
                                            enabled = !uiLocked,
                                            modifier = Modifier.fillMaxWidth(),
                                        ) {
                                            Text(stringResource(R.string.transfer_action_select_files))
                                        }
                                        SelectedFilesCompactSummary(
                                            fileNames = uiState.selectedFileDisplayNames,
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(adaptive.sectionGap))

                                SectionCard(
                                    title = stringResource(R.string.transfer_section_select_watch_title),
                                    headerAction = {
                                        IconButton(
                                            onClick = { viewModel.findWatchNodes() },
                                            enabled = !uiLocked,
                                            modifier = Modifier.size(48.dp),
                                        ) {
                                            Icon(
                                                Icons.Default.Refresh,
                                                contentDescription =
                                                    stringResource(
                                                        R.string.common_refresh_watch_list_content_description,
                                                    ),
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                    },
                                    modifier =
                                        if (useCompactPageLayout) {
                                            Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 110.dp)
                                        } else {
                                            Modifier.fillMaxWidth()
                                        },
                                ) {
                                    Column(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                    ) {
                                        if (uiState.availableWatches.isEmpty()) {
                                            Text(
                                                stringResource(R.string.transfer_no_watches_found),
                                                style = MaterialTheme.typography.bodySmall,
                                            )
                                        } else {
                                            Column(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                            ) {
                                                uiState.availableWatches.forEach { watch ->
                                                    val isSelected = uiState.selectedWatch?.id == watch.id
                                                    Button(
                                                        onClick = { viewModel.onWatchSelected(context, watch) },
                                                        enabled = !uiLocked,
                                                        modifier = Modifier.fillMaxWidth(),
                                                        colors =
                                                            ButtonDefaults.buttonColors(
                                                                containerColor =
                                                                    if (isSelected) {
                                                                        Color(0xFF4CAF50)
                                                                    } else {
                                                                        MaterialTheme.colorScheme.primary
                                                                    },
                                                            ),
                                                    ) {
                                                        Text(
                                                            text = watch.displayName,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis,
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(adaptive.sectionGap))

                                FilePickerTransferSection(
                                    adaptive = adaptive,
                                    uiState = uiState,
                                    uiLocked = uiLocked,
                                    isAllowedSelection = isAllowedSelection,
                                    transferSessionActive = transferSessionActive,
                                    cancellingTransfer = cancellingTransfer,
                                    waitingForReconnect = waitingForReconnect,
                                    debugCaptureState = debugCaptureState,
                                    onSend = { viewModel.sendFiles(context) },
                                    onResume = { viewModel.resumeTransfer() },
                                    onPause = { viewModel.pauseTransfer() },
                                    onCancelRequested = { showCancelDialog = true },
                                )

                                Spacer(modifier = Modifier.height(adaptive.sectionGap))

                                FilePickerHistorySection(
                                    adaptive = adaptive,
                                    uiState = uiState,
                                    historyListState = historyListState,
                                    onClearHistory = { viewModel.clearHistory() },
                                )
                            }
                            if (enablePageScroll) {
                                PageScrollbar(
                                    scrollState = pageScrollState,
                                    modifier =
                                        Modifier
                                            .align(Alignment.CenterEnd)
                                            .fillMaxHeight(),
                                )
                            }
                        }
                    }
                }

                PhoneGpxOpenHost(
                    poiModel = phoneMapPoiViewModel,
                    watch =
                        PhoneGpxOpenWatch(
                            isKnown =
                                rememberPhoneWatchKnown(
                                    reachableNow = uiState.availableWatches.isNotEmpty(),
                                    watchEnabled = watchEnabled,
                                ),
                            available = uiState.availableWatches,
                            selected = uiState.selectedWatch,
                            isBusy = transferSessionActive,
                        ),
                    actions =
                        PhoneGpxOpenHostActions(
                            onShowMap = {
                                libraryMapTool = null
                                activeHomeArea = CompanionHomeArea.MAP
                            },
                            onOpenLibrary = { filter ->
                                libraryFilter = filter
                                activeHomeArea = CompanionHomeArea.LIBRARY
                            },
                            onSelectWatch = { watch -> viewModel.onWatchSelected(context, watch) },
                            onSend = { files, watch, extractWaypoints ->
                                viewModel.sendOpenedGpx(context, files.map { it.uri }, watch, extractWaypoints)
                                activeHomeArea = CompanionHomeArea.SEND_TO_WATCH
                            },
                        ),
                )

                if (showDebugDialog) {
                    DebugCaptureDialog(
                        context = context,
                        viewModel = viewModel,
                        debugCaptureState = debugCaptureState,
                        onDismiss = { showDebugDialog = false },
                    )
                }

                if (showWelcomeSheet) {
                    CompanionWelcomeSheet(
                        onDismiss = {
                            markCompanionWelcomeDismissed(context)
                            showWelcomeSheet = false
                        },
                    )
                } else if (showHowToDialog) {
                    FilePickerQuickGuideDialog(
                        adaptive = adaptive,
                        mode = quickGuideMode,
                        onDismiss = { showHowToDialog = false },
                    )
                }

                if (showWhatsNewDialog) {
                    WhatsNewDialog(onDismiss = { showWhatsNewDialog = false })
                }

                if (showCancelDialog) {
                    CancelTransferDialog(
                        onConfirm = {
                            viewModel.cancelTransfer()
                            showCancelDialog = false
                        },
                        onDismiss = { showCancelDialog = false },
                    )
                }

                if (showRefugesDialog) {
                    RefugesImportDialog(
                        context = context,
                        adaptive = adaptive,
                        viewModel = viewModel,
                        uiState = uiState,
                        isImportingRefuges = isImportingRefuges,
                        poiImportProgress = poiImportProgress,
                        lastRefugesRequest = lastRefugesRequest,
                        refugesRegionPresets = refugesRegionPresets,
                        useDetailedRefugesRegionPresets = useDetailedRefugesRegionPresets,
                        onUseDetailedRefugesRegionPresetsChange = { enabled ->
                            viewModel.setUseDetailedRefugesRegionPresets(context, enabled)
                        },
                        watchInstalledMaps = watchInstalledMaps,
                        watchInstalledCoverageAreas = watchInstalledCoverageAreas,
                        isLoadingWatchInstalledMaps = isLoadingWatchInstalledMaps,
                        watchInstalledMapsStatusMessage = watchInstalledMapsStatusMessage,
                        lastImportedPoiFile = lastImportedPoiFile,
                        saveGeneratedFilesOnPhone = saveGeneratedFilesOnPhone,
                        onDismiss = { showRefugesDialog = false },
                    )
                }

                if (showRoutingDialog) {
                    RoutingDownloadDialog(
                        context = context,
                        adaptive = adaptive,
                        viewModel = viewModel,
                        uiState = uiState,
                        isDownloadingRouting = isDownloadingRouting,
                        routingDownloadProgress = routingDownloadProgress,
                        watchInstalledMaps = watchInstalledMaps,
                        watchInstalledCoverageAreas = watchInstalledCoverageAreas,
                        isLoadingWatchInstalledMaps = isLoadingWatchInstalledMaps,
                        watchInstalledMapsStatusMessage = watchInstalledMapsStatusMessage,
                        lastRoutingDownloadedFiles = lastRoutingDownloadedFiles,
                        saveGeneratedFilesOnPhone = saveGeneratedFilesOnPhone,
                        onDismiss = { showRoutingDialog = false },
                    )
                }
            }
        }
    }
}

@Composable
private fun SelectedFilesCompactSummary(
    fileNames: List<String>,
    modifier: Modifier = Modifier,
) {
    var showAllFiles by remember { mutableStateOf(false) }

    if (fileNames.isEmpty()) {
        Text(
            text = stringResource(R.string.transfer_no_file_selected),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = modifier,
        )
        return
    }

    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = themeTransferDisplayLabel(fileNames.first()),
            style = MaterialTheme.typography.bodySmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (fileNames.size > 1) {
            TextButton(
                onClick = { showAllFiles = true },
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
            ) {
                Text(
                    pluralStringResource(
                        R.plurals.transfer_additional_files,
                        fileNames.size - 1,
                        fileNames.size - 1,
                    ),
                )
            }
        }
    }

    if (showAllFiles) {
        val scrollState = rememberScrollState()
        AlertDialog(
            onDismissRequest = { showAllFiles = false },
            title = {
                Text(
                    pluralStringResource(
                        R.plurals.transfer_selected_files_title,
                        fileNames.size,
                        fileNames.size,
                    ),
                )
            },
            text = {
                Box(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .heightIn(max = 320.dp),
                ) {
                    Column(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .verticalScroll(scrollState)
                                .padding(end = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        fileNames.forEachIndexed { index, fileName ->
                            Text(
                                text =
                                    stringResource(
                                        R.string.transfer_selected_file_row,
                                        index + 1,
                                        themeTransferDisplayLabel(fileName),
                                    ),
                                style = MaterialTheme.typography.bodySmall,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    if (scrollState.maxValue > 0) {
                        PageScrollbar(
                            scrollState = scrollState,
                            modifier =
                                Modifier
                                    .align(Alignment.CenterEnd)
                                    .fillMaxHeight(),
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAllFiles = false }) {
                    Text(stringResource(R.string.common_action_close))
                }
            },
        )
    }
}

@Composable
private fun CompanionTodayHikeContent(
    hikeController: PhoneHikeViewModel,
    start: PhoneHikeStartAction,
    libraryState: RouteLibraryUiState,
    missionPlanUiState: MissionPlanUiState,
    watchEnabled: Boolean,
    callbacks: PhoneHikeTabCallbacks,
) {
    val hike by hikeController.state.collectAsState()
    var planningMission by remember { mutableStateOf(false) }
    val watchTarget =
        remember(hike.model, libraryState.routes, missionPlanUiState.days) {
            hike.model?.let { model ->
                phoneHikeWatchTarget(
                    model.tabSection(),
                    libraryState.routes,
                    missionPlanUiState.days.map(MissionPlanDayUi::day),
                )
            }
        }
    // A GPX from the folder picked in storage, or one received from the watch, gets the same actions.
    val gpxFile =
        remember(hike.model) {
            hike.model
                ?.route
                ?.trackId
                ?.let(::phoneHikeGpxFile)
        }
    val missionDay = watchTarget?.day
    // Read when Create is tapped, so a received copy's export id matches the file at that moment.
    val missionSource: (() -> MissionRouteSource)? =
        when {
            missionDay != null -> null
            watchTarget != null -> {
                { MissionRouteSource.Library(watchTarget.routeId) }
            }
            gpxFile != null -> {
                { gpxFile.missionSource() }
            }
            else -> null
        }
    PhoneHikeWorkspace(
        hikeController,
        start,
        PhoneHikeRouteActions(
            sendToWatch =
                phoneHikeSendToWatchState(
                    watchEnabled,
                    hasGpx = watchTarget != null || gpxFile != null,
                    preparing = missionPlanUiState.isPreparingTransfer,
                ),
            onSendToWatch = {
                when {
                    watchTarget != null -> callbacks.onSendRoute(watchTarget)
                    gpxFile != null -> callbacks.onSendFile(gpxFile)
                }
            },
            onPlanMission =
                missionSource?.let { source ->
                    { request ->
                        planningMission = true
                        callbacks.onPlanMission(source(), request, hike.plan?.startTime)
                    }
                },
            onMissionOverview = missionDay?.adventureId?.let { id -> { callbacks.onMissionOverview(id) } },
            missionDayDone =
                missionDay?.takeUnless { it.isRestDay }?.let { day ->
                    val adventureId = day.adventureId
                    PhoneHikeMissionDayDone(day.completed) {
                        when {
                            day.completed -> callbacks.onReopenMissionDay(day.id)
                            adventureId != null -> callbacks.onMissionDayDone(adventureId, day.id)
                        }
                    }
                },
        ),
    ) {
        if (libraryState.isImporting) LinearProgressIndicator(Modifier.fillMaxWidth())
        libraryState.message?.takeIf(String::isNotBlank)?.let {
            Text(it, color = MaterialTheme.colorScheme.error)
        }
        if (planningMission) {
            missionPlanUiState.message?.takeIf(String::isNotBlank)?.let {
                Text(it, color = MaterialTheme.colorScheme.error)
            }
        }
    }
}

@Composable
private fun companionTonalIconButtonColors() =
    IconButtonDefaults.filledTonalIconButtonColors(
        containerColor = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
    )

@Composable
private fun CompanionMapLegendScreen(
    adaptive: CompanionAdaptiveSpec,
    selectedThemeLegend: ThemeLegendSource,
    mapViews: List<Pair<String, ThemeLegendSource>>,
    themeLegendSources: List<ThemeLegendSource>,
    showThemeLegendMenu: Boolean,
    onShowThemeLegendMenuChange: (Boolean) -> Unit,
    onThemeLegendSelected: (ThemeLegendSource) -> Unit,
    onOpenLink: (String) -> Unit,
    onOpenHelp: () -> Unit,
    onBack: () -> Unit,
) {
    val scrollState = rememberScrollState()
    var selectedViewIndex by rememberSaveable(mapViews) { mutableIntStateOf(0) }
    val effectiveThemeLegend = mapViews.getOrNull(selectedViewIndex)?.second ?: selectedThemeLegend

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(adaptive.sectionGap),
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = adaptive.helpIconButtonSize),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FilledTonalIconButton(
                onClick = onBack,
                modifier = Modifier.size(adaptive.helpIconButtonSize),
                colors = companionTonalIconButtonColors(),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.common_back_to_home_content_description),
                    modifier = Modifier.size(adaptive.helpIconSize),
                )
            }
            Text(
                text = stringResource(R.string.map_legend_title),
                style =
                    if (adaptive.isCompactScreen) {
                        MaterialTheme.typography.titleSmall
                    } else {
                        MaterialTheme.typography.headlineSmall
                    },
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            FilledTonalIconButton(
                onClick = onOpenHelp,
                modifier = Modifier.size(adaptive.helpIconButtonSize),
                colors = companionTonalIconButtonColors(),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.MenuBook,
                    contentDescription = stringResource(R.string.common_quick_guide_content_description),
                    modifier = Modifier.size(adaptive.helpIconSize),
                )
            }
        }

        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(scrollState),
            verticalArrangement = Arrangement.spacedBy(adaptive.sectionGap),
        ) {
            SectionCard(
                title = stringResource(R.string.map_legend_theme_label),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text =
                            stringResource(
                                if (mapViews.isEmpty()) R.string.map_legend_intro else R.string.map_legend_selected_map_intro,
                            ),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    if (mapViews.isNotEmpty()) {
                        if (mapViews.size > 1) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                mapViews.forEachIndexed { index, (label, _) ->
                                    FilterChip(
                                        selected = selectedViewIndex == index,
                                        onClick = { selectedViewIndex = index },
                                        label = { Text(label) },
                                    )
                                }
                            }
                        }
                        Text(effectiveThemeLegend.label, style = MaterialTheme.typography.titleSmall)
                    } else {
                        Box(modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(
                                onClick = { onShowThemeLegendMenuChange(true) },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = selectedThemeLegend.label,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Icon(
                                    imageVector = Icons.Default.UnfoldMore,
                                    contentDescription =
                                        stringResource(
                                            R.string.map_legend_select_theme_content_description,
                                        ),
                                )
                            }
                            DropdownMenu(
                                expanded = showThemeLegendMenu,
                                onDismissRequest = { onShowThemeLegendMenuChange(false) },
                            ) {
                                themeLegendSources.forEach { source ->
                                    DropdownMenuItem(
                                        text = { Text(source.label) },
                                        onClick = {
                                            onThemeLegendSelected(source)
                                            onShowThemeLegendMenuChange(false)
                                        },
                                    )
                                }
                            }
                        }
                    }
                    if (effectiveThemeLegend.links.isEmpty()) {
                        Text(
                            text = stringResource(R.string.map_legend_no_public_link),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        effectiveThemeLegend.links.forEach { link ->
                            OutlinedButton(
                                onClick = { onOpenLink(link.url) },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(link.label)
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun openCompanionUrl(
    context: Context,
    url: String,
) {
    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    }.onFailure { error ->
        Log.w("FilePickerScreen", "Unable to open URL: $url", error)
        Toast.makeText(context, context.getString(R.string.briefing_unable_to_open_link), Toast.LENGTH_SHORT).show()
    }
}

private fun themeTransferDisplayLabel(name: String): String =
    if (com.glancemap.shared.transfer.MapsforgeThemePackage
            .isTransferName(name)
    ) {
        "Mapsforge theme · ${name.dropLast(
            com.glancemap.shared.transfer.MapsforgeThemePackage.TRANSFER_SUFFIX.length,
        )}.zip"
    } else {
        name
    }
