@file:Suppress(
    "CyclomaticComplexMethod",
    "FunctionName",
    "LongMethod",
    "LongParameterList",
    "MaxLineLength",
)

package com.glancemap.glancemapcompanionapp.filepicker

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.glancemap.glancemapcompanionapp.PrivacyPolicyActivity
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.diagnostics.CompanionJourneyDiagnostics
import com.glancemap.glancemapcompanionapp.gpxopen.PhoneGpxOpenHost
import com.glancemap.glancemapcompanionapp.gpxopen.PhoneGpxOpenHostActions
import com.glancemap.glancemapcompanionapp.gpxopen.PhoneGpxOpenViewModel
import com.glancemap.glancemapcompanionapp.gpxopen.PhoneGpxOpenWatch
import com.glancemap.glancemapcompanionapp.gpxopen.phoneGpxOpenPois
import com.glancemap.glancemapcompanionapp.hike.PhoneHikeGpxPickerHost
import com.glancemap.glancemapcompanionapp.hike.PhoneHikeHeaderAction
import com.glancemap.glancemapcompanionapp.hike.PhoneHikeStartAction
import com.glancemap.glancemapcompanionapp.hike.PhoneHikeTabCallbacks
import com.glancemap.glancemapcompanionapp.hike.PhoneHikeTodayInputs
import com.glancemap.glancemapcompanionapp.hike.PhoneHikeTodayTab
import com.glancemap.glancemapcompanionapp.hike.PhoneHikeViewModel
import com.glancemap.glancemapcompanionapp.hike.PhoneHikeWatchTarget
import com.glancemap.glancemapcompanionapp.hike.phoneHikeGuidanceDraft
import com.glancemap.glancemapcompanionapp.hike.rememberPhoneHikeGpxPickState
import com.glancemap.glancemapcompanionapp.hike.uri
import com.glancemap.glancemapcompanionapp.layout.companionAdaptiveSpec
import com.glancemap.glancemapcompanionapp.library.PhoneLibraryPanel
import com.glancemap.glancemapcompanionapp.library.PhoneLibraryPanelActions
import com.glancemap.glancemapcompanionapp.library.PhoneLibraryPanelHeader
import com.glancemap.glancemapcompanionapp.library.PhoneLibraryPanelInputs
import com.glancemap.glancemapcompanionapp.library.rememberPhoneLibraryGpxItems
import com.glancemap.glancemapcompanionapp.library.rememberPhoneLibraryPanelState
import com.glancemap.glancemapcompanionapp.library.rememberPhoneLibraryWatchSync
import com.glancemap.glancemapcompanionapp.library.routeSortFacts
import com.glancemap.glancemapcompanionapp.livehike.LiveHikeDestination
import com.glancemap.glancemapcompanionapp.livehike.WatchRecRequestEffect
import com.glancemap.glancemapcompanionapp.livetracking.LiveTrackingScreen
import com.glancemap.glancemapcompanionapp.map.CompanionMapScreen
import com.glancemap.glancemapcompanionapp.map.MapNavigationActions
import com.glancemap.glancemapcompanionapp.map.PhoneMapLegendView
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxSource
import com.glancemap.glancemapcompanionapp.map.guidance.PhoneGuidanceMessage
import com.glancemap.glancemapcompanionapp.map.guidance.PhoneGuidanceSessionStore
import com.glancemap.glancemapcompanionapp.map.guidance.rememberPhoneGuidanceStart
import com.glancemap.glancemapcompanionapp.map.layers.PhoneMapLegendDestination
import com.glancemap.glancemapcompanionapp.map.layers.rememberPhoneMapLegendState
import com.glancemap.glancemapcompanionapp.map.offline.bundle.PhoneOfflineBundlePopupRequests
import com.glancemap.glancemapcompanionapp.map.phoneMapLegendViewsSaver
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPoiViewModel
import com.glancemap.glancemapcompanionapp.map.settings.PhoneSettingsCloseRequest
import com.glancemap.glancemapcompanionapp.map.tools.MapTool
import com.glancemap.glancemapcompanionapp.routes.MissionAdventure
import com.glancemap.glancemapcompanionapp.routes.MissionAdventureShareExporter
import com.glancemap.glancemapcompanionapp.routes.MissionArrivalPickHost
import com.glancemap.glancemapcompanionapp.routes.MissionGpxLibrary
import com.glancemap.glancemapcompanionapp.routes.MissionMapPickEffects
import com.glancemap.glancemapcompanionapp.routes.MissionPlanScreen
import com.glancemap.glancemapcompanionapp.routes.MissionPlanViewModel
import com.glancemap.glancemapcompanionapp.routes.MissionRouteSource
import com.glancemap.glancemapcompanionapp.routes.MissionTab
import com.glancemap.glancemapcompanionapp.routes.RouteLibraryViewModel
import com.glancemap.glancemapcompanionapp.routes.completedAt
import com.glancemap.glancemapcompanionapp.routes.missionAdventureUpdateForRoute
import com.glancemap.glancemapcompanionapp.routes.missionGpxChoices
import com.glancemap.glancemapcompanionapp.routes.movableNightAt
import com.glancemap.glancemapcompanionapp.routes.rememberMissionMapLayer
import com.glancemap.glancemapcompanionapp.routes.rememberMissionMapState
import com.glancemap.glancemapcompanionapp.routes.toUpdate
import com.glancemap.glancemapcompanionapp.routes.tripStages
import com.glancemap.glancemapcompanionapp.transfer.FileTransferViewModel
import com.glancemap.glancemapcompanionapp.transfer.GeneratedPhoneFile
import com.glancemap.glancemapcompanionapp.transfer.PhoneWatchUsage
import com.glancemap.glancemapcompanionapp.transfer.SendToWatchActions
import com.glancemap.glancemapcompanionapp.transfer.SendToWatchDestination
import com.glancemap.glancemapcompanionapp.transfer.SendToWatchInputs
import com.glancemap.glancemapcompanionapp.transfer.rememberPhoneWatchKnown
import com.glancemap.glancemapcompanionapp.transfer.rememberSendToWatchState
import com.glancemap.glancemapcompanionapp.weather.LocationWeatherViewModel
import com.glancemap.glancemapcompanionapp.weather.WeatherDestination
import com.glancemap.glancemapcompanionapp.weather.WeatherForecastLocation
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.lifecycle.viewmodel.compose.viewModel as composeViewModel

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
    val hikeController: PhoneHikeViewModel = composeViewModel(factory = PhoneHikeViewModel.Factory)
    val hikeSeed by remember(hikeController) {
        hikeController.state.map { it.ready to it.data.todayId }.distinctUntilChanged()
    }.collectAsState(initial = false to null)

    val uiState by viewModel.uiState.collectAsState()
    val activeHikeSnapshot by viewModel.activeHikeSnapshot.collectAsState()
    val liveHikeSyncEnabled by viewModel.liveHikeSyncEnabled.collectAsState()
    val routeLibraryUiState by routeLibraryViewModel.uiState.collectAsState()
    val phoneMapPoiUiState by phoneMapPoiViewModel.uiState.collectAsState()
    val locationWeatherViewModel: LocationWeatherViewModel =
        composeViewModel(factory = LocationWeatherViewModel.Factory)
    val missionPlanUiState by missionPlanViewModel.uiState.collectAsState()
    // The adventure open as the Hike panel's Mission tab, while that tab is selected.
    val missionTabId by remember(hikeController) {
        hikeController.state
            .map { hike -> hike.data.missionAdventureId.takeIf { hike.data.missionSelected } }
            .distinctUntilChanged()
    }.collectAsState(initial = null)
    val missionMap = rememberMissionMapState()
    val missionLayer = rememberMissionMapLayer(missionMap, missionTabId, missionPlanUiState)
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
    val lastImportedPoiFile by viewModel.lastImportedPoiFile.collectAsState()
    val debugCaptureState by viewModel.debugCaptureState.collectAsState()

    LaunchedEffect(lastImportedPoiFile?.uri) {
        if (lastImportedPoiFile != null) phoneMapPoiViewModel.refresh()
    }

    val launchDialog = remember(context) { companionLaunchDialog(context) }
    val dialogs = rememberCompanionDialogsState(launchDialog)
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
    val coroutineScope = rememberCoroutineScope()
    val guidanceStart = rememberPhoneGuidanceStart(phoneGuidanceState)
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    WatchRecRequestEffect(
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
    val gpxOpenModel: PhoneGpxOpenViewModel = composeViewModel(factory = PhoneGpxOpenViewModel.Factory)
    val gpxOpenState by gpxOpenModel.uiState.collectAsState()
    val mapPois =
        remember(phoneMapPoiUiState.pois, gpxOpenState.preview) {
            phoneMapPoiUiState.pois + phoneGpxOpenPois(gpxOpenState.preview)
        }
    val openMissionOnMap: (MissionAdventure, String?) -> Unit = { adventure, dayId ->
        hikeController.openMission(adventure.id, adventure.name)
        missionMap.tabDayId = dayId
        missionMap.libraryNightFocus = null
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
        if (missionTabId == null || activeHomeArea != CompanionHomeArea.MAP) missionMap.cancelMapPicks()
    }
    MissionMapPickEffects(missionMap, hikeController, missionPlanViewModel)
    val library = rememberPhoneLibraryPanelState()
    val libraryWatchSync = rememberPhoneLibraryWatchSync(watchEnabled, routeLibraryUiState)
    val mapSaveableState = rememberSaveableStateHolder()
    var mapLegendViews by rememberSaveable(stateSaver = phoneMapLegendViewsSaver) {
        mutableStateOf(emptyList<PhoneMapLegendView>())
    }
    var contentSettingsTool by rememberSaveable { mutableStateOf(MapTool.SETTINGS) }
    var settingsReturnToGeneral by rememberSaveable { mutableStateOf(false) }
    val gpxPicker = rememberPhoneHikeGpxPickState()
    var weatherPointSelection by rememberSaveable { mutableStateOf(false) }
    val returnToMapMenu: () -> Unit = {
        libraryMapTool = null
        activeHomeArea = CompanionHomeArea.MAP
        // Back from a menu page lands on the menu as it was left, without sliding it in again.
        coroutineScope.launch { drawerState.snapTo(DrawerValue.Open) }
    }
    val sendToWatchState = rememberSendToWatchState(viewModel)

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
    PhoneHikeGpxPickerHost(gpxPicker, hikeController, routeLibraryViewModel, routeLibraryUiState)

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

    val mapLegend = rememberPhoneMapLegendState()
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

    val saveGeneratedFilesOnPhone = rememberGeneratedFilesSaver()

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
                    dialogs.openGuide(QuickGuideMode.TRANSFER)
                }
            }

            CompanionHomeArea.LIVE_TRACKING -> {
                if (shouldAutoOpenLiveTrackingGuide(context)) {
                    markLiveTrackingGuideShown(context)
                    dialogs.openGuide(QuickGuideMode.LIVE_TRACKING)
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

    val transferSessionActive = uiState.isTransferring || uiState.isPaused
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

        CompanionNavigationDrawer(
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
                        dialogs.showDebug = true
                    },
                    onQuickGuide = {
                        dialogs.openGuide(QuickGuideMode.GENERAL)
                    },
                    onCreditsLegal = {
                        context.startActivity(PrivacyPolicyActivity.creditsAndLegalIntent(context))
                    },
                    onWhatsNew = {
                        dialogs.showWhatsNew = true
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
                state = missionMap.arrivalPick,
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
                                if (dayId != null && !missionMap.arrivalPick.pickingOnMap) {
                                    missionMap.nightPick.select(dayId, reachMeters)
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
                                        sortFacts = route.routeSortFacts(),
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
                            libraryHeaderContent = { PhoneLibraryPanelHeader(library) },
                            libraryContent = { mapState, mapActions ->
                                PhoneLibraryPanel(
                                    mapState = mapState,
                                    mapActions = mapActions,
                                    library = library,
                                    inputs =
                                        PhoneLibraryPanelInputs(
                                            viewModel = viewModel,
                                            routeLibraryViewModel = routeLibraryViewModel,
                                            missionPlanViewModel = missionPlanViewModel,
                                            phoneMapPoiViewModel = phoneMapPoiViewModel,
                                            hikeController = hikeController,
                                            watchSync = libraryWatchSync,
                                            watchEnabled = watchEnabled,
                                            guidanceStart = guidanceStart,
                                            guidanceActive =
                                                phoneGuidanceState.session != null ||
                                                    phoneGuidanceState.message == PhoneGuidanceMessage.LOADING,
                                            coroutineScope = coroutineScope,
                                        ),
                                    actions =
                                        PhoneLibraryPanelActions(
                                            openFromLibraryMission = openFromLibraryMission,
                                            openMissionOnMap = openMissionOnMap,
                                            onFocusNight = { dayId ->
                                                missionMap.libraryNightFocus = dayId to "library-night/${System.nanoTime()}"
                                            },
                                            onSendToWatch = { activeHomeArea = CompanionHomeArea.SEND_TO_WATCH },
                                        ),
                                )
                            },
                            hikeHeaderAction = {
                                PhoneHikeHeaderAction(
                                    hikeController = hikeController,
                                    picker = gpxPicker,
                                    onImport = routeLibraryViewModel::importRoute,
                                    importing = routeLibraryUiState.isImporting,
                                )
                            },
                            hikeContent = hikeContent@{
                                missionTabId?.let { adventureId ->
                                    MissionTab(
                                        adventureId = adventureId,
                                        state = missionMap,
                                        missionPlanViewModel = missionPlanViewModel,
                                        hikeController = hikeController,
                                    ) {
                                        missionPlanShowList = false
                                        activeHomeArea = CompanionHomeArea.MISSION_PLAN
                                    }
                                    return@hikeContent
                                }
                                PhoneHikeTodayTab(
                                    hikeController = hikeController,
                                    start =
                                        PhoneHikeStartAction(guidanceStart.startingKey) { route ->
                                            guidanceStart.launch(route.trackId, { phoneHikeGuidanceDraft(route) }) {}
                                        },
                                    inputs =
                                        PhoneHikeTodayInputs(
                                            libraryState = routeLibraryUiState,
                                            missionPlanUiState = missionPlanUiState,
                                            watchEnabled = watchEnabled,
                                        ),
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
                                                        missionMap.arrivalPick.begin(dayId)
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
                        WeatherDestination(
                            weatherViewModel = locationWeatherViewModel,
                            coroutineScope = coroutineScope,
                            onBack = returnToMapMenu,
                            onPickOnMap = {
                                weatherPointSelection = true
                                libraryMapTool = null
                                activeHomeArea = CompanionHomeArea.MAP
                            },
                        )
                    }

                    CompanionHomeArea.MISSION_PLAN -> {
                        val libraryGpx = rememberPhoneLibraryGpxItems(routeLibraryUiState.routes)
                        val missionGpx =
                            remember(routeLibraryUiState.routes, libraryGpx) {
                                MissionGpxLibrary(routeLibraryUiState.routes, missionGpxChoices(libraryGpx))
                            }
                        MissionPlanScreen(
                            uiState = missionPlanUiState,
                            gpxLibrary = missionGpx,
                            onBack = returnToMapMenu,
                            onSaveAdventure = missionPlanViewModel::saveAdventure,
                            onSelectAdventure = missionPlanViewModel::selectAdventure,
                            onAddBlankDay = missionPlanViewModel::addBlankDay,
                            onAssignRoute = { dayId, source ->
                                missionPlanViewModel.assignDayRoute(dayId, source) {
                                    if (source is MissionRouteSource.File) routeLibraryViewModel.refresh()
                                }
                            },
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
                            onPlanAdventureRoute = { source ->
                                missionPlanViewModel.planAdventureRoute(source) {
                                    if (source is MissionRouteSource.File) routeLibraryViewModel.refresh()
                                }
                            },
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
                                missionMap.arrivalPick.begin(dayId)
                            },
                            onInsertDayOff = missionPlanViewModel::insertDayOff,
                            onCreateAdventureWithRoute = { update, routeId ->
                                missionPlanViewModel.createAdventureFromRoute(
                                    MissionRouteSource.Library(routeId),
                                    update,
                                ) {}
                            },
                            onImportGpx = { source, done ->
                                missionPlanViewModel.importLibraryRoute(source) { route ->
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
                        LiveHikeDestination(
                            viewModel = viewModel,
                            missionPlanViewModel = missionPlanViewModel,
                            onBack = returnToMapMenu,
                        )
                    }

                    CompanionHomeArea.LIVE_TRACKING -> {
                        LiveTrackingScreen(
                            onBack = returnToMapMenu,
                            onOpenQuickGuide = {
                                dialogs.openGuide(QuickGuideMode.LIVE_TRACKING)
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
                        PhoneMapLegendDestination(
                            adaptive = adaptive,
                            legend = mapLegend,
                            mapLegendViews = mapLegendViews,
                            onOpenHelp = {
                                dialogs.openGuide(QuickGuideMode.MAP_LEGEND)
                            },
                            onBack = { activeHomeArea = CompanionHomeArea.MAP },
                        )
                    }

                    CompanionHomeArea.SEND_TO_WATCH -> {
                        SendToWatchDestination(
                            viewModel = viewModel,
                            state = sendToWatchState,
                            inputs =
                                SendToWatchInputs(
                                    adaptive = adaptive,
                                    hasNotificationPermission = hasNotificationPermission,
                                    hasBluetoothConnectPermission = hasBluetoothConnectPermission,
                                ),
                            actions =
                                SendToWatchActions(
                                    onBack = returnToMapMenu,
                                    onOpenGuide = { dialogs.openGuide(QuickGuideMode.TRANSFER) },
                                    onPickFiles = { multiPickerLauncher.launch(arrayOf("*/*")) },
                                    onRequestMissingPermissions = requestMissingPermissions,
                                    onCancelTransfer = { dialogs.showCancel = true },
                                    onShowRefuges = { dialogs.showRefuges = true },
                                    onShowRouting = { dialogs.showRouting = true },
                                ),
                        )
                    }
                }

                CompanionDialogsHost(
                    dialogs = dialogs,
                    viewModel = viewModel,
                    adaptive = adaptive,
                    saveGeneratedFilesOnPhone = saveGeneratedFilesOnPhone,
                )
            }
            // Above every page, not inside the page column: its full-screen snackbar box would take the
            // height a page gives its own content with weight(1f).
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
                            library.filter = filter
                            activeHomeArea = CompanionHomeArea.LIBRARY
                        },
                        onSelectWatch = { watch -> viewModel.onWatchSelected(context, watch) },
                        onSend = { files, watch, extractWaypoints ->
                            viewModel.sendOpenedGpx(context, files.map { it.uri }, watch, extractWaypoints)
                            activeHomeArea = CompanionHomeArea.SEND_TO_WATCH
                        },
                    ),
            )
        }
    }
}

@Composable
internal fun CompanionTonalIconButtonColors() =
    IconButtonDefaults.filledTonalIconButtonColors(
        containerColor = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
    )
