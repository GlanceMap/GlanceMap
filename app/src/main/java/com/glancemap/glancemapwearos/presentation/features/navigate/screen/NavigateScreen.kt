package com.glancemap.glancemapwearos.presentation.features.navigate

import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.viewmodel.compose.viewModel
import com.glancemap.glancemapwearos.R
import com.glancemap.glancemapwearos.core.service.diagnostics.BenchmarkTrace
import com.glancemap.glancemapwearos.core.service.diagnostics.DebugTelemetry
import com.glancemap.glancemapwearos.core.service.diagnostics.TerrainDiagnostics
import com.glancemap.glancemapwearos.core.service.location.config.AUTO_PAUSE_GPS_INTERVAL_MS
import com.glancemap.glancemapwearos.core.service.location.model.LocationScreenState
import com.glancemap.glancemapwearos.core.service.location.model.effectiveAccuracyMeters
import com.glancemap.glancemapwearos.core.service.location.model.isInteractive
import com.glancemap.glancemapwearos.core.service.location.model.isNonInteractive
import com.glancemap.glancemapwearos.core.service.location.policy.NavigationRuntimeDemandReason
import com.glancemap.glancemapwearos.data.repository.PoiType
import com.glancemap.glancemapwearos.data.repository.SettingsRepository
import com.glancemap.glancemapwearos.data.repository.UserPoiRecord
import com.glancemap.glancemapwearos.domain.sensors.CompassViewModel
import com.glancemap.glancemapwearos.presentation.features.gpx.GpxViewModel
import com.glancemap.glancemapwearos.presentation.features.maps.DemSetupBottomSheet
import com.glancemap.glancemapwearos.presentation.features.maps.DemSetupReason
import com.glancemap.glancemapwearos.presentation.features.maps.MapHolder
import com.glancemap.glancemapwearos.presentation.features.maps.MapRenderer
import com.glancemap.glancemapwearos.presentation.features.maps.MapViewModel
import com.glancemap.glancemapwearos.presentation.features.maps.MapZoomChangeAttribution
import com.glancemap.glancemapwearos.presentation.features.maps.terrain3d.WatchWorldWindRuntime
import com.glancemap.glancemapwearos.presentation.features.navigate.activehike.WatchActiveHikePublisher
import com.glancemap.glancemapwearos.presentation.features.navigate.activehike.toActiveHikeSnapshot
import com.glancemap.glancemapwearos.presentation.features.navigate.effects.NavigateCalibrationEffects
import com.glancemap.glancemapwearos.presentation.features.navigate.effects.NavigateCompassEffects
import com.glancemap.glancemapwearos.presentation.features.navigate.effects.NavigateCompassWakeTelemetry
import com.glancemap.glancemapwearos.presentation.features.navigate.effects.rememberNavigateLocationUiState
import com.glancemap.glancemapwearos.presentation.features.poi.PoiNavigateTarget
import com.glancemap.glancemapwearos.presentation.features.poi.PoiOverlayMarker
import com.glancemap.glancemapwearos.presentation.features.poi.PoiViewModel
import com.glancemap.glancemapwearos.presentation.features.recording.TraceRecordingViewModel
import com.glancemap.glancemapwearos.presentation.features.routetools.RouteModifyMode
import com.glancemap.glancemapwearos.presentation.features.routetools.RouteToolCreatePreview
import com.glancemap.glancemapwearos.presentation.features.routetools.RouteToolKind
import com.glancemap.glancemapwearos.presentation.features.routetools.RouteToolLoopRetryOption
import com.glancemap.glancemapwearos.presentation.features.routetools.RouteToolModifyPreview
import com.glancemap.glancemapwearos.presentation.features.routetools.RouteToolOptions
import com.glancemap.glancemapwearos.presentation.features.routetools.RouteToolSaveResult
import com.glancemap.glancemapwearos.presentation.features.routetools.RouteToolSession
import com.glancemap.glancemapwearos.presentation.features.routetools.previewBeforeSaving
import com.glancemap.glancemapwearos.presentation.features.routetools.routeStylePresetFromSettingsValue
import com.glancemap.glancemapwearos.presentation.features.routetools.routeToolMultiPointDraftConnectorPoints
import com.glancemap.glancemapwearos.presentation.features.routetools.visibleRouteToolCreatePreview
import com.glancemap.glancemapwearos.presentation.features.routetools.withVisibleLoopDefaults
import com.glancemap.glancemapwearos.presentation.features.settings.SettingsViewModel
import com.glancemap.glancemapwearos.presentation.ui.rememberWearAdaptiveSpec
import com.glancemap.glancemapwearos.presentation.ui.rememberWearScreenSize
import kotlinx.coroutines.launch
import org.mapsforge.core.model.LatLong
import org.mapsforge.map.android.graphics.AndroidBitmap

@Suppress("CyclomaticComplexMethod", "FunctionNaming", "LongMethod", "LongParameterList")
@Composable
fun NavigateScreen(
    mapViewModel: MapViewModel,
    gpxViewModel: GpxViewModel,
    poiViewModel: PoiViewModel,
    settingsViewModel: SettingsViewModel,
    locationViewModel: LocationViewModel,
    traceRecordingViewModel: TraceRecordingViewModel,
    isAmbient: Boolean,
    isDeviceInteractive: Boolean,
    ambientTickMs: Long,
    firstRunSetupActive: Boolean = false,
    isNavigateDestination: Boolean = true,
    onNavigateTimeSuppressedChange: (Boolean) -> Unit = {},
    showNavigateTime: Boolean = true,
    navigateTimeFormat: String = SettingsRepository.TIME_FORMAT_24_HOUR,
    recordingDashboardExpandRequestToken: Long = 0L,
    recordingActionPromptRequestToken: Long = 0L,
    onRecordingTimeTap: () -> Unit = {},
    onRecordingTimeLongPress: () -> Unit = {},
    onMenuClick: () -> Unit,
    onCloseApp: () -> Unit,
    onOpenGpxToolsSettings: () -> Unit = {},
    onOpenMapBundles: (LatLong) -> Unit = {},
    terrainRuntime: WatchWorldWindRuntime? = null,
    compassViewModel: CompassViewModel = viewModel(),
    navigateViewModel: NavigateViewModel = viewModel(),
) {
    val resources = LocalResources.current
    val context = LocalContext.current
    val activeHikePublisher =
        remember(context.applicationContext) {
            WatchActiveHikePublisher(context.applicationContext)
        }
    val configuration = LocalConfiguration.current
    val adaptive = rememberWearAdaptiveSpec()
    val screenSize = rememberWearScreenSize()
    val density = LocalDensity.current
    val focusRequester = remember { FocusRequester() }
    val mapFocusState =
        remember(navigateViewModel) {
            NavigateMapFocusState(initialMapFocusMode = navigateViewModel.mapFocusMode.value)
        }
    SideEffect {
        BenchmarkTrace.mark("recompose.NavigateScreen")
    }
    val lifecycleState = rememberNavigateScreenLifecycleState(isDeviceInteractive = isDeviceInteractive)
    val isScreenResumed = lifecycleState.isScreenResumed
    val lastScreenResumeElapsedMs = lifecycleState.lastScreenResumeElapsedMs
    val menuClickWakeElapsedMs = lifecycleState.menuClickWakeElapsedMs
    val startRecordingWithActivityPermission =
        rememberRecordingStartWithActivityPermission(
            context = context,
            onStartRecording = traceRecordingViewModel::startRecording,
        )
    val menuClickGuardUntilElapsedMs = lifecycleState.menuClickGuardUntilElapsedMs

    // ---- UI STATE ----
    val initialUiState = remember(navigateViewModel) { navigateViewModel.currentStateSnapshot }
    val uiState by navigateViewModel.presentationState.collectAsState(initial = initialUiState)
    val navMode by navigateViewModel.navMode.collectAsState()
    val showCalibrationDialog = uiState.showCalibrationDialog
    val currentZoomLevel = uiState.currentZoomLevel

    // ---- Persisted Keep App Open ----
    val keepAppOpen by settingsViewModel.keepAppOpen.collectAsState()
    val keepAppOpenTipShown by settingsViewModel.keepAppOpenTipShown.collectAsState()
    var pendingKeepAppOpen by rememberSaveable { mutableStateOf(false) }
    var stayJustExplained by rememberSaveable { mutableStateOf(false) }
    var showKeepAppOpenInfoDialog by rememberSaveable { mutableStateOf(false) }
    var showNotificationPermissionDialog by rememberSaveable { mutableStateOf(false) }

    // ---- PERMISSIONS ----
    val notificationPermissionState =
        rememberNotificationPermissionState(context, refreshKey = firstRunSetupActive) { granted ->
            stayJustExplained = false
            if (granted && pendingKeepAppOpen) {
                settingsViewModel.setKeepAppOpen(true)
                pendingKeepAppOpen = false
            } else if (!granted) {
                pendingKeepAppOpen = false
            }
        }

    fun requestStayNotificationPermission() {
        when (stayNotificationAction(stayJustExplained)) {
            StayNotificationAction.REQUEST_PERMISSION -> {
                stayJustExplained = false
                notificationPermissionState.launchPermissionRequest()
            }
            StayNotificationAction.SHOW_EXPLANATION -> showNotificationPermissionDialog = true
        }
    }

    val locationPermissionState =
        rememberLocationPermissionState(context, refreshKey = firstRunSetupActive) { granted ->
            if (granted && pendingKeepAppOpen) {
                if (
                    notificationPermissionState.isPermissionRequired &&
                    !notificationPermissionState.hasNotificationPermission
                ) {
                    requestStayNotificationPermission()
                } else {
                    settingsViewModel.setKeepAppOpen(true)
                    pendingKeepAppOpen = false
                    stayJustExplained = false
                }
            } else if (!granted) {
                pendingKeepAppOpen = false
                stayJustExplained = false
            }
        }
    val notificationPermissionPromptState =
        notificationPermissionState.copy(
            launchPermissionRequest = ::requestStayNotificationPermission,
        )

    val hillshadeTerrainUnavailableEvent by mapViewModel.hillshadeTerrainUnavailableEvent.collectAsState()
    LaunchedEffect(hillshadeTerrainUnavailableEvent?.correlationId) {
        hillshadeTerrainUnavailableEvent?.let { event ->
            TerrainDiagnostics.record(
                event = "terrain_popup_shown",
                detail =
                    "correlationId=${event.correlationId} map=${event.mapIdentity} " +
                        "zoom=${event.zoomLevel} missingTiles=${event.missingTileCount}",
            )
        }
    }
    DemSetupBottomSheet(
        visible = hillshadeTerrainUnavailableEvent != null,
        reason = DemSetupReason.HILL_SHADING_VISIBLE_AREA,
        onDismiss = mapViewModel::dismissHillshadeTerrainUnavailable,
    )

    // ---- SETTINGS ----
    val navigateSettings = collectNavigateSettingsState(settingsViewModel)
    with<NavigateSettingsState, Unit>(navigateSettings) {
        // ---- VMS ----
        val selectedMapPath by mapViewModel.selectedMapPath.collectAsState()
        val terrain3dEnabled by settingsViewModel.terrain3dEnabled.collectAsState()
        val installedMapBounds by mapViewModel.installedMapBounds.collectAsState()
        val missingMapPromptDisabled by mapViewModel.missingMapPromptDisabled.collectAsState()
        val missingMapPromptDismissed by mapViewModel.missingMapPromptDismissed.collectAsState()
        val activeGpxDetails by gpxViewModel.activeGpxDetails.collectAsState()
        val turnByTurnGuidanceSession by gpxViewModel.turnByTurnGuidanceSession.collectAsState()
        val turnByTurnGuidancePaused by gpxViewModel.turnByTurnGuidancePaused.collectAsState()
        val activeTurnByTurnGuidanceSession =
            if (turnByTurnGuidancePaused) {
                null
            } else {
                turnByTurnGuidanceSession
            }
        val effectiveNavigationMarkerAnchorMode =
            if (turnByTurnGuidanceSession != null) {
                SettingsRepository.NAVIGATION_MARKER_ANCHOR_LOWER
            } else {
                navigationMarkerAnchorMode
            }
        val activePoiOverlaySources by poiViewModel.activeOverlaySources.collectAsState()
        val navigateTarget by poiViewModel.navigateTarget.collectAsState()
        val offlinePoiSearchUiState by poiViewModel.offlineSearchUiState.collectAsState()
        val traceRecordingState by traceRecordingViewModel.recordingPresentationState.collectAsState()
        val recordingSampleIntervalSeconds by settingsViewModel.recordingSampleIntervalSeconds.collectAsState()
        val recordingScreenOffSampleIntervalSeconds by settingsViewModel.recordingScreenOffSampleIntervalSeconds
            .collectAsState()
        val turnByTurnGpsIntervalSeconds by settingsViewModel.turnByTurnGpsIntervalSeconds.collectAsState()
        val turnByTurnScreenOffGpsIntervalSeconds by settingsViewModel.turnByTurnScreenOffGpsIntervalSeconds
            .collectAsState()
        val recordingScreenOnGpsEnabled =
            recordingSampleIntervalSeconds != SettingsRepository.RECORDING_SAMPLE_INTERVAL_DISABLED_SECONDS
        val recordingScreenOffGpsEnabled =
            when (recordingScreenOffSampleIntervalSeconds) {
                SettingsRepository.GPS_INTERVAL_SAME_AS_SCREEN_ON_SECONDS -> recordingScreenOnGpsEnabled
                SettingsRepository.RECORDING_SAMPLE_INTERVAL_DISABLED_SECONDS -> false
                else -> true
            }
        val turnByTurnScreenOnGpsEnabled =
            turnByTurnGpsIntervalSeconds != SettingsRepository.RECORDING_SAMPLE_INTERVAL_DISABLED_SECONDS
        val turnByTurnScreenOffGpsEnabled =
            when (turnByTurnScreenOffGpsIntervalSeconds) {
                SettingsRepository.GPS_INTERVAL_SAME_AS_SCREEN_ON_SECONDS -> turnByTurnScreenOnGpsEnabled
                SettingsRepository.RECORDING_SAMPLE_INTERVAL_DISABLED_SECONDS -> false
                else -> true
            }
        val recordingStatusMessage =
            rememberRecordingStatusMessage(
                state = traceRecordingState,
                traceRecordingViewModel = traceRecordingViewModel,
            )

        val mapZoomState =
            rememberNavigateMapZoomState(
                configuration = configuration,
                density = density,
                zoomDefaultScaleMeters = zoomDefaultScaleMeters,
                zoomMinScaleMeters = zoomMinScaleMeters,
                zoomMaxScaleMeters = zoomMaxScaleMeters,
            )
        val zoomDefault = mapZoomState.default
        val zoomMin = mapZoomState.min
        val zoomMax = mapZoomState.max

        // Inspection UI state
        val inspectionUiState by gpxViewModel.inspectionUiState.collectAsState()

        // A/B marker points
        val selectedPointA by gpxViewModel.selectedPointA.collectAsState()
        val selectedPointB by gpxViewModel.selectedPointB.collectAsState()
        val selectingGpxPointB by gpxViewModel.selectingPointB.collectAsState()
        var shortcutTrayExpanded by rememberSaveable { mutableStateOf(false) }
        var showRouteToolsPanel by rememberSaveable { mutableStateOf(false) }
        var routeToolOptions by rememberSaveable(stateSaver = routeToolOptionsSaver) {
            mutableStateOf(RouteToolOptions())
        }
        var routeToolSession by rememberSaveable(stateSaver = routeToolSessionSaver) {
            mutableStateOf<RouteToolSession?>(null)
        }
        var poiCreationSelectionActive by rememberSaveable { mutableStateOf(false) }
        var showPoiCreationChoiceDialog by rememberSaveable { mutableStateOf(false) }
        var showPoiCoordinateEntryDialog by rememberSaveable { mutableStateOf(false) }
        var mapLongPressTarget by remember { mutableStateOf<LatLong?>(null) }
        var mapLongPressRequestId by remember { mutableLongStateOf(0L) }
        var completedRouteToolDraft by remember { mutableStateOf<RouteToolSession?>(null) }
        var routeToolExecutionInProgress by remember { mutableStateOf(false) }
        var routeToolExecutionStatus by remember { mutableStateOf<String?>(null) }
        var routeToolExecutionMessage by remember { mutableStateOf<String?>(null) }
        var routeToolLoopRetryOptions by remember { mutableStateOf<List<RouteToolLoopRetryOption>>(emptyList()) }
        var routeToolResult by remember { mutableStateOf<RouteToolSaveResult?>(null) }
        var routeToolRenameInProgress by remember { mutableStateOf(false) }
        var routeToolRenameError by remember { mutableStateOf<String?>(null) }
        var routeToolPreview by remember { mutableStateOf<RouteToolModifyPreview?>(null) }
        var routeToolCreatePreview by remember { mutableStateOf<RouteToolCreatePreview?>(null) }
        var routeToolCreatePreviewInProgress by remember { mutableStateOf(false) }
        var routeToolCreatePreviewMessage by remember { mutableStateOf<String?>(null) }
        var routeToolPreflightMessage by remember { mutableStateOf<String?>(null) }
        var createdPoiCreateInProgress by remember { mutableStateOf(false) }
        var createdPoiPendingRename by remember { mutableStateOf<UserPoiRecord?>(null) }
        var showCreatedPoiRenameDialog by remember { mutableStateOf(false) }
        var createdPoiRenameInProgress by remember { mutableStateOf(false) }
        var createdPoiRenameError by remember { mutableStateOf<String?>(null) }
        val scope = rememberCoroutineScope()

        // ---- Should track location? ----
        val runtimeState =
            rememberNavigateRuntimeState(
                isAmbient = isAmbient,
                isDeviceInteractive = isDeviceInteractive,
                isScreenResumed = isScreenResumed,
                hasLocationPermission = locationPermissionState.hasLocationPermission,
                offlineMode = offlineMode,
                generalGpsInAmbient = keepGpsInAmbient,
                traceRecordingState = traceRecordingState,
                recordingScreenOnGpsEnabled = recordingScreenOnGpsEnabled,
                recordingScreenOffGpsEnabled = recordingScreenOffGpsEnabled,
                turnByTurnScreenOnGpsEnabled = turnByTurnScreenOnGpsEnabled,
                turnByTurnScreenOffGpsEnabled = turnByTurnScreenOffGpsEnabled,
                turnByTurnActive = turnByTurnGuidanceSession != null,
                turnByTurnPaused = turnByTurnGuidancePaused,
                turnByTurnGpsInAmbient = turnByTurnScreenOffGpsEnabled,
                locationViewModel = locationViewModel,
            )
        val screenState = runtimeState.screenState
        val shouldTrackLocation = runtimeState.shouldTrackLocation
        val configuredMarkerGpsIntervalMs =
            remember(
                runtimeState.reason,
                screenState,
                recordingSampleIntervalSeconds,
                recordingScreenOffSampleIntervalSeconds,
                turnByTurnGpsIntervalSeconds,
                turnByTurnScreenOffGpsIntervalSeconds,
            ) {
                expectedMarkerGpsIntervalMs(
                    runtimeReason = runtimeState.reason,
                    screenState = screenState,
                    recordingSampleIntervalSeconds = recordingSampleIntervalSeconds,
                    recordingScreenOffSampleIntervalSeconds = recordingScreenOffSampleIntervalSeconds,
                    turnByTurnGpsIntervalSeconds = turnByTurnGpsIntervalSeconds,
                    turnByTurnScreenOffGpsIntervalSeconds = turnByTurnScreenOffGpsIntervalSeconds,
                )
            }
        val serviceEffectiveGpsIntervalMs by locationViewModel.effectiveGpsIntervalMs.collectAsState()
        val expectedMarkerGpsIntervalMs =
            resolveMarkerGpsIntervalMs(
                serviceEffectiveIntervalMs = serviceEffectiveGpsIntervalMs,
                configuredIntervalMs = configuredMarkerGpsIntervalMs,
            )
        val effectiveNavMode = if (offlineMode || navigateTarget != null) NavMode.PANNING else navMode
        // ---- Heading + Accuracy ----
        val compassUiState =
            rememberNavigateCompassUiState(
                compassViewModel = compassViewModel,
                screenState = screenState,
                isScreenResumed = isScreenResumed,
                offlineMode = offlineMode,
                northReferenceMode = northReferenceMode,
                compassProviderMode = compassProviderMode,
                headingSourceMode = headingSourceMode,
                navigationMarkerStyleSetting = navigationMarkerStyleSetting,
                compassConeAccuracyColorsEnabled = compassConeAccuracyColorsEnabled,
                density = density,
                screenSize = screenSize,
            )
        val compassRenderState = compassUiState.renderState
        val compassAccuracy = compassUiState.accuracy
        val magneticInterference = compassUiState.magneticInterference
        val selectedCompassProviderType = compassUiState.providerType
        val navigationMarkerStyle = compassUiState.markerStyle
        val navigationMarkerSizePx = compassUiState.markerSizePx
        val showCompassConeOverlay = compassUiState.showCompassConeOverlay
        val compassConeBaseSizePx = compassUiState.coneBaseSizePx
        val compassConeQuality = compassUiState.coneQuality
        val compassConeHeadingErrorDeg = compassUiState.coneHeadingErrorDeg

        // ---- MAP OBJECTS ----
        val mapHolder: MapHolder =
            remember(zoomDefault, zoomMin, zoomMax) {
                mapViewModel.getOrCreateMapHolder(
                    context = context,
                    zoomDefault = zoomDefault,
                    zoomMin = zoomMin,
                    zoomMax = zoomMax,
                )
            }

        LaunchedEffect(mapHolder) {
            mapViewModel.setMapRenderer(mapHolder.renderer)
        }

        LaunchedEffect(mapHolder, selectedMapPath) {
            val mapView = mapHolder.mapView
            val center = mapView.model.mapViewPosition.center
            mapZoomState.updateReference(center, mapView.width)
        }

        LaunchedEffect(mapHolder, northReferenceMode) {
            if (northReferenceMode != SettingsRepository.NORTH_REFERENCE_TRUE) return@LaunchedEffect
            val center = mapHolder.mapView.model.mapViewPosition.center
            compassViewModel.primeDeclinationFromApproximateLocation(
                latitude = center.latitude,
                longitude = center.longitude,
            )
        }

        val navigationMarkerBitmap =
            remember(navigationMarkerStyle, navigationMarkerSizePx) {
                val bitmap =
                    createNavigationMarkerBitmap(
                        style = navigationMarkerStyle,
                        sizePx = navigationMarkerSizePx,
                    )
                AndroidBitmap(bitmap)
            }
        val historicalNavigationMarkerBitmap =
            remember(navigationMarkerStyle, navigationMarkerSizePx) {
                AndroidBitmap(
                    createNavigationMarkerBitmap(
                        style = navigationMarkerStyle,
                        sizePx = navigationMarkerSizePx,
                        fillColor = NAVIGATION_MARKER_HISTORICAL_ARGB,
                    ),
                )
            }
        DisposableEffect(navigationMarkerBitmap, historicalNavigationMarkerBitmap) {
            onDispose {
                navigationMarkerBitmap.decrementRefCount()
                historicalNavigationMarkerBitmap.decrementRefCount()
            }
        }

        NavigateCompassEffects(
            compassViewModel = compassViewModel,
            compassProviderType = selectedCompassProviderType,
            screenState = screenState,
            isOfflineMode = offlineMode,
        )

        // In follow modes, keep user location centered at all times.
        // autoRecenterEnabled only controls whether we exit panning automatically.
        val shouldFollowPosition = effectiveNavMode != NavMode.PANNING

        // Ensure zoom initialised once
        LaunchedEffect(zoomDefault) {
            navigateViewModel.initZoom(zoomDefault)
        }

        NavigateCalibrationEffects(
            compassViewModel = compassViewModel,
            compassProviderType = selectedCompassProviderType,
            compassAccuracy = compassAccuracy,
            magneticInterference = magneticInterference,
            navMode = effectiveNavMode,
            isAmbient = isAmbient,
            promptForCalibration = promptForCalibration,
            showCalibrationDialog = showCalibrationDialog,
            onShowCalibrationDialog = { navigateViewModel.setCalibrationDialogVisible(true) },
            onHideCalibrationDialog = { navigateViewModel.setCalibrationDialogVisible(false) },
            onApplyRecalibration = { compassViewModel.recalibrate() },
            onRecalibrationSucceeded = compassUiState.onCalibrationSucceeded,
        )

        val screenActions =
            rememberNavigateScreenActions(
                context = context,
                settingsViewModel = settingsViewModel,
                locationPermissionState = locationPermissionState,
                notificationPermissionState = notificationPermissionPromptState,
                keepAppOpen = keepAppOpen,
                keepAppOpenTipShown = keepAppOpenTipShown,
                offlineMode = offlineMode,
                setPendingKeepAppOpen = { pendingKeepAppOpen = it },
                setShowKeepAppOpenInfoDialog = { showKeepAppOpenInfoDialog = it },
                setShortcutTrayExpanded = { shortcutTrayExpanded = it },
                isShortcutTrayExpanded = shortcutTrayExpanded,
            )

        fun enterMapFocus(source: String = "shortcut") {
            if (source == "shortcut") screenActions.triggerHaptic()
            mapFocusState.enter { shortcutTrayExpanded = false }
            navigateViewModel.mapFocusMode.value = true
            DebugTelemetry.log("NavigationTelemetry", "event=map_focus_enter source=$source")
        }

        fun exitMapFocus(source: String) {
            if (!mapFocusState.mapFocusMode) return
            if (source == "button") screenActions.triggerHaptic()
            shortcutTrayExpanded = false
            mapFocusState.exit()
            navigateViewModel.mapFocusMode.value = false
            DebugTelemetry.log("NavigationTelemetry", "event=map_focus_exit source=$source")
        }

        var autoRecenterTouchDown by remember { mutableStateOf(false) }
        var autoRecenterInteraction by remember { mutableLongStateOf(0L) }
        MapFocusAutoTimer(
            enabled = autoRecenterEnabled,
            delaySeconds = autoRecenterDelay,
            available = effectiveNavMode == NavMode.PANNING && !offlineMode && !autoRecenterTouchDown,
            interaction = autoRecenterInteraction,
            onEnter = navigateViewModel::onRecenterRequested,
        )

        if (isAmbient) {
            AmbientScreen(
                ambientTick = ambientTickMs,
                timeFormat = navigateTimeFormat,
            )
            return
        }

        var pendingPoiFocusTarget by remember { mutableStateOf<PoiNavigateTarget?>(null) }

        val mapView = mapHolder.mapView

        LaunchedEffect(navigateTarget, mapView, zoomMin, zoomMax) {
            val target = navigateTarget ?: return@LaunchedEffect
            navigateViewModel.onUserPanStarted()
            mapView.setCenter(LatLong(target.lat, target.lon))
            val focusZoom =
                poiFocusZoomLevel(
                    mapView = mapView,
                    latitude = target.lat,
                    minZoom = zoomMin,
                    maxZoom = zoomMax,
                )
            MapZoomChangeAttribution.prepare(mapView, "poi_focus")
            mapView.model.mapViewPosition.setZoomLevel(focusZoom.toByte(), false)
            navigateViewModel.onZoomChanged(focusZoom)
            pendingPoiFocusTarget = target
            poiViewModel.consumeNavigateTarget()
        }

        val locationUiState =
            rememberNavigateLocationUiState(
                mapView = mapView,
                locationViewModel = locationViewModel,
                compassViewModel = compassViewModel,
                navigateViewModel = navigateViewModel,
                shouldTrackLocation = shouldTrackLocation,
                shouldFollowPosition = shouldFollowPosition,
                screenState = screenState,
                expectedGpsIntervalMs = expectedMarkerGpsIntervalMs,
                markerTrustExpectedGpsIntervalMs = configuredMarkerGpsIntervalMs,
                isBikeActivityProfile = activityProfile == SettingsRepository.ACTIVITY_PROFILE_BIKE,
                navigationMarkerBitmap = navigationMarkerBitmap,
                historicalNavigationMarkerBitmap = historicalNavigationMarkerBitmap,
                retainedLocationAnchor = navigateViewModel.currentStateSnapshot.retainedLocationAnchor,
                suppressLocationMarker = offlineMode,
                navigationMarkerAnchorMode = effectiveNavigationMarkerAnchorMode,
            )

        val locationMarker = locationUiState.locationMarker
        val gpsIndicatorState = locationUiState.gpsIndicatorState
        val effectiveGpsIndicatorState =
            if (offlineMode) {
                GpsFixIndicatorState.UNAVAILABLE
            } else {
                gpsIndicatorState
            }
        val gpsSignalSnapshot by locationViewModel.gpsSignalSnapshot.collectAsState()
        LaunchedEffect(routeToolPreflightMessage, gpsSignalSnapshot.lastFixFresh) {
            if (routeToolPreflightMessage == resources.getString(R.string.navigation_waiting_for_gps) &&
                gpsSignalSnapshot.lastFixFresh
            ) {
                routeToolPreflightMessage = null
            }
        }
        val rawCurrentLocation by locationViewModel.currentLocation.collectAsState()
        val gpsFixFreshForAccuracyCircle =
            locationUiState.locationMarkerTrustState == LocationMarkerTrustState.CURRENT
        val watchGpsDegradedWarning = locationUiState.watchGpsDegradedWarning
        val gpsEnvironmentWarning = locationUiState.gpsEnvironmentWarning
        val mapAppearanceApplyInProgress by mapViewModel.mapAppearanceApplyInProgress.collectAsState()
        val slopeOverlayToggleEnabled by mapViewModel.reliefOverlayToggleEnabled.collectAsState()
        var slopeOverlayState by remember {
            mutableStateOf(
                MapRenderer.ReliefOverlayState(
                    enabled = false,
                    processing = false,
                    progressPercent = null,
                ),
            )
        }

        DisposableEffect(mapHolder) {
            val listener: (MapRenderer.ReliefOverlayState) -> Unit = { state ->
                slopeOverlayState = state
            }
            mapHolder.renderer.addReliefOverlayStateListener(listener)
            onDispose {
                mapHolder.renderer.removeReliefOverlayStateListener(listener)
            }
        }

        // All overlays + popups + yellow A/B markers
        var renderedMapRotationDeg by remember { mutableFloatStateOf(0f) }
        var renderedCompassHeadingDeg by
            remember {
                mutableFloatStateOf(
                    resolveNavigateInitialRenderedHeadingDeg(
                        renderState = compassRenderState,
                        nowElapsedMs = SystemClock.elapsedRealtime(),
                    ),
                )
            }
        var visiblePoiMarkers by remember { mutableStateOf<List<PoiOverlayMarker>>(emptyList()) }
        val markerMotionDebugOverlayRefreshEnabled =
            shouldRefreshMarkerMotionDebugOverlay(
                gpsDebugTelemetry = gpsDebugTelemetry,
                gpsDebugTelemetryPopupEnabled = gpsDebugTelemetryPopupEnabled,
                offlineMode = offlineMode,
                screenState = screenState,
            )
        val markerMotionDebugOverlayLabel =
            rememberMarkerMotionDebugOverlayLabel(
                refreshEnabled = markerMotionDebugOverlayRefreshEnabled,
                renderState = compassRenderState,
                renderedHeadingDeg = renderedCompassHeadingDeg,
            )
        val displayedRouteToolCreatePreview =
            visibleRouteToolCreatePreview(
                session = routeToolSession,
                createPreview = routeToolCreatePreview,
                createPreviewInProgress = routeToolCreatePreviewInProgress,
            )
        val routeToolDraftConnectorPoints =
            routeToolMultiPointDraftConnectorPoints(
                session = routeToolSession,
                visibleCreatePreview = displayedRouteToolCreatePreview,
                createPreviewInProgress = routeToolCreatePreviewInProgress,
            )
        MapOverlays(
            mapViewModel = mapViewModel,
            mapHolder = mapHolder,
            activeGpxDetails = activeGpxDetails,
            routeToolPreviewPoints =
                routeToolPreview?.previewPoints
                    ?: displayedRouteToolCreatePreview?.previewPoints
                    ?: emptyList(),
            recordingTraceState = traceRecordingState,
            recordingTraceFollowsMarker = traceRecordingState.active && !traceRecordingState.paused,
            routeToolCreatePreviewActive = displayedRouteToolCreatePreview != null,
            routeToolDraftPoints = routeToolDraftConnectorPoints,
            poiViewModel = poiViewModel,
            activePoiOverlaySources = activePoiOverlaySources,
            poiMarkerSizePx = poiIconSizePx,
            poiMarkerStyle = poiMarkerStyle,
            gpxTrackColor = gpxTrackColor,
            gpxTrackColorMode = gpxTrackColorMode,
            gpxTrackWidth = gpxTrackWidth,
            gpxTrackOpacityPercent = gpxTrackOpacityPercent,
            gpxTrackDirectionArrowsEnabled = gpxTrackDirectionArrowsEnabled,
            compassRenderStateFlow = compassViewModel.renderState,
            compassInteractive = isScreenResumed && screenState.isInteractive && !offlineMode,
            navMode = effectiveNavMode,
            forceNorthUpInPanning = offlineMode,
            showRealMarkerInCompassMode = true,
            showCompassConeOverlay = showCompassConeOverlay,
            compassConeBaseSizePx = compassConeBaseSizePx,
            compassQuality = compassConeQuality,
            compassHeadingErrorDeg = compassConeHeadingErrorDeg,
            gpsAccuracyCircleEnabled = gpsAccuracyCircleEnabled && !offlineMode,
            gpsFixAccuracyM = gpsSignalSnapshot.effectiveAccuracyMeters(),
            gpsFixFresh = gpsFixFreshForAccuracyCircle,
            gpsFixSpeedMps = locationUiState.lastFixSpeedMps,
            gpsFixBearingDeg = locationUiState.lastFixBearingDeg,
            renderedHeadingDeg = renderedCompassHeadingDeg,
            locationMarker = locationMarker,
            navigationMarkerAnchorMode = effectiveNavigationMarkerAnchorMode,
            inspectionUiState = inspectionUiState,
            selectedPointA = selectedPointA,
            selectedPointB = selectedPointB,
            onDismissInspection = { gpxViewModel.dismissInspection() },
            onStartSelectB = { gpxViewModel.startSelectingB() },
            isMetric = isMetric,
            onRenderedHeadingChanged = { renderedCompassHeadingDeg = it },
            onRenderedMapRotationChanged = { renderedMapRotationDeg = it },
            onPoiMarkersSnapshotChanged = { markers -> visiblePoiMarkers = markers },
        )
        NavigateCompassWakeTelemetry(
            isScreenResumed = isScreenResumed,
            screenState = screenState,
            isOfflineMode = offlineMode,
            renderState = compassRenderState,
            renderedHeadingDeg = renderedCompassHeadingDeg,
            renderedMapRotationDeg = renderedMapRotationDeg,
        )

        NavigateBackHandler(
            mapFocusMode = mapFocusState.mapFocusMode,
            onExitMapFocus = { exitMapFocus("back") },
            createdPoiCreateInProgress = createdPoiCreateInProgress,
            completedRouteToolDraftActive = completedRouteToolDraft != null,
            routeToolExecutionInProgress = routeToolExecutionInProgress,
            routeToolSessionActive = routeToolSession != null,
            showPoiCreationChoiceDialog = showPoiCreationChoiceDialog,
            showPoiCoordinateEntryDialog = showPoiCoordinateEntryDialog,
            showCreatedPoiRenameDialog = showCreatedPoiRenameDialog,
            createdPoiRenameInProgress = createdPoiRenameInProgress,
            poiCreationSelectionActive = poiCreationSelectionActive,
            showRouteToolsPanel = showRouteToolsPanel,
            shortcutTrayExpanded = shortcutTrayExpanded,
            backButtonExitsNavigation = backButtonExitsNavigation,
            backButtonClosesApp = backButtonClosesApp,
            onCloseApp = onCloseApp,
            onDismissCompletedRouteToolDraft = {
                completedRouteToolDraft = null
                routeToolPreview = null
            },
            onCancelRouteToolSession = {
                routeToolSession = null
                routeToolCreatePreview = null
                routeToolCreatePreviewMessage = null
                routeToolCreatePreviewInProgress = false
            },
            onDismissPoiCreationChoiceDialog = { showPoiCreationChoiceDialog = false },
            onDismissPoiCoordinateEntryDialog = { showPoiCoordinateEntryDialog = false },
            onDismissCreatedPoiRename = {
                showCreatedPoiRenameDialog = false
                createdPoiPendingRename = null
                createdPoiRenameError = null
                poiCreationSelectionActive = false
            },
            onCancelPoiCreation = {
                poiCreationSelectionActive = false
            },
            onDismissRouteToolsPanel = {
                showRouteToolsPanel = false
                routeToolPreview = null
                routeToolCreatePreview = null
                routeToolCreatePreviewMessage = null
                routeToolCreatePreviewInProgress = false
                poiViewModel.clearOfflinePoiSearch()
            },
            onDismissShortcutTray = { shortcutTrayExpanded = false },
            onMenuClick = onMenuClick,
        )

        val reshapePreviewInspectDraft =
            completedRouteToolDraft?.takeIf { draft ->
                draft.options.toolKind == RouteToolKind.MODIFY &&
                    draft.options.modifyMode.previewBeforeSaving &&
                    routeToolPreview != null
            }
        val reshapePreviewInspectMode = reshapePreviewInspectDraft != null
        val routeModifyPreviewTitle =
            reshapePreviewInspectDraft?.options?.modifyMode?.let { mode ->
                when (mode) {
                    RouteModifyMode.RESHAPE_ROUTE -> stringResource(R.string.navigate_reshape_preview)
                    RouteModifyMode.TRIM_START_TO_HERE -> stringResource(R.string.navigate_change_start_preview)
                    RouteModifyMode.TRIM_END_FROM_HERE -> stringResource(R.string.navigate_change_end_preview)
                    else -> stringResource(R.string.navigate_gpx_preview)
                }
            } ?: stringResource(R.string.navigate_gpx_preview)
        val routeModifyPreviewInstruction =
            reshapePreviewInspectDraft?.options?.modifyMode?.let { mode ->
                when (mode) {
                    RouteModifyMode.RESHAPE_ROUTE -> stringResource(R.string.navigate_inspect_the_reroute_then_save)
                    RouteModifyMode.TRIM_START_TO_HERE ->
                        stringResource(
                            R.string.navigate_inspect_the_new_start_then_save,
                        )
                    RouteModifyMode.TRIM_END_FROM_HERE ->
                        stringResource(
                            R.string.navigate_inspect_the_new_end_then_save,
                        )
                    else -> stringResource(R.string.navigate_inspect_the_edit_then_save)
                }
            } ?: stringResource(R.string.navigate_inspect_the_edit_then_save)
        val startupCentering =
            NavigateStartupCenteringEffects(
                offlineMode = offlineMode,
                shouldTrackLocation = shouldTrackLocation,
                shouldFollowPosition = shouldFollowPosition,
                isScreenInteractive = isScreenResumed && screenState.isInteractive,
                startupLocation = rawCurrentLocation,
                gpsSignalSnapshot = gpsSignalSnapshot,
                locationMarkerLatLong = locationMarker?.latLong,
                lastKnownLocation = uiState.lastKnownLocation,
                retainedLocationAnchor = navigateViewModel.currentStateSnapshot.retainedLocationAnchor,
                startupMapFallbackState = uiState.startupMapFallbackState,
                onStartupMapFallbackEvent = navigateViewModel::onStartupMapFallbackEvent,
                navigateTarget = navigateTarget,
                pendingPoiFocusTarget = pendingPoiFocusTarget,
                mapView = mapView,
                mapViewModel = mapViewModel,
                selectedMapPath = selectedMapPath,
                activeGpxDetails = activeGpxDetails,
            )
        val recenterTarget = startupCentering.recenterTarget
        val guidanceRuntime =
            rememberNavigateGuidanceRuntime(
                context = context,
                gpxViewModel = gpxViewModel,
                activeSession = activeTurnByTurnGuidanceSession,
                session = turnByTurnGuidanceSession,
                paused = turnByTurnGuidancePaused,
                rawCurrentLocation = rawCurrentLocation,
                recenterTarget = recenterTarget,
                offlineMode = offlineMode,
                routeStartBehavior = turnByTurnRouteStartBehavior,
                reverseSuggestionMode = turnByTurnReverseSuggestionMode,
                offRouteThresholdMeters = turnByTurnOffRouteThresholdMeters,
                hapticsEnabled = turnByTurnHapticsEnabled,
                voiceGuidanceEnabled = turnByTurnVoiceGuidanceEnabled,
                turnAlertsMode = turnByTurnTurnAlertsMode,
                offRouteAlertsEnabled = turnByTurnOffRouteAlertsEnabled,
                offRouteRepeatSeconds = turnByTurnOffRouteRepeatSeconds,
                guidanceGpsInAmbient = turnByTurnGpsInAmbient,
                brouterGuideBackEnabled = true,
                lastScreenResumeElapsedMs = lastScreenResumeElapsedMs,
                isMetric = isMetric,
                activityProfile = activityProfile,
                userWeightKg = userWeightKg,
                backpackWeightKg = backpackWeightKg,
                bikeWeightKg = bikeWeightKg,
                recordingActive = traceRecordingState.active,
                recordingSampleIntervalSeconds = recordingSampleIntervalSeconds,
                gpxFlatSpeedMps = gpxFlatSpeedMps,
                gpxAdvancedEtaEnabled = gpxAdvancedEtaEnabled,
                gpxStaminaAdjustmentEnabled = gpxStaminaAdjustmentEnabled,
                gpxUphillVerticalMetersPerHour = gpxUphillVerticalMetersPerHour,
                gpxDownhillVerticalMetersPerHour = gpxDownhillVerticalMetersPerHour,
            )
        val adaptiveTurnByTurnScreenOffIntervalMs =
            if (
                turnByTurnScreenOffGpsIntervalSeconds ==
                SettingsRepository.GPS_INTERVAL_ADAPTIVE_SCREEN_OFF_SECONDS &&
                screenState.isNonInteractive &&
                activeTurnByTurnGuidanceSession != null
            ) {
                resolveAdaptiveTurnByTurnScreenOffIntervalMs(
                    state = guidanceRuntime.state,
                    currentSpeedMps = rawCurrentLocation?.speed,
                    activityProfile = activityProfile,
                )
            } else {
                null
            }
        LaunchedEffect(adaptiveTurnByTurnScreenOffIntervalMs) {
            locationViewModel.setTurnByTurnScreenOffIntervalOverride(
                intervalMs = adaptiveTurnByTurnScreenOffIntervalMs,
            )
        }
        DisposableEffect(locationViewModel) {
            onDispose {
                locationViewModel.setTurnByTurnScreenOffIntervalOverride(intervalMs = null)
            }
        }

        LaunchedEffect(
            guidanceRuntime.state,
            turnByTurnGuidancePaused,
            turnByTurnGuidanceSession?.trackId,
            turnByTurnGuidanceSession?.trackTitle,
            traceRecordingState.active,
            traceRecordingState.paused,
            traceRecordingState.distanceMeters,
            traceRecordingState.startedAtMillis,
            traceRecordingState.pausedAtMillis,
            traceRecordingState.accumulatedPausedMillis,
            traceRecordingState.externalSpeedMps,
            traceRecordingState.latestLivePoint,
        ) {
            activeHikePublisher.publish(
                if (guidanceRuntime.state.active || turnByTurnGuidancePaused) {
                    guidanceRuntime.state.toActiveHikeSnapshot(
                        routeId = turnByTurnGuidanceSession?.trackId,
                        paused = turnByTurnGuidancePaused,
                        pausedRouteTitle = turnByTurnGuidanceSession?.trackTitle,
                    )
                } else if (traceRecordingState.active) {
                    traceRecordingViewModel.uiState.value.toActiveHikeSnapshot()
                } else {
                    guidanceRuntime.state.toActiveHikeSnapshot(
                        routeId = null,
                        paused = false,
                        pausedRouteTitle = null,
                    )
                },
                recording = traceRecordingViewModel.uiState.value,
            )
        }

        LaunchedEffect(
            effectiveNavigationMarkerAnchorMode,
            effectiveNavMode,
            recenterTarget,
            mapView,
        ) {
            if (!offlineMode && effectiveNavMode != NavMode.PANNING) {
                recenterTarget?.let { mapView.setCenterForNavigationMarker(it, effectiveNavigationMarkerAnchorMode) }
            }
        }

        val defaultRouteToolOptions =
            remember(
                gpxToolRouteStyle,
                gpxToolUseElevation,
                gpxToolAllowFerries,
                gpxToolCustomHikeParams,
            ) {
                RouteToolOptions(
                    routeStyle = routeStylePresetFromSettingsValue(gpxToolRouteStyle),
                    useElevation = gpxToolUseElevation,
                    allowFerries = gpxToolAllowFerries,
                    customHikeParams = gpxToolCustomHikeParams,
                )
            }

        val routeToolActions =
            rememberNavigateRouteToolActions(
                context = context,
                scope = scope,
                mapView = mapView,
                gpxViewModel = gpxViewModel,
                poiViewModel = poiViewModel,
                locationViewModel = locationViewModel,
                recenterTarget = recenterTarget,
                gpsSignalSnapshot = gpsSignalSnapshot,
                offlineMode = offlineMode,
                activeGpxDetailsCount = activeGpxDetails.size,
                selectedMapPath = selectedMapPath,
                triggerHaptic = screenActions.triggerHaptic,
                routeToolOptions = routeToolOptions,
                routeToolDefaultOptions = defaultRouteToolOptions,
                setRouteToolOptions = { routeToolOptions = it },
                routeToolSession = routeToolSession,
                setRouteToolSession = { routeToolSession = it },
                setCompletedRouteToolDraft = { completedRouteToolDraft = it },
                routeToolExecutionInProgress = routeToolExecutionInProgress,
                setRouteToolExecutionInProgress = { routeToolExecutionInProgress = it },
                setRouteToolExecutionStatus = { routeToolExecutionStatus = it },
                setRouteToolExecutionMessage = { routeToolExecutionMessage = it },
                setRouteToolLoopRetryOptions = { routeToolLoopRetryOptions = it },
                setRouteToolResult = { routeToolResult = it },
                setRouteToolRenameInProgress = { routeToolRenameInProgress = it },
                setRouteToolRenameError = { routeToolRenameError = it },
                setRouteToolPreview = { routeToolPreview = it },
                routeToolCreatePreview = routeToolCreatePreview,
                setRouteToolCreatePreview = { routeToolCreatePreview = it },
                routeToolCreatePreviewInProgress = routeToolCreatePreviewInProgress,
                setRouteToolCreatePreviewInProgress = { routeToolCreatePreviewInProgress = it },
                routeToolCreatePreviewMessage = routeToolCreatePreviewMessage,
                setRouteToolCreatePreviewMessage = { routeToolCreatePreviewMessage = it },
                setRouteToolPreflightMessage = { routeToolPreflightMessage = it },
                setShortcutTrayExpanded = { shortcutTrayExpanded = it },
                setShowRouteToolsPanel = { showRouteToolsPanel = it },
                setPoiCreationSelectionActive = { poiCreationSelectionActive = it },
                createdPoiCreateInProgress = createdPoiCreateInProgress,
                setCreatedPoiCreateInProgress = { createdPoiCreateInProgress = it },
                setCreatedPoiPendingRename = { createdPoiPendingRename = it },
                setCreatedPoiRenameError = { createdPoiRenameError = it },
                setShowCreatedPoiRenameDialog = { showCreatedPoiRenameDialog = it },
            )

        NavigateScreenDialogsHost(
            showKeepAppOpenInfoDialog = showKeepAppOpenInfoDialog,
            helpDialogMaxHeight = adaptive.helpDialogMaxHeight,
            onContinueKeepAppOpen = {
                showKeepAppOpenInfoDialog = false
                if (pendingKeepAppOpen) {
                    stayJustExplained = true
                    screenActions.continueKeepAppOpenEnableFlow()
                    if (!pendingKeepAppOpen) stayJustExplained = false
                } else {
                    settingsViewModel.setKeepAppOpen(false)
                }
            },
            onDismissKeepAppOpen = {
                showKeepAppOpenInfoDialog = false
                pendingKeepAppOpen = false
                stayJustExplained = false
            },
            showNotificationPermissionDialog = showNotificationPermissionDialog,
            onContinueNotificationPermission = {
                showNotificationPermissionDialog = false
                notificationPermissionState.launchPermissionRequest()
            },
            onDismissNotificationPermission = {
                showNotificationPermissionDialog = false
                pendingKeepAppOpen = false
            },
            showPoiCreationChoiceDialog = showPoiCreationChoiceDialog,
            showPoiCoordinateEntryDialog = showPoiCoordinateEntryDialog,
            onDismissPoiCreationChoiceDialog = { showPoiCreationChoiceDialog = false },
            onOpenPoiCoordinateEntryDialog = {
                showPoiCreationChoiceDialog = false
                showPoiCoordinateEntryDialog = true
            },
            onDismissPoiCoordinateEntryDialog = { showPoiCoordinateEntryDialog = false },
            mapLongPressTarget = mapLongPressTarget,
            onCreatePoiAtMapLongPress = { target ->
                mapLongPressTarget = null
                routeToolActions.savePoiAt(target)
            },
            onCreateRouteAtMapLongPress = { target ->
                mapLongPressTarget = null
                routeToolActions.createRouteToCoordinate(target)
            },
            onDismissMapLongPressActions = { mapLongPressTarget = null },
            showCreatedPoiRenameDialog = showCreatedPoiRenameDialog,
            createdPoiPendingRename = createdPoiPendingRename,
            createdPoiRenameInProgress = createdPoiRenameInProgress,
            createdPoiRenameError = createdPoiRenameError,
            onDismissCreatedPoiRename = {
                if (!createdPoiRenameInProgress) {
                    createdPoiPendingRename?.let { createdPoi ->
                        pendingPoiFocusTarget =
                            PoiNavigateTarget(
                                lat = createdPoi.lat,
                                lon = createdPoi.lon,
                                label = createdPoi.name,
                                type = PoiType.CUSTOM,
                                details = createdPoi.details,
                            )
                    }
                    showCreatedPoiRenameDialog = false
                    createdPoiPendingRename = null
                    createdPoiRenameError = null
                    poiCreationSelectionActive = false
                }
            },
            onConfirmCreatedPoiRename = { newName ->
                val target = createdPoiPendingRename ?: return@NavigateScreenDialogsHost
                if (createdPoiRenameInProgress) return@NavigateScreenDialogsHost
                createdPoiRenameInProgress = true
                createdPoiRenameError = null
                scope.launch {
                    runCatching {
                        poiViewModel.renameMyCreationPoi(target.id, newName)
                    }.onSuccess {
                        pendingPoiFocusTarget =
                            PoiNavigateTarget(
                                lat = target.lat,
                                lon = target.lon,
                                label = newName.trim().ifBlank { target.name },
                                type = PoiType.CUSTOM,
                                details = target.details,
                            )
                        createdPoiRenameInProgress = false
                        showCreatedPoiRenameDialog = false
                        createdPoiPendingRename = null
                        createdPoiRenameError = null
                        poiCreationSelectionActive = false
                    }.onFailure { error ->
                        createdPoiRenameInProgress = false
                        createdPoiRenameError = error.localizedMessage?.takeIf { it.isNotBlank() }
                            ?: resources.getString(R.string.navigate_failed_to_rename_the_poi)
                    }
                }
            },
            createdPoiCreateInProgress = createdPoiCreateInProgress,
            showRouteToolsPanel = showRouteToolsPanel,
            activeGpxDetailsCount = activeGpxDetails.size,
            coordinateSeed = mapView.model.mapViewPosition.center,
            poiSearchState = offlinePoiSearchUiState,
            routeToolOptions = routeToolOptions,
            routeToolPreflightMessage = routeToolPreflightMessage,
            onRouteToolOptionsChange = {
                routeToolPreflightMessage = null
                routeToolOptions = it.withVisibleLoopDefaults()
            },
            poiViewModel = poiViewModel,
            routeToolActions = routeToolActions,
            completedRouteToolDraft = completedRouteToolDraft,
            reshapePreviewInspectMode = reshapePreviewInspectMode,
            routeToolExecutionInProgress = routeToolExecutionInProgress,
            routeToolExecutionMessage = routeToolExecutionMessage,
            routeToolExecutionStatus = routeToolExecutionStatus,
            routeToolLoopRetryOptions = routeToolLoopRetryOptions,
            onDismissDraftSummary = {
                if (!routeToolExecutionInProgress) {
                    completedRouteToolDraft = null
                    routeToolExecutionMessage = null
                    routeToolLoopRetryOptions = emptyList()
                    routeToolPreview = null
                }
            },
            onSetRouteToolOptions = { routeToolOptions = it },
            onClearRouteToolExecutionMessage = { routeToolExecutionMessage = null },
            onClearRouteToolLoopRetryOptions = { routeToolLoopRetryOptions = emptyList() },
            routeToolResult = routeToolResult,
            routeToolRenameInProgress = routeToolRenameInProgress,
            routeToolRenameError = routeToolRenameError,
            isMetric = isMetric,
            recordingGpsEnabled = recordingScreenOnGpsEnabled,
            gpxViewModel = gpxViewModel,
            onSetRouteToolResult = { routeToolResult = it },
            onSetRouteToolRenameInProgress = { routeToolRenameInProgress = it },
            onSetRouteToolRenameError = { routeToolRenameError = it },
            onRouteToolGuidanceStarted = {
                navigateViewModel.onRecenterRequested()
                locationViewModel.requestImmediateLocation(source = "ui_route_tool_guidance_start")
                DebugTelemetry.log(
                    "NavigationTelemetry",
                    "event=recenter reason=route_tool_guidance_start",
                )
            },
            onDismissRouteToolsPanel = {
                showRouteToolsPanel = false
                routeToolPreflightMessage = null
                poiViewModel.clearOfflinePoiSearch()
            },
            onOpenGpxToolsSettings = {
                showRouteToolsPanel = false
                routeToolPreflightMessage = null
                poiViewModel.clearOfflinePoiSearch()
                onOpenGpxToolsSettings()
            },
        )

        val routeProgressRingSegments =
            remember(
                turnByTurnGuidanceSession?.trackId,
                turnByTurnGuidanceSession?.reversed,
                turnByTurnElevationProgressRingEnabled,
            ) {
                if (turnByTurnElevationProgressRingEnabled) {
                    turnByTurnGuidanceSession?.let(::buildRouteProgressRingSegments).orEmpty()
                } else {
                    emptyList()
                }
            }

        NavigateContent(
            hostedTerrainRuntime = terrainRuntime,
            mapFocusState = mapFocusState,
            mapFocusVisibleControls = mapFocusVisibleControls,
            onEnterMapFocus = { enterMapFocus() },
            onAutoEnterMapFocus = { enterMapFocus("auto") },
            mapFocusAutoEnabled = settingsViewModel.mapFocusAutoEnabled.collectAsState().value,
            mapFocusAutoDelaySeconds = settingsViewModel.mapFocusAutoDelaySeconds.collectAsState().value,
            mapFocusAutoAllowed =
                isScreenResumed &&
                    screenState.isInteractive &&
                    !showCalibrationDialog &&
                    !showKeepAppOpenInfoDialog &&
                    !showNotificationPermissionDialog &&
                    !shortcutTrayExpanded &&
                    !showRouteToolsPanel &&
                    routeToolSession == null &&
                    completedRouteToolDraft == null &&
                    !routeToolExecutionInProgress &&
                    routeToolResult == null &&
                    mapLongPressTarget == null &&
                    !poiCreationSelectionActive &&
                    !selectingGpxPointB &&
                    !showPoiCreationChoiceDialog &&
                    !showPoiCoordinateEntryDialog &&
                    !showCreatedPoiRenameDialog &&
                    !createdPoiCreateInProgress,
            onExitMapFocus = ::exitMapFocus,
            hasLocationPermission = locationPermissionState.hasLocationPermission || offlineMode,
            suppressPermissionPrompt = firstRunSetupActive || !isNavigateDestination,
            focusRequester = focusRequester,
            mapHolder = mapHolder,
            terrain3dEnabled = terrain3dEnabled,
            terrainMapPath = selectedMapPath,
            terrainInteractive = isScreenResumed && screenState.isInteractive,
            onMapViewReadyForRendering = { mapViewModel.onMapViewReadyForRendering() },
            onNavigateTimeSuppressedChange = onNavigateTimeSuppressedChange,
            showNavigateTime = showNavigateTime,
            navigateTimeFormat = navigateTimeFormat,
            mapAppearanceApplyInProgress = mapAppearanceApplyInProgress,
            hasActiveMap = !selectedMapPath.isNullOrBlank(),
            startupLocationWaitMessage = startupCentering.locationWaitMessage,
            slopeOverlayToggleEnabled = slopeOverlayToggleEnabled,
            slopeOverlayEnabled = slopeOverlayState.enabled,
            slopeOverlayProcessing = slopeOverlayState.processing,
            slopeOverlayProgressPercent = slopeOverlayState.progressPercent,
            zoomMin = zoomMin,
            zoomMax = zoomMax,
            zoomMinScaleMeters = zoomMinScaleMeters,
            zoomMaxScaleMeters = zoomMaxScaleMeters,
            crownZoomEnabled = crownZoomEnabled,
            mapPinchZoomEnabled = mapPinchZoomEnabled,
            crownZoomInverted = crownZoomInverted,
            mapZoomButtonsMode = mapZoomButtonsMode,
            northIndicatorMode = northIndicatorMode,
            currentZoomLevel = currentZoomLevel,
            onZoomLevelChange = { oldZoom, newZoom, inputSource ->
                navigateViewModel.onZoomChanged(newZoom)
                mapViewModel.recordCompletedZoomChange(
                    oldZoom = oldZoom,
                    newZoom = newZoom,
                    inputSource = inputSource,
                )
            },
            onMapPanCompleted = { mapViewModel.recordCompletedPan() },
            onViewportChanged = { center, zoomLevel ->
                mapZoomState.updateReference(center, mapView.width)
                if (offlineMode) {
                    mapViewModel.saveOfflineViewport(
                        selectedMapPath = selectedMapPath,
                        activeGpxDetails = activeGpxDetails,
                        center = center,
                        zoomLevel = zoomLevel,
                    )
                }
            },
            isMetric = isMetric,
            screenState = screenState,
            navMode = effectiveNavMode,
            locationMarker = locationMarker,
            lastKnownLocation = recenterTarget,
            onToggleOrientation = {
                if (!offlineMode) {
                    navigateViewModel.onToggleOrientation()
                }
            },
            onUserPanStarted = { navigateViewModel.onUserPanStarted() },
            onAutoRecenterTouchChanged = { pressed ->
                autoRecenterTouchDown = pressed
                autoRecenterInteraction++
            },
            onRecenter = { navigateViewModel.onRecenterRequested() },
            onRecenterRequested = {
                if (!offlineMode) {
                    locationViewModel.requestImmediateLocation(source = "ui_recenter_from_panning")
                }
            },
            autoRecenterEnabled = autoRecenterEnabled,
            autoRecenterDelay = autoRecenterDelay,
            onToggleAutoRecenter = { settingsViewModel.setAutoRecenterEnabled(!autoRecenterEnabled) },
            triggerHaptic = screenActions.triggerHaptic,
            onMenuClick = {
                val nowElapsedMs = SystemClock.elapsedRealtime()
                if (nowElapsedMs < menuClickGuardUntilElapsedMs) {
                    DebugTelemetry.log(
                        "NavigationTelemetry",
                        "event=menu_click_ignored route=navigate_screen reason=recent_wake " +
                            "ageMs=${nowElapsedMs - menuClickWakeElapsedMs} " +
                            "remainingMs=${menuClickGuardUntilElapsedMs - nowElapsedMs}",
                    )
                } else {
                    onMenuClick()
                }
            },
            onPermissionLaunch = { locationPermissionState.launchPermissions() },
            onPermissionLater = { settingsViewModel.setOfflineMode(true) },
            mapRotationDeg = renderedMapRotationDeg,
            navigationMarkerAnchorMode = effectiveNavigationMarkerAnchorMode,
            compassHeadingDeg = renderedCompassHeadingDeg,
            liveElevationEnabled = liveElevationEnabled,
            liveDistanceEnabled = liveDistanceEnabled && !offlineMode,
            keepAppOpen = keepAppOpen,
            onKeepAppOpenToggle = screenActions.toggleKeepAppOpen,
            backButtonExitsNavigation = backButtonExitsNavigation,
            traceRecordingViewModel = traceRecordingViewModel,
            traceRecordingState = traceRecordingState,
            recordingStatusMessage = recordingStatusMessage,
            recordingDashboardMetricSlots = recordingDashboardMetricSlots,
            turnByTurnDashboardMetricSlots = turnByTurnDashboardMetricSlots,
            userWeightKg = userWeightKg,
            backpackWeightKg = backpackWeightKg,
            bikeWeightKg = bikeWeightKg,
            recordingDashboardExpandRequestToken = recordingDashboardExpandRequestToken,
            recordingActionPromptRequestToken = recordingActionPromptRequestToken,
            onRecordingTimeTap = onRecordingTimeTap,
            onRecordingTimeLongPress = onRecordingTimeLongPress,
            onStartRecording = {
                shortcutTrayExpanded = false
                startRecordingWithActivityPermission()
            },
            onPauseRecording = traceRecordingViewModel::pauseRecording,
            onResumeRecording = traceRecordingViewModel::resumeRecording,
            onFinishRecording = traceRecordingViewModel::finishAndSaveRecording,
            onDiscardRecording = traceRecordingViewModel::discardRecording,
            onRecordingMetricSelected = settingsViewModel::setRecordingDashboardMetricSlot,
            onTurnByTurnMetricSelected = settingsViewModel::setTurnByTurnDashboardMetricSlot,
            shortcutTrayExpanded = shortcutTrayExpanded,
            onShortcutTrayToggle = screenActions.toggleShortcutTray,
            onShortcutTrayDismiss = { shortcutTrayExpanded = false },
            onOpenGpxTools = routeToolActions.openRouteToolsPanel,
            onStartPoiCreation = {
                shortcutTrayExpanded = false
                showPoiCreationChoiceDialog = true
            },
            gpsIndicatorState = effectiveGpsIndicatorState,
            gpsEnvironmentWarning = gpsEnvironmentWarning,
            watchGpsDegradedWarning = watchGpsDegradedWarning,
            isOfflineMode = offlineMode,
            isGpxInspectionEnabled = isGpxInspectionEnabled,
            poiMapLongPressActionsEnabled = poiMapLongPressActionsEnabled,
            selectingGpxPointB = selectingGpxPointB,
            onCancelSelectingGpxPointB = { gpxViewModel.cancelSelectingB() },
            turnByTurnGuidanceState = guidanceRuntime.state,
            turnByTurnGuidancePaused = turnByTurnGuidancePaused,
            turnByTurnVoiceGuidanceEnabled = turnByTurnVoiceGuidanceEnabled,
            turnByTurnCompactPopupEnabled =
                turnByTurnCompactPopupEnabled && !showRouteToolsPanel,
            turnByTurnMapProgressEnabled = turnByTurnMapProgressEnabled,
            turnByTurnElevationProgressRingEnabled = turnByTurnElevationProgressRingEnabled,
            routeProgressRingSegments = routeProgressRingSegments,
            onTurnByTurnVoiceGuidanceChange = settingsViewModel::setTurnByTurnVoiceGuidanceEnabled,
            guideBackToRouteActive = guidanceRuntime.guideBackToRouteActive,
            showGuideBackPrompt = guidanceRuntime.showGuideBackPrompt,
            startDecisionPrompt = guidanceRuntime.startDecisionPrompt,
            onPauseTurnByTurnGuidance = { gpxViewModel.pauseTurnByTurnGuidance() },
            onResumeTurnByTurnGuidance = { gpxViewModel.resumeTurnByTurnGuidance() },
            onStopTurnByTurnGuidance = { gpxViewModel.stopTurnByTurnGuidance() },
            onGuideBackToRoute = guidanceRuntime.onGuideBackToRoute,
            onDismissGuideBackPrompt = guidanceRuntime.onDismissGuideBackPrompt,
            onAcceptStartDecisionPrompt = guidanceRuntime.onAcceptStartDecisionPrompt,
            onDismissStartDecisionPrompt = guidanceRuntime.onDismissStartDecisionPrompt,
            activeGpxDetails = activeGpxDetails,
            gpxTrackColor = gpxTrackColor,
            gpxTrackColorMode = gpxTrackColorMode,
            gpxTrackWidth = gpxTrackWidth,
            gpxTrackOpacityPercent = gpxTrackOpacityPercent,
            routeToolSession = routeToolSession,
            crosshairSelectionActive = poiCreationSelectionActive,
            crosshairSelectionTitle = stringResource(R.string.navigate_poi),
            crosshairSelectionInstruction = stringResource(R.string.navigate_move_map_then_check),
            crosshairSelectionBusy = createdPoiCreateInProgress,
            crosshairSelectionBusyMessage = stringResource(R.string.navigate_saving_poi),
            routeToolCreatePreview = displayedRouteToolCreatePreview,
            routeToolDraftConnectorPoints = routeToolDraftConnectorPoints,
            routeToolCreatePreviewInProgress = routeToolCreatePreviewInProgress,
            routeToolCreatePreviewMessage = routeToolCreatePreviewMessage,
            reshapePreviewInspectMode = reshapePreviewInspectMode,
            reshapePreviewPoints = routeToolPreview?.previewPoints ?: emptyList(),
            reshapePreviewTitle = routeModifyPreviewTitle,
            reshapePreviewInstruction = routeModifyPreviewInstruction,
            reshapePreviewBusy = routeToolExecutionInProgress,
            reshapePreviewBusyMessage = routeToolExecutionStatus,
            reshapePreviewMessage = routeToolExecutionMessage,
            onRouteToolPickHere = routeToolActions.captureRouteToolPoint,
            onRouteToolUndoLastPoint = routeToolActions.undoRouteToolPoint,
            onRouteToolSaveCreatePreview = routeToolActions.saveCreatePreview,
            onRouteToolRefreshCreatePreview = routeToolActions.refreshLoopPreview,
            onCancelRouteToolMode = {
                routeToolSession = null
                routeToolCreatePreview = null
                routeToolCreatePreviewMessage = null
                routeToolCreatePreviewInProgress = false
            },
            onDismissReshapePreview = {
                if (!routeToolExecutionInProgress) {
                    completedRouteToolDraft = null
                    routeToolExecutionMessage = null
                    routeToolLoopRetryOptions = emptyList()
                    routeToolPreview = null
                }
            },
            onSaveReshapePreview = {
                reshapePreviewInspectDraft?.let { draft ->
                    routeToolActions.executeModifyDraft(draft, false)
                }
            },
            onCrosshairSelectionPickHere = routeToolActions.savePoiAt,
            onCancelCrosshairSelection = { poiCreationSelectionActive = false },
            onMapLongPress = { latLong ->
                val requestId = ++mapLongPressRequestId
                val selectingPointBAtPress = selectingGpxPointB
                scope.launch {
                    val gpxInspectionHandled =
                        isGpxInspectionEnabled && gpxViewModel.inspectMapLongPress(latLong)
                    if (
                        requestId == mapLongPressRequestId &&
                        shouldOpenMapLongPressActions(
                            actionsEnabled = poiMapLongPressActionsEnabled,
                            gpxInspectionHandled = gpxInspectionHandled,
                            selectingGpxPointB = selectingPointBAtPress,
                        )
                    ) {
                        mapLongPressTarget = latLong
                    }
                }
            },
            visiblePoiMarkers = visiblePoiMarkers,
            poiFocusTarget = pendingPoiFocusTarget,
            onPoiFocusTargetConsumed = { pendingPoiFocusTarget = null },
            onPoiTapCreateGpx = routeToolActions.createRouteToPoi,
            poiPopupTimeoutSeconds = poiPopupTimeoutSeconds,
            poiPopupManualCloseOnly = poiPopupManualCloseOnly,
            markerMotionDebugOverlayLabel = markerMotionDebugOverlayLabel,
            onCompassIssueNow =
                if (gpsDebugTelemetry && gpsDebugTelemetryPopupEnabled && !offlineMode) {
                    {
                        reportCompassIssueNow(
                            renderState = compassRenderState,
                            renderedHeadingDeg = renderedCompassHeadingDeg,
                            renderedMapRotationDeg = renderedMapRotationDeg,
                            screenState = screenState,
                        )
                    }
                } else {
                    null
                },
        )

        val missingMapPromptLocation =
            uiState.lastKnownLocation.takeIf { gpsSignalSnapshot.lastFixFresh && gpsFixFreshForAccuracyCircle }
        val canShowMissingMapPrompt =
            !firstRunSetupActive &&
                isScreenResumed &&
                screenState.isInteractive &&
                !offlineMode &&
                !traceRecordingState.active &&
                !traceRecordingState.saving &&
                turnByTurnGuidanceSession == null &&
                !showCalibrationDialog &&
                hillshadeTerrainUnavailableEvent == null &&
                !showKeepAppOpenInfoDialog &&
                !showNotificationPermissionDialog &&
                !shortcutTrayExpanded &&
                !showRouteToolsPanel &&
                routeToolSession == null &&
                completedRouteToolDraft == null &&
                !routeToolExecutionInProgress &&
                routeToolResult == null &&
                mapLongPressTarget == null &&
                !poiCreationSelectionActive &&
                !selectingGpxPointB &&
                !showPoiCreationChoiceDialog &&
                !showPoiCoordinateEntryDialog &&
                !showCreatedPoiRenameDialog &&
                !createdPoiCreateInProgress
        MissingMapPrompt(
            visible =
                shouldShowMissingMapPrompt(
                    location = missingMapPromptLocation,
                    installedBounds = installedMapBounds,
                    disabled = missingMapPromptDisabled,
                    dismissed = missingMapPromptDismissed,
                    canShow = canShowMissingMapPrompt,
                ),
            onDownload = {
                missingMapPromptLocation?.let { location ->
                    mapViewModel.dismissMissingMapPrompt()
                    onOpenMapBundles(location)
                }
            },
            onDismiss = { mapViewModel.dismissMissingMapPrompt() },
            onNeverShowAgain = { mapViewModel.dismissMissingMapPrompt(neverShowAgain = true) },
        )

        LaunchedEffect(isScreenResumed) {
            if (isScreenResumed) {
                focusRequester.requestFocus()
            }
        }

        DisposableEffect(mapView, offlineMode, selectedMapPath, activeGpxDetails) {
            onDispose {
                if (offlineMode) {
                    mapViewModel.saveOfflineViewport(
                        selectedMapPath = selectedMapPath,
                        activeGpxDetails = activeGpxDetails,
                        center = mapView.model.mapViewPosition.center,
                        zoomLevel =
                            mapView.model.mapViewPosition.zoomLevel
                                .toInt(),
                    )
                }
            }
        }
    }
}

private fun expectedMarkerGpsIntervalMs(
    runtimeReason: String,
    screenState: LocationScreenState,
    recordingSampleIntervalSeconds: Int,
    recordingScreenOffSampleIntervalSeconds: Int,
    turnByTurnGpsIntervalSeconds: Int,
    turnByTurnScreenOffGpsIntervalSeconds: Int,
): Long {
    val recordingScreenOnMs = gpsIntervalMsOrDefault(recordingSampleIntervalSeconds)
    val recordingScreenOffMs =
        screenOffGpsIntervalMs(
            screenOnIntervalMs = recordingScreenOnMs,
            screenOffSeconds = recordingScreenOffSampleIntervalSeconds,
        )
    val turnByTurnScreenOnMs = gpsIntervalMsOrDefault(turnByTurnGpsIntervalSeconds)
    val turnByTurnScreenOffMs =
        screenOffGpsIntervalMs(
            screenOnIntervalMs = turnByTurnScreenOnMs,
            screenOffSeconds = turnByTurnScreenOffGpsIntervalSeconds,
        )
    return when (runtimeReason) {
        NavigationRuntimeDemandReason.RECORDING ->
            if (screenState.isNonInteractive) recordingScreenOffMs else recordingScreenOnMs
        NavigationRuntimeDemandReason.RECORDING_AUTO_PAUSED ->
            maxOf(
                if (screenState.isNonInteractive) recordingScreenOffMs else recordingScreenOnMs,
                AUTO_PAUSE_GPS_INTERVAL_MS,
            )
        NavigationRuntimeDemandReason.RECORDING_GUIDANCE ->
            minOf(
                if (screenState.isNonInteractive) recordingScreenOffMs else recordingScreenOnMs,
                if (screenState.isNonInteractive) turnByTurnScreenOffMs else turnByTurnScreenOnMs,
            )
        NavigationRuntimeDemandReason.GUIDANCE_VISIBLE,
        NavigationRuntimeDemandReason.GUIDANCE_AMBIENT,
        NavigationRuntimeDemandReason.GUIDANCE_BACKGROUND,
        -> if (screenState.isNonInteractive) turnByTurnScreenOffMs else turnByTurnScreenOnMs
        else -> SettingsRepository.DEFAULT_GPS_INTERVAL_MS
    }
}

internal fun resolveMarkerGpsIntervalMs(
    serviceEffectiveIntervalMs: Long,
    configuredIntervalMs: Long,
): Long = serviceEffectiveIntervalMs.takeIf { it > 0L } ?: configuredIntervalMs

private fun screenOffGpsIntervalMs(
    screenOnIntervalMs: Long,
    screenOffSeconds: Int,
): Long =
    when (screenOffSeconds) {
        SettingsRepository.GPS_INTERVAL_ADAPTIVE_SCREEN_OFF_SECONDS ->
            SettingsRepository.DEFAULT_TURN_BY_TURN_GPS_INTERVAL_SECONDS * 1_000L
        SettingsRepository.GPS_INTERVAL_SAME_AS_SCREEN_ON_SECONDS -> screenOnIntervalMs
        SettingsRepository.RECORDING_SAMPLE_INTERVAL_DISABLED_SECONDS -> SettingsRepository.DEFAULT_GPS_INTERVAL_MS
        else -> gpsIntervalMsOrDefault(screenOffSeconds)
    }

private fun gpsIntervalMsOrDefault(seconds: Int): Long =
    when (seconds) {
        SettingsRepository.RECORDING_SAMPLE_INTERVAL_DISABLED_SECONDS -> SettingsRepository.DEFAULT_GPS_INTERVAL_MS
        else -> seconds.coerceAtLeast(1) * 1_000L
    }
