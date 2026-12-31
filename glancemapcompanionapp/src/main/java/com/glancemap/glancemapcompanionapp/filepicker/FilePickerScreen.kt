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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glancemap.glancemapcompanionapp.PrivacyPolicyActivity
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.diagnostics.CompanionJourneyDiagnostics
import com.glancemap.glancemapcompanionapp.gpxopen.PhoneGpxOpenHost
import com.glancemap.glancemapcompanionapp.gpxopen.PhoneGpxOpenHostActions
import com.glancemap.glancemapcompanionapp.gpxopen.PhoneGpxOpenViewModel
import com.glancemap.glancemapcompanionapp.gpxopen.PhoneGpxOpenWatch
import com.glancemap.glancemapcompanionapp.gpxopen.phoneGpxOpenPois
import com.glancemap.glancemapcompanionapp.hike.PhoneHikeActivationDialog
import com.glancemap.glancemapcompanionapp.hike.PhoneHikeEmptyActions
import com.glancemap.glancemapcompanionapp.hike.PhoneHikeGpxPickerHost
import com.glancemap.glancemapcompanionapp.hike.PhoneHikeHeaderAction
import com.glancemap.glancemapcompanionapp.hike.PhoneHikeMapToggle
import com.glancemap.glancemapcompanionapp.hike.PhoneHikeTabCallbacks
import com.glancemap.glancemapcompanionapp.hike.PhoneHikeTodayInputs
import com.glancemap.glancemapcompanionapp.hike.PhoneHikeTodayTab
import com.glancemap.glancemapcompanionapp.hike.PhoneHikeTripRequest
import com.glancemap.glancemapcompanionapp.hike.PhoneHikeViewModel
import com.glancemap.glancemapcompanionapp.hike.PhoneHikeWatchTarget
import com.glancemap.glancemapcompanionapp.hike.rememberPhoneHikeGpxPickState
import com.glancemap.glancemapcompanionapp.hike.rememberPhoneHikeStart
import com.glancemap.glancemapcompanionapp.hike.uri
import com.glancemap.glancemapcompanionapp.layout.companionAdaptiveSpec
import com.glancemap.glancemapcompanionapp.library.PhoneLibraryGpxWatchSender
import com.glancemap.glancemapcompanionapp.library.PhoneLibraryItem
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
import com.glancemap.glancemapcompanionapp.map.PhoneMapNewRouteHost
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxSource
import com.glancemap.glancemapcompanionapp.map.guidance.PhoneGuidanceMessage
import com.glancemap.glancemapcompanionapp.map.guidance.PhoneGuidanceSessionStore
import com.glancemap.glancemapcompanionapp.map.guidance.rememberPhoneGuidanceStart
import com.glancemap.glancemapcompanionapp.map.offline.bundle.PhoneOfflineBundlePopupRequests
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPoiViewModel
import com.glancemap.glancemapcompanionapp.map.popups.PhoneMapGpxTrackHost
import com.glancemap.glancemapcompanionapp.map.popups.PhoneMapGpxWatchSend
import com.glancemap.glancemapcompanionapp.map.settings.PhoneSettingsCloseRequest
import com.glancemap.glancemapcompanionapp.map.tools.MapTool
import com.glancemap.glancemapcompanionapp.routes.RouteLibraryViewModel
import com.glancemap.glancemapcompanionapp.routes.Trip
import com.glancemap.glancemapcompanionapp.routes.TripArrivalPickHost
import com.glancemap.glancemapcompanionapp.routes.TripGpxLibrary
import com.glancemap.glancemapcompanionapp.routes.TripMapPickEffects
import com.glancemap.glancemapcompanionapp.routes.TripNewRoute
import com.glancemap.glancemapcompanionapp.routes.TripPlanScreen
import com.glancemap.glancemapcompanionapp.routes.TripPlanViewModel
import com.glancemap.glancemapcompanionapp.routes.TripRouteSource
import com.glancemap.glancemapcompanionapp.routes.TripShareExporter
import com.glancemap.glancemapcompanionapp.routes.TripTab
import com.glancemap.glancemapcompanionapp.routes.completedAt
import com.glancemap.glancemapcompanionapp.routes.movableNightAt
import com.glancemap.glancemapcompanionapp.routes.rememberTripMapLayer
import com.glancemap.glancemapcompanionapp.routes.rememberTripMapState
import com.glancemap.glancemapcompanionapp.routes.toUpdate
import com.glancemap.glancemapcompanionapp.routes.tripGpxChoices
import com.glancemap.glancemapcompanionapp.routes.tripStages
import com.glancemap.glancemapcompanionapp.routes.tripUpdateForRoute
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
    tripPlanViewModel: TripPlanViewModel,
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

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val activeHikeSnapshot by viewModel.activeHikeSnapshot.collectAsStateWithLifecycle()
    val liveHikeSyncEnabled by viewModel.liveHikeSyncEnabled.collectAsStateWithLifecycle()
    val routeLibraryUiState by routeLibraryViewModel.uiState.collectAsStateWithLifecycle()
    val phoneMapPoiUiState by phoneMapPoiViewModel.uiState.collectAsStateWithLifecycle()
    val locationWeatherViewModel: LocationWeatherViewModel =
        composeViewModel(factory = LocationWeatherViewModel.Factory)
    val tripPlanUiState by tripPlanViewModel.uiState.collectAsStateWithLifecycle()
    // The trip open as the Hike panel's Trip tab, while that tab is selected.
    val tripTabId by remember(hikeController) {
        hikeController.state
            .map { hike -> hike.data.tripId.takeIf { hike.data.tripSelected } }
            .distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = null)
    val tripMap = rememberTripMapState()
    val tripLayer = rememberTripMapLayer(tripMap, tripTabId, tripPlanUiState)
    val phoneGuidanceState by PhoneGuidanceSessionStore.state.collectAsStateWithLifecycle()
    val lastTransferGpx =
        remember(uiState.selectedFileUris, uiState.selectedFileDisplayNames) {
            uiState.selectedFileUris
                .zip(uiState.selectedFileDisplayNames)
                .lastOrNull { (_, name) -> name.endsWith(".gpx", ignoreCase = true) }
        }
    val lastImportedPoiFile by viewModel.lastImportedPoiFile.collectAsStateWithLifecycle()
    val debugCaptureState by viewModel.debugCaptureState.collectAsStateWithLifecycle()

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
    var findTrailsRequest by rememberSaveable { mutableStateOf(0L) }
    var pendingTripRouteDayId by rememberSaveable { mutableStateOf<String?>(null) }
    var tripPendingRouteId by rememberSaveable { mutableStateOf<String?>(null) }
    // "Create GPX" on a new trip: the route drawn on the map is then used for its hiking days.
    var pendingTripRoute by rememberSaveable { mutableStateOf(false) }
    // Trip Plan reopens on the trip list or the trip the user last left it on.
    var tripPlanShowList by rememberSaveable { mutableStateOf<Boolean?>(null) }
    val coroutineScope = rememberCoroutineScope()
    val guidanceStart = rememberPhoneGuidanceStart(phoneGuidanceState)
    val hikeStart = rememberPhoneHikeStart(hikeController, guidanceStart, phoneGuidanceState)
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
    val gpxOpenState by gpxOpenModel.uiState.collectAsStateWithLifecycle()
    val mapPois =
        remember(phoneMapPoiUiState.pois, gpxOpenState.preview) {
            phoneMapPoiUiState.pois + phoneGpxOpenPois(gpxOpenState.preview)
        }
    val openTripOnMap: (Trip, String?) -> Unit = { trip, dayId ->
        hikeController.openTrip(trip.id, trip.name)
        tripMap.open(trip.id, dayId)
        libraryMapTool = MapTool.HIKE
        activeHomeArea = CompanionHomeArea.MAP
    }
    val planTrip: (TripRouteSource, PhoneHikeTripRequest, String?) -> Unit = { source, request, startTime ->
        tripPlanViewModel.createTripFromRoute(
            listOf(TripNewRoute(source)),
            tripUpdateForRoute(request.name, request.startDate, request.days, startTime, request.stageSplit),
        ) { trip ->
            if (source is TripRouteSource.File) routeLibraryViewModel.refresh()
            openTripOnMap(trip, null)
        }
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
            tripPlanViewModel.prepareDayForTransfer(target.day, send)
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
    // A tapped GPX track's card on the map sends as the Library and a trip day sheet do.
    val mapGpxWatchKnown = rememberPhoneWatchKnown(uiState.availableWatches.isNotEmpty(), watchEnabled)
    val mapGpxWatchSender = PhoneLibraryGpxWatchSender(context, coroutineScope, routeLibraryViewModel, viewModel)
    val mapGpxTrackHost =
        PhoneMapGpxTrackHost(
            libraryRoute = { id -> routeLibraryUiState.routes.firstOrNull { it.id == id } },
            onSendToWatch =
                { send: PhoneMapGpxWatchSend ->
                    when (send) {
                        is PhoneMapGpxWatchSend.Item ->
                            mapGpxWatchSender.send(listOf(send.item)) { activeHomeArea = CompanionHomeArea.SEND_TO_WATCH }
                        is PhoneMapGpxWatchSend.TripDay ->
                            send.day.routeId?.let { sendHikeRouteToWatch(PhoneHikeWatchTarget(it, send.day)) }
                    }
                    Unit
                }.takeIf { mapGpxWatchKnown },
            onTripShownOnMap = { tripMap.shownOnMap = it },
        )
    // Picking the real stop needs the Trip tab's map; leaving it returns to the "day done" dialog.
    LaunchedEffect(tripTabId, activeHomeArea) {
        if (tripTabId == null || activeHomeArea != CompanionHomeArea.MAP) tripMap.cancelMapPicks()
    }
    TripMapPickEffects(tripMap, hikeController, tripPlanViewModel)
    val library = rememberPhoneLibraryPanelState()
    val libraryWatchSync = rememberPhoneLibraryWatchSync(watchEnabled, routeLibraryUiState)
    val mapSaveableState = rememberSaveableStateHolder()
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

    val bundlePopupRequested by PhoneOfflineBundlePopupRequests.isRequested.collectAsStateWithLifecycle()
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
            CompanionHomeArea.FIND_TRAILS,
            CompanionHomeArea.HOME,
            CompanionHomeArea.LIVE_HIKE,
            CompanionHomeArea.MAP,
            CompanionHomeArea.TRIP_PLAN,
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
                    watchUpdate = activeHikeSnapshot,
                    mapGpsOff = mapGpsOff,
                    watchEnabled = watchEnabled,
                ),
            actions =
                CompanionMenuActions(
                    onNavigate = { area ->
                        libraryMapTool = null
                        if (area == CompanionHomeArea.FIND_TRAILS) findTrailsRequest += 1L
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
                        dialogs.showWelcome = true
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
            TripArrivalPickHost(
                state = tripMap.arrivalPick,
                uiState = tripPlanUiState,
                locate = tripPlanViewModel::arrivalNear,
                onComplete = { dayId, arrivalMeters ->
                    tripPlanViewModel.changeDay(dayId) { it.completedAt(arrivalMeters) }
                },
            )
            RetainedMapDestination(
                area = activeHomeArea,
                mapContent = { mapVisible ->
                    mapSaveableState.SaveableStateProvider("phone-map") {
                        CompanionMapScreen(
                            tripLayer = tripLayer,
                            onTripLongPress = { point, reachMeters ->
                                val stages = tripPlanUiState.tripStages()
                                val dayId = tripLayer?.movableNightAt(stages, point, reachMeters)
                                if (dayId != null && !tripMap.arrivalPick.pickingOnMap) {
                                    tripMap.nightPick.select(dayId, reachMeters)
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
                                        revision = route.importedAtMillis,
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
                                pendingTripRouteDayId = null
                                pendingTripRoute = false
                                tripPendingRouteId = routeId ?: routeLibraryUiState.selectedRouteId
                                libraryMapTool = null
                                activeHomeArea = CompanionHomeArea.TRIP_PLAN
                            },
                            onPlannedRouteFinished =
                                when {
                                    pendingTripRouteDayId != null -> { routeId ->
                                        val dayId = pendingTripRouteDayId
                                        if (routeId != null && dayId != null) {
                                            tripPlanViewModel.assignRoute(dayId, routeId)
                                        }
                                        pendingTripRouteDayId = null
                                        libraryMapTool = null
                                        activeHomeArea = CompanionHomeArea.TRIP_PLAN
                                    }
                                    pendingTripRoute -> { routeId ->
                                        if (routeId != null) tripPlanViewModel.planTripRoute(routeId) {}
                                        pendingTripRoute = false
                                        tripPlanShowList = false
                                        libraryMapTool = null
                                        activeHomeArea = CompanionHomeArea.TRIP_PLAN
                                    }
                                    else -> null
                                },
                            onOpenMenu = {
                                weatherPointSelection = false
                                pendingTripRouteDayId = null
                                pendingTripRoute = false
                                if (activeHomeArea == CompanionHomeArea.SETTINGS && PhoneSettingsCloseRequest.consume()) {
                                    settingsReturnToGeneral = false
                                    libraryMapTool = null
                                    activeHomeArea = CompanionHomeArea.MAP
                                    coroutineScope.launch { drawerState.close() }
                                } else if (activeHomeArea == CompanionHomeArea.SETTINGS) {
                                    returnFromSettings()
                                } else {
                                    // Find trails is a panel on the map, which may be closed by now.
                                    if (activeHomeArea == CompanionHomeArea.FIND_TRAILS) {
                                        activeHomeArea = CompanionHomeArea.MAP
                                    }
                                    coroutineScope.launch { drawerState.open() }
                                }
                            },
                            initialTool =
                                when (activeHomeArea) {
                                    CompanionHomeArea.SETTINGS -> contentSettingsTool
                                    CompanionHomeArea.LIBRARY -> MapTool.LIBRARY
                                    CompanionHomeArea.HOME,
                                    CompanionHomeArea.ROUTES,
                                    CompanionHomeArea.FIND_TRAILS,
                                    -> MapTool.HIKE
                                    else -> libraryMapTool
                                },
                            hikeController = hikeController,
                            findTrailsRequest =
                                findTrailsRequest.takeIf { activeHomeArea == CompanionHomeArea.FIND_TRAILS },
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
                                            tripPlanViewModel = tripPlanViewModel,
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
                                            onSendToWatch = { activeHomeArea = CompanionHomeArea.SEND_TO_WATCH },
                                            onDownloadPois = { dialogs.openPoiDownload(forLibrary = true) },
                                        ),
                                )
                            },
                            hikeHeaderAction = {
                                PhoneHikeHeaderAction(
                                    hikeController = hikeController,
                                    picker = gpxPicker,
                                    onImport = routeLibraryViewModel::importRoute,
                                    importing = routeLibraryUiState.isImporting,
                                    tripOnMap =
                                        tripTabId?.let {
                                            PhoneHikeMapToggle(tripMap.shownOnMap) {
                                                tripMap.shownOnMap = !tripMap.shownOnMap
                                            }
                                        },
                                )
                            },
                            hikeContent = hikeContent@{ onCreateRoute ->
                                tripTabId?.let { tripId ->
                                    TripTab(
                                        tripId = tripId,
                                        state = tripMap,
                                        tripPlanViewModel = tripPlanViewModel,
                                        hikeController = hikeController,
                                    ) {
                                        tripPlanShowList = false
                                        activeHomeArea = CompanionHomeArea.TRIP_PLAN
                                    }
                                    return@hikeContent
                                }
                                PhoneHikeTodayTab(
                                    hikeController = hikeController,
                                    start = hikeStart,
                                    inputs =
                                        PhoneHikeTodayInputs(
                                            libraryState = routeLibraryUiState,
                                            tripPlanUiState = tripPlanUiState,
                                            watchEnabled = watchEnabled,
                                        ),
                                    callbacks =
                                        PhoneHikeTabCallbacks(
                                            onSendRoute = sendHikeRouteToWatch,
                                            onSendFile = { file ->
                                                viewModel.selectFilesForTransfer(context, listOf(file.uri()))
                                                activeHomeArea = CompanionHomeArea.SEND_TO_WATCH
                                            },
                                            onPlanTrip = planTrip,
                                            onTripOverview = { tripId ->
                                                tripPlanUiState.trips
                                                    .firstOrNull { it.id == tripId }
                                                    ?.let { openTripOnMap(it, null) }
                                            },
                                            // Done opens the Trip tab on that day, where the "day done" dialog
                                            // can also pick the real stop on the map.
                                            onTripDayDone = { tripId, dayId ->
                                                tripPlanUiState.trips
                                                    .firstOrNull { it.id == tripId }
                                                    ?.let { trip ->
                                                        openTripOnMap(trip, dayId)
                                                        tripMap.arrivalPick.begin(dayId)
                                                    }
                                            },
                                            onReopenTripDay = { dayId ->
                                                tripPlanViewModel.changeDay(dayId) { day ->
                                                    day.toUpdate().copy(completed = false)
                                                }
                                            },
                                        ),
                                    emptyActions =
                                        PhoneHikeEmptyActions(
                                            onOpenRoute = { gpxPicker.open() },
                                            onCreateRoute = onCreateRoute,
                                            onTripPlan = {
                                                tripPlanShowList = true
                                                activeHomeArea = CompanionHomeArea.TRIP_PLAN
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
                                    onOpenLegendGuide = { dialogs.openGuide(QuickGuideMode.MAP_LEGEND) },
                                    onOpenLiveTracking = { activeHomeArea = CompanionHomeArea.LIVE_TRACKING },
                                    onHikeTrail = { route, trip ->
                                        if (trip == null) {
                                            hikeController.openNewTab(PhoneLibraryItem.Gpx(route))
                                        } else {
                                            planTrip(TripRouteSource.Library(route.id), trip, null)
                                        }
                                    },
                                    onSendRoute =
                                        { routeId: String -> sendHikeRouteToWatch(PhoneHikeWatchTarget(routeId, null)) }
                                            .takeIf { watchEnabled },
                                    gpxTrack = mapGpxTrackHost,
                                    newRoute =
                                        PhoneMapNewRouteHost(
                                            onImport = { uri ->
                                                routeLibraryViewModel.importRoute(uri) { route ->
                                                    hikeController.openNewTab(PhoneLibraryItem.Gpx(route))
                                                }
                                            },
                                            onOpenLibrary = gpxPicker::open,
                                            importing = routeLibraryUiState.isImporting,
                                        ),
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
                                    CompanionHomeArea.FIND_TRAILS,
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

                    CompanionHomeArea.TRIP_PLAN -> {
                        val libraryGpx = rememberPhoneLibraryGpxItems(routeLibraryUiState.routes)
                        val tripGpx =
                            remember(routeLibraryUiState.routes, libraryGpx) {
                                TripGpxLibrary(routeLibraryUiState.routes, tripGpxChoices(libraryGpx))
                            }
                        TripPlanScreen(
                            uiState = tripPlanUiState,
                            gpxLibrary = tripGpx,
                            onBack = returnToMapMenu,
                            onSaveTrip = tripPlanViewModel::saveTrip,
                            onSelectTrip = tripPlanViewModel::selectTrip,
                            onAddBlankDay = tripPlanViewModel::addBlankDay,
                            onAssignRoute = { dayId, source ->
                                tripPlanViewModel.assignDayRoute(dayId, source) {
                                    if (source is TripRouteSource.File) routeLibraryViewModel.refresh()
                                }
                            },
                            onImportRoute = { dayId, uri ->
                                tripPlanViewModel.importDayRoute(dayId, uri, routeLibraryViewModel::refresh)
                            },
                            onCreateRoute = { dayId ->
                                pendingTripRoute = false
                                pendingTripRouteDayId = dayId
                                libraryMapTool = MapTool.GPX_TOOLS
                                activeHomeArea = CompanionHomeArea.MAP
                            },
                            onChangeDay = tripPlanViewModel::changeDay,
                            onMoveDay = tripPlanViewModel::moveDay,
                            onRemoveDay = tripPlanViewModel::removeDay,
                            onLoadDayWeather = tripPlanViewModel::loadDayWeather,
                            onRetry = tripPlanViewModel::refresh,
                            // The trip stays on screen; "Plan on map" opens it on the map when wanted.
                            onPlanTripRoute = { source ->
                                tripPlanViewModel.planTripRoute(source) {
                                    if (source is TripRouteSource.File) routeLibraryViewModel.refresh()
                                }
                            },
                            onImportTripRoute = { uri ->
                                tripPlanViewModel.importTripRoute(uri, routeLibraryViewModel::refresh)
                            },
                            onCreateTripRoute = {
                                pendingTripRouteDayId = null
                                pendingTripRoute = true
                                libraryMapTool = MapTool.GPX_TOOLS
                                activeHomeArea = CompanionHomeArea.MAP
                            },
                            showTripList = tripPlanShowList,
                            onShowTripListChange = { tripPlanShowList = it },
                            pendingRouteId = tripPendingRouteId,
                            onPendingRouteConsumed = { tripPendingRouteId = null },
                            onLoadAllWeather = tripPlanViewModel::loadAllWeather,
                            onDuplicateTrip = tripPlanViewModel::duplicateTrip,
                            onDeleteTrip = tripPlanViewModel::deleteTrip,
                            onDeleteTrips = tripPlanViewModel::deleteTrips,
                            onShareTrips = { ids, onReady ->
                                coroutineScope.launch {
                                    val share =
                                        runCatching {
                                            withContext(Dispatchers.IO) {
                                                TripShareExporter(context.applicationContext).export(ids)
                                            }
                                        }.onFailure { if (it is CancellationException) throw it }
                                            .getOrNull()
                                    onReady(share)
                                }
                            },
                            onOpenOnMap = openTripOnMap,
                            onOpenDayHike = { dayUi ->
                                hikeController.openTripDay(dayUi.day, dayUi.route)
                                libraryMapTool = MapTool.HIKE
                                activeHomeArea = CompanionHomeArea.MAP
                            },
                            // Same as the Activity's Send to Watch on that day: the day is cut from its GPX first,
                            // and becomes the Active activity.
                            onSendDayToWatch =
                                if (watchEnabled) {
                                    { day ->
                                        day.routeId?.let { routeId ->
                                            sendHikeRouteToWatch(PhoneHikeWatchTarget(routeId, day))
                                            routeLibraryUiState.routes
                                                .firstOrNull { it.id == routeId }
                                                ?.let { hikeController.activateTripDay(day, it) }
                                        }
                                    }
                                } else {
                                    null
                                },
                            onMarkDayDone = { dayId ->
                                tripPlanUiState.selectedTrip?.let { openTripOnMap(it, dayId) }
                                tripMap.arrivalPick.begin(dayId)
                            },
                            onInsertDayOff = tripPlanViewModel::insertDayOff,
                            onRebalance = tripPlanViewModel::rebalanceRemainingDays,
                            onCreateTripWithRoute = { update, routes ->
                                tripPlanViewModel.createTripFromRoute(routes, update) {}
                            },
                            onImportGpx = { source, done ->
                                tripPlanViewModel.importLibraryRoute(source) { route ->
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
                            tripPlanViewModel = tripPlanViewModel,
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
                    CompanionHomeArea.FIND_TRAILS,
                    -> Unit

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
                                    onShowRefuges = { dialogs.openPoiDownload(forLibrary = false) },
                                    onShowRouting = { dialogs.showRouting = true },
                                ),
                        )
                    }
                }

                PhoneHikeActivationDialog(hikeController)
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
