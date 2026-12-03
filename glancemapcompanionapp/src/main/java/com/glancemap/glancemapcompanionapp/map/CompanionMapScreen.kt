@file:Suppress("TooManyFunctions")

package com.glancemap.glancemapcompanionapp.map

import android.os.SystemClock
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.currentStateAsState
import androidx.lifecycle.viewmodel.compose.viewModel
import com.glancemap.glancemapcompanionapp.FileTransferViewModel
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.diagnostics.PhoneDebugCapture
import com.glancemap.glancemapcompanionapp.discovery.TrailDiscoveryQuery
import com.glancemap.glancemapcompanionapp.discovery.TrailDiscoveryViewModel
import com.glancemap.glancemapcompanionapp.discovery.discoveryCurrentLocationQuery
import com.glancemap.glancemapcompanionapp.gpxopen.PhoneGpxOpenFile
import com.glancemap.glancemapcompanionapp.gpxopen.PhoneGpxOpenFocusEffect
import com.glancemap.glancemapcompanionapp.hike.PhoneHikeMapEffects
import com.glancemap.glancemapcompanionapp.hike.PhoneHikeUiState
import com.glancemap.glancemapcompanionapp.hike.PhoneHikeViewModel
import com.glancemap.glancemapcompanionapp.hike.phoneHikeInspectionEndsOnPanelChange
import com.glancemap.glancemapcompanionapp.hike.phoneHikeMapMarkers
import com.glancemap.glancemapcompanionapp.library.PhoneLibraryOrganization
import com.glancemap.glancemapcompanionapp.library.PhoneLibraryOrganizationStore
import com.glancemap.glancemapcompanionapp.routes.MissionTripMapLayer
import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.guidance.TrailGuidanceMode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

internal val defaultPhoneMapCamera =
    PhoneMapCameraSnapshot(latitude = 20.0, longitude = 0.0, zoom = PHONE_MAP_DEFAULT_ZOOM)

private const val PHONE_STORAGE_OPERATION_STOP_TIMEOUT_MS = 5_000L
private const val PHONE_STORAGE_OPERATION_POLL_DELAY_MS = 50L
private const val PHONE_STORAGE_RENDER_STOP_DELAY_MS = 100L

private fun PhoneOfflineStorageMigrationPhase.isPhoneStorageMigrationActive(): Boolean =
    this in
        setOf(
            PhoneOfflineStorageMigrationPhase.COPYING,
            PhoneOfflineStorageMigrationPhase.VERIFYING,
            PhoneOfflineStorageMigrationPhase.SWITCHING,
            PhoneOfflineStorageMigrationPhase.CLEANUP,
        )

private fun storageChangeIsNoOp(
    target: PhoneOfflineStorageLocation,
    current: PhoneOfflineStorageLocation,
    storage: PhoneOfflineStorage,
    pending: PhoneOfflineStorageMigrationJournal?,
): Boolean = target == current && !storage.needsCanonicalMigration() && (pending == null || pending.target != target)

private fun phoneStorageOperationsActive(
    bundleViewModel: PhoneOfflineBundleViewModel,
    fileTransferViewModel: FileTransferViewModel,
): Boolean =
    listOf(
        bundleViewModel.uiState.value.download is PhoneOfflineBundleDownloadState.Downloading,
        fileTransferViewModel.uiState.value.isTransferring,
        fileTransferViewModel.isImportingRefuges.value,
        fileTransferViewModel.isDownloadingRouting.value,
    ).any { it }

/** Keeps Compose-owned MapLibre, permission, and GPX overlay sequencing in one visible flow. */
@Suppress("CyclomaticComplexMethod", "FunctionNaming", "LongMethod", "LongParameterList")
@Composable
internal fun CompanionMapScreen(
    gpxSources: List<PhoneMapGpxSource>,
    gpxSourcesLoading: Boolean,
    initiallyEnabledGpxId: String?,
    pois: List<PhoneMapPoi>,
    poiSources: List<PhoneMapPoiSource>,
    onPoiViewportChanged: (PhoneMapViewport) -> Unit,
    onPoiVisibilityChanged: (Boolean) -> Unit,
    onPoiSourceVisibilityChanged: (String, Boolean) -> Unit,
    onRenamePoiSource: suspend (String, String) -> String,
    onDeletePoiSource: suspend (String) -> Unit,
    onPoiDataChanged: () -> Unit,
    onRenameRoute: suspend (String, String) -> Unit,
    onDeleteRoute: suspend (String) -> Unit,
    onRouteSaved: () -> Unit,
    onPlannedRouteFinished: ((String?) -> Unit)? = null,
    onPlanAcrossDays: ((String?) -> Unit)? = null,
    openedGpxFiles: List<PhoneGpxOpenFile> = emptyList(),
    onOpenMenu: () -> Unit,
    mapGpsOff: Boolean = false,
    isVisible: Boolean = true,
    initialTool: MapTool? = null,
    initialToolSettings: Boolean = false,
    initialDiscoveryRequest: Long? = null,
    weatherPointSelection: Boolean = false,
    onWeatherPointSelected: (PhoneMapCoordinate, String?) -> Unit = { _, _ -> },
    onCancelWeatherPoint: () -> Unit = {},
    navigation: MapNavigationActions = MapNavigationActions(),
    hikeController: PhoneHikeViewModel? = null,
    hikeContent: @Composable () -> Unit = {},
    hikeHeaderAction: @Composable () -> Unit = {},
    libraryContent: @Composable (MapToolsPanelState, MapToolsPanelActions) -> Unit = { _, _ -> },
    libraryHeaderContent: @Composable () -> Unit = {},
    missionLayer: MissionTripMapLayer? = null,
    /** A long-press that may land on a mission night's moon; true when the Mission tab took it. */
    onMissionLongPress: (point: PhoneMapCoordinate, reachMeters: Double) -> Boolean = { _, _ -> false },
) {
    val context = LocalContext.current
    val migrationTextResources = LocalResources.current
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val mapActive = isVisible && lifecycleState.isAtLeast(Lifecycle.State.RESUMED)
    val coroutineScope = rememberCoroutineScope()
    val hikeUi = hikeController?.state?.collectAsStateWithLifecycle()?.value ?: remember { PhoneHikeUiState() }
    var hikeMapViewport by remember { mutableStateOf(IntSize.Zero) }
    // The map size and tool panel layout the camera was last kept for.
    var keptMapViewport by remember { mutableStateOf<Pair<IntSize, PhoneMapPanelLayoutKey?>>(IntSize.Zero to null) }
    val fileServices = rememberPhoneMapFileServices(context)
    val offlineMapStore = fileServices.offlineMaps
    val elevationStore = fileServices.elevation
    val elevationFolderSource = fileServices.elevationFolder
    val routingFolderSource = fileServices.routingFolder
    val elevationRepository = fileServices.data.elevationRepository
    val onlineElevationRepository = fileServices.data.onlineElevationRepository
    val offlineStorage = fileServices.data.offlineStorage
    val userPoiStore = fileServices.data.userPois
    val mapFolderSource = fileServices.mapFolder
    val gpxFolderSource = fileServices.gpxFolder
    val gpxSettingsPreferences = fileServices.data.gpxSettings
    val gpxCustomizationPreferences = fileServices.data.gpxCustomization
    val initialGpxCustomization = remember(gpxCustomizationPreferences) { gpxCustomizationPreferences.load() }
    val gpxCustomizationSlot = gpxCustomizationPreferences.changes.collectAsStateWithLifecycle(initialGpxCustomization)
    val gpxCustomization by gpxCustomizationSlot
    val libraryOrganizationStore = remember(context) { PhoneLibraryOrganizationStore(context.applicationContext) }
    val libraryOrganization by libraryOrganizationStore.changes.collectAsStateWithLifecycle(PhoneLibraryOrganization())
    val compassSensorSource = remember(context) { PhoneCompassSensorSource(context.applicationContext) }
    val sensorCapabilities = remember(context) { resolvePhoneSensorCapabilities(context.applicationContext) }
    val preferences = rememberPhoneMapPreferences(context)
    val compassSettingsPreferences = preferences.compass
    val mapLocationSource = remember(context) { PhoneMapLocationSource(context.applicationContext) }
    val generalSettingsPreferences = preferences.general
    val recordingSettingsPreferences = preferences.recording
    val offlineThemePreferences = preferences.offlineTheme
    val mapSettingsPreferences = preferences.map
    val mapSourcePreferences = preferences.source
    val poiSettingsPreferences = preferences.poi
    val bundleViewModel: PhoneOfflineBundleViewModel = viewModel()
    val bundleUiState by bundleViewModel.uiState.collectAsStateWithLifecycle()
    val fileTransferViewModel: FileTransferViewModel = viewModel()
    val gpxViewModel: PhoneMapGpxViewModel = viewModel()
    val routeToolsViewModel: PhoneRouteToolsViewModel = viewModel()
    val recordingState by PhoneRecordingSessionStore.state.collectAsStateWithLifecycle()
    val guidanceState by PhoneGuidanceSessionStore.state.collectAsStateWithLifecycle()
    val recordingSettings by PhoneRecordingSettingsState.state.collectAsStateWithLifecycle()
    val discoveryViewModel: TrailDiscoveryViewModel = viewModel()
    val discoverySaveState by discoveryViewModel.saveState.collectAsStateWithLifecycle()
    val discoveryMapSelection by discoveryViewModel.mapSelection.state.collectAsStateWithLifecycle()
    val discoveryOpenSlot = rememberSaveable { mutableStateOf(initialDiscoveryRequest != null) }
    val discoveryPickingPointSlot = rememberSaveable { mutableStateOf(false) }
    val discoveryNearMePendingSlot = rememberSaveable { mutableStateOf(false) }
    val discoveryState =
        rememberPhoneMapDiscoveryState(discoveryOpenSlot, discoveryPickingPointSlot, discoveryNearMePendingSlot)
    var discoveryOpen by discoveryOpenSlot
    var discoveryPickingPoint by discoveryPickingPointSlot
    var discoveryNearMePending by discoveryNearMePendingSlot
    val discoverySearchPointSlot = discoveryState.searchPoint
    var discoverySearchPoint by discoverySearchPointSlot
    val discoveredPreviewSlot = discoveryState.preview
    var discoveredPreview by discoveredPreviewSlot
    LaunchedEffect(discoverySaveState.revision) {
        if (discoverySaveState.revision > 0) onRouteSaved()
    }
    val searchViewModel: PhoneMapSearchViewModel = viewModel()
    val searchState by searchViewModel.controller.state.collectAsStateWithLifecycle()
    var onlinePlaceSearchEnabled by remember(generalSettingsPreferences) {
        mutableStateOf(generalSettingsPreferences.isOnlineSearchEnabled())
    }
    val searchOpenSlot = rememberSaveable { mutableStateOf(false) }
    var searchOpen by searchOpenSlot
    val searchSelectionSlot =
        rememberSaveable(stateSaver = phoneMapSearchResultSaver) {
            mutableStateOf<PhoneMapSearchResult?>(null)
        }
    var searchSelection by searchSelectionSlot
    DisposableEffect(searchViewModel) {
        onDispose { searchViewModel.controller.cancel() }
    }
    val gpxUiStateSlot = gpxViewModel.uiState.collectAsStateWithLifecycle()
    val gpxUiState by gpxUiStateSlot
    val hikeTrackId =
        hikeUi.model
            ?.route
            ?.trackId
            ?.removePrefix("gpx/")
    val hikeTrackEnabled = gpxUiState.isTrackEnabled(hikeTrackId)
    val routeToolsStateSlot = routeToolsViewModel.uiState.collectAsStateWithLifecycle()
    val routeToolsState by routeToolsStateSlot
    val compassState by compassSensorSource.state.collectAsStateWithLifecycle()
    val mapSourceLocation by mapLocationSource.location.collectAsStateWithLifecycle()
    val mapRuntimeSlot = remember { mutableStateOf(MapRuntime()) }
    var mapRuntime by mapRuntimeSlot
    val comparisonMapRuntimeSlot = remember { mutableStateOf(MapRuntime()) }
    val comparisonMapRuntime by comparisonMapRuntimeSlot
    val activeMapRuntime = if (mapActive) mapRuntime else MapRuntime()
    val activeComparisonMapRuntime = if (mapActive) comparisonMapRuntime else MapRuntime()
    val offlineRendererRefs by PhoneOfflineMapRendererDiagnostics.rendererRefs.collectAsStateWithLifecycle()
    val phoneDebugCaptureState = PhoneDebugCapture.state.collectAsState()
    // Log counters change per entry; the map only needs capture lifecycle changes.
    val captureSessionId by remember { derivedStateOf { phoneDebugCaptureState.value.sessionId } }
    val captureActive by remember { derivedStateOf { phoneDebugCaptureState.value.active } }
    LaunchedEffect(context) {
        // Restore any service-owned REC or phone-guidance session; this never creates a new session.
        PhoneRecordingService.request(context, PhoneRecordingService.ACTION_RESTORE)
    }
    LaunchedEffect(recordingSettingsPreferences) {
        PhoneRecordingSettingsState.publish(recordingSettingsPreferences.load())
    }
    LaunchedEffect(recordingState.message) {
        if (recordingState.message == PhoneRecordingMessage.SAVED) onRouteSaved()
    }
    val mapUiStateSlot =
        rememberSaveable(stateSaver = phoneMapUiStateSaver) {
            val initialState = PhoneMapUiState(toolPanel = mapSettingsPreferences.loadToolPanelSizing())
            mutableStateOf(initialTool?.let { initialState.openToolPage(it, initialToolSettings) } ?: initialState)
        }
    var mapUiState by mapUiStateSlot
    val mapSettingsSlot =
        remember(mapSettingsPreferences) {
            mutableStateOf(mapSettingsPreferences.load())
        }
    var mapSettings by mapSettingsSlot
    val terrainPreviewSlot = remember { mutableStateOf<PhoneWorldWindPreview?>(null) }
    var terrainPreview by terrainPreviewSlot
    val preferredLocationProfile =
        preferredPhoneMapLocationRequestProfile(
            followMode = mapUiState.mapMode.follow,
            liveRoutingEnabled = mapSettings.liveRoutingEnabled && terrainPreview == null,
        )
    val rawMapLocation =
        (recordingState.latestLocation.takeIf { recordingState.locationUpdatesActive } ?: mapSourceLocation)
            .takeUnless { mapUiState.mapMode.isOffline }
    // Like the watch, a stale fix from before this map session neither places the marker nor moves the camera.
    var hasAcceptedMapLocation by remember { mutableStateOf(false) }
    val mapLocation =
        rawMapLocation.takeIf {
            shouldShowPhoneMapStartupLocation(
                location = it,
                hasAcceptedLocation = hasAcceptedMapLocation,
                nowElapsedRealtimeMillis = SystemClock.elapsedRealtime(),
                expectedIntervalMillis =
                    recordingState.locationIntervalMillis ?: preferredLocationProfile.expectedIntervalMillis,
            )
        }
    LaunchedEffect(mapLocation != null, mapUiState.mapMode.isOffline) {
        // GPS-off stops tracking, so the next session must start from a fresh fix again.
        if (mapUiState.mapMode.isOffline) {
            hasAcceptedMapLocation = false
        } else if (mapLocation != null) {
            hasAcceptedMapLocation = true
        }
    }
    val settingsPage = initialToolSettings || initialTool == MapTool.SETTINGS
    var handledInitialTool by rememberSaveable { mutableStateOf(initialTool) }
    var handledToolSettings by rememberSaveable { mutableStateOf(initialToolSettings) }
    LaunchedEffect(initialTool, initialToolSettings) {
        if (initialTool != handledInitialTool || initialToolSettings != handledToolSettings) {
            handledInitialTool = initialTool
            handledToolSettings = initialToolSettings
            if (initialTool != null) mapUiState = mapUiState.openToolPage(initialTool, initialToolSettings)
        }
    }
    phoneMapDiscoveryEffects(discoveryState, mapUiStateSlot, initialDiscoveryRequest)
    LaunchedEffect(onlinePlaceSearchEnabled, poiSources) {
        searchViewModel.controller.setContext(onlinePlaceSearchEnabled, poiSources.enabledFileNames())
    }
    // Waits for the GPX list, so the reveal can turn the hike track on instead of toggling nothing.
    LaunchedEffect(hikeUi.revealOnMap, gpxUiState.hasLoaded) {
        if (hikeUi.revealOnMap && gpxUiState.hasLoaded) {
            mapUiState = mapUiState.copy(contentVisibility = mapUiState.contentVisibility.copy(gpxTracks = true))
            if (!hikeTrackEnabled) hikeTrackId?.let(gpxViewModel::toggle)
            hikeController?.consumeMapReveal()
        }
    }
    // Leaving the Hike panel ends profile inspection, so its cursor marker leaves the map too.
    val hikePanelOpen =
        mapUiState.toolPanel.activeTool == MapTool.HIKE && mapUiState.toolPanel.mode != MapToolPanelMode.CLOSED
    var wasHikePanelOpen by remember { mutableStateOf(hikePanelOpen) }
    LaunchedEffect(hikePanelOpen) {
        if (phoneHikeInspectionEndsOnPanelChange(wasHikePanelOpen, hikePanelOpen)) hikeController?.stopInspecting()
        wasHikePanelOpen = hikePanelOpen
    }
    LaunchedEffect(hikeUi.pickingCheckpoint, mapUiState.toolPanel) {
        if (hikeUi.pickingCheckpoint) {
            if (mapUiState.toolPanel.activeTool != MapTool.HIKE ||
                mapUiState.toolPanel.mode == MapToolPanelMode.CLOSED
            ) {
                hikeController?.cancelCheckpoint()
            } else if (mapUiState.toolPanel.mode == MapToolPanelMode.EXPANDED) {
                mapUiState = mapUiState.copy(toolPanel = mapUiState.toolPanel.collapse())
            }
        }
    }
    val mapSourcePreferenceSlot =
        remember(mapSourcePreferences) {
            mutableStateOf(mapSourcePreferences.load())
        }
    var mapSourcePreference by mapSourcePreferenceSlot
    val selectedOnlineSource =
        effectiveOnlineMapSource(
            preferred = mapSourcePreference.onlineSource,
            isAvailable = PhoneMapRendererCatalog::isOnlineSourceAvailable,
        )
    val selectedOnlineProvider =
        PhoneMapRendererCatalog.providerForOnlineSource(selectedOnlineSource)
            ?: PhoneMapRendererCatalog.mainOnlineRasterProvider
    val onlineGestureStateSlot = remember { mutableStateOf(PhoneOnlineGestureState()) }
    val generalSettingsSlot =
        remember(generalSettingsPreferences) {
            mutableStateOf(generalSettingsPreferences.load())
        }
    var generalSettings by generalSettingsSlot
    var compassSettings by remember(compassSettingsPreferences) {
        mutableStateOf(compassSettingsPreferences.load())
    }
    val distanceMeasurementSlot =
        rememberSaveable(stateSaver = phoneMapDistanceMeasurementSaver) {
            mutableStateOf<PhoneMapDistanceMeasurement?>(null)
        }
    var distanceMeasurement by distanceMeasurementSlot
    val gpxSettingsSlot = remember(gpxSettingsPreferences) { mutableStateOf(gpxSettingsPreferences.load()) }
    var gpxSettings by gpxSettingsSlot
    val offlineMapsSlot = remember { mutableStateOf(emptyList<PhoneOfflineMap>()) }
    var offlineMaps by offlineMapsSlot
    var offlineMapsLoaded by remember { mutableStateOf(false) }
    var offlineMapDiscoveryFinished by remember { mutableStateOf(false) }
    var offlineMapLoadingCount by remember { mutableIntStateOf(0) }

    suspend fun <T> withOfflineMapLoading(action: suspend () -> T): T {
        offlineMapLoadingCount += 1
        return try {
            action()
        } finally {
            offlineMapLoadingCount -= 1
        }
    }

    val folderState = rememberPhoneMapFolderState(fileServices)
    var hasSelectedMapFolder by folderState.mapSelected
    var hasSelectedGpxFolder by folderState.gpxSelected
    var gpxFolderScan by folderState.gpxScan
    var gpxFolderScanLoaded by folderState.gpxScanLoaded
    var hasSelectedElevationFolder by folderState.elevationSelected
    var elevationFolderSync by folderState.elevationSync
    var hasSelectedRoutingFolder by folderState.routingSelected
    var routingFolderSync by folderState.routingSync
    var routingDataVersion by folderState.routingVersion
    val offlineThemeConfigSlot =
        remember(offlineThemePreferences) {
            mutableStateOf(offlineThemePreferences.load())
        }
    var offlineThemeConfig by offlineThemeConfigSlot
    val mapToolbarHiddenSlot = rememberSaveable(mapSettings.fullscreenEnabled) { mutableStateOf(false) }
    var mapToolbarHidden by mapToolbarHiddenSlot
    val mapToolbarVisible = !mapSettings.fullscreenEnabled || !mapToolbarHidden
    val comparisonThemeConfigSlot =
        remember(offlineThemePreferences) {
            mutableStateOf(offlineThemePreferences.loadComparison())
        }
    var comparisonThemeConfig by comparisonThemeConfigSlot

    fun currentBaseThemeConfig(): PhoneOfflineThemeConfig =
        if (mapSettings.nightModeEnabled) {
            PhoneOfflineThemeCatalog.resolve(
                PhoneOfflineThemeCatalog.MAPSFORGE_THEME_ID,
                PhoneOfflineThemeCatalog.MAPSFORGE_DARK_STYLE_ID,
            )
        } else {
            offlineThemeConfig
        }
    val effectiveBaseThemeConfig = currentBaseThemeConfig()
    val changeBaseTheme: (PhoneOfflineThemeConfig) -> Unit = { config ->
        offlineThemeConfig = offlineThemePreferences.save(config)
        if (mapSettings.nightModeEnabled) {
            mapSettings = mapSettingsPreferences.save(mapSettings.copy(nightModeEnabled = false))
        }
    }
    val poiSettingsSlot =
        remember(poiSettingsPreferences) {
            mutableStateOf(poiSettingsPreferences.load())
        }
    val poiSettings by poiSettingsSlot
    val cameraStateSlot =
        rememberSaveable(stateSaver = phoneMapCameraStateSaver) {
            mutableStateOf(PhoneMapCameraState(defaultPhoneMapCamera))
        }
    var cameraState by cameraStateSlot
    val mapCamera = cameraState.camera
    val terrainPreviewRequestedSlot = rememberSaveable { mutableStateOf(false) }
    var terrainPreviewRequested by terrainPreviewRequestedSlot
    val terrainCenter = remember { arrayOfNulls<GeoPoint>(1) }
    val terrainTilt = rememberSaveable { doubleArrayOf(PHONE_WORLDWIND_DEFAULT_TILT_DEGREES) }
    val terrainSlots =
        PhoneMapTerrainPanelSlots(terrainPreviewSlot, terrainPreviewRequestedSlot, terrainCenter, terrainTilt)
    val terrainTiltControl = remember { PhoneWorldWindTiltControl() }
    val storageMigration = remember(context) { PhoneOfflineStorageMigration(context.applicationContext) }
    var storageMigrationState by remember(storageMigration) {
        mutableStateOf(
            storageMigration.pending()?.let { journal ->
                PhoneOfflineStorageMigrationState(
                    phase =
                        if (journal.phase == PhoneOfflineStorageMigrationPhase.COPYING ||
                            journal.phase == PhoneOfflineStorageMigrationPhase.VERIFYING
                        ) {
                            PhoneOfflineStorageMigrationPhase.CANCELLED
                        } else {
                            journal.phase
                        },
                    source = journal.source,
                    target = journal.target,
                    message =
                        migrationTextResources.getString(
                            R.string.storage_migration_a_previous_data_move_can_be_resumed,
                        ),
                )
            } ?: PhoneOfflineStorageMigrationState(),
        )
    }
    val terrainDataVersionSlot = remember { mutableStateOf(0L) }
    var terrainDataVersion by terrainDataVersionSlot
    var storageMigrationJob by remember(storageMigration) { mutableStateOf<Job?>(null) }
    val hasElevationDataSlot = remember { mutableStateOf(false) }
    var hasElevationData by hasElevationDataSlot
    val liveMapPositionSlot = remember { mutableStateOf<PhoneMapLiveMetricsPosition?>(null) }
    var liveMapPosition by liveMapPositionSlot
    var showOfflineThemeSelector by remember { mutableStateOf(false) }
    var showOfflineBundleDownload by rememberSaveable { mutableStateOf(false) }
    var elevationBundleAreaId by remember { mutableStateOf<String?>(null) }
    val offlineMapErrorSlot = remember { mutableStateOf<PhoneOfflineMapError?>(null) }
    var offlineMapError by offlineMapErrorSlot
    var missingStartupOfflineMap by rememberSaveable { mutableStateOf(false) }
    val mapLibreRenderErrorsSlot = remember { mutableStateOf(PhoneMapLibreRenderErrorState()) }
    var mapLibreRenderErrors by mapLibreRenderErrorsSlot
    val mapLocationMessageSlot = remember { mutableStateOf<Int?>(null) }
    var mapLocationMessage by mapLocationMessageSlot
    var hasLocationPermission by remember(context) { mutableStateOf(context.hasPhoneMapLocationPermission()) }
    val completedBundle =
        (bundleUiState.download as? PhoneOfflineBundleDownloadState.Completed)?.bundle
    // The watch never fits GPX tracks at startup; startup GPX centering is owned by phoneMapStartCenterMemory.
    val hasFittedGpxOverlaySlot = rememberSaveable { mutableStateOf(true) }
    var hasFittedGpxOverlay by hasFittedGpxOverlaySlot
    val startCenterMemorySlot =
        rememberSaveable(stateSaver = phoneMapStartCenterMemorySaver) {
            mutableStateOf(PhoneMapStartCenterMemory())
        }
    val selectedPoiSlot = remember { mutableStateOf<PhoneMapPoi?>(null) }
    var selectedPoi by selectedPoiSlot
    val identifiedMapFeatureSlot = remember { mutableStateOf<PhoneOfflineMapFeature?>(null) }
    var identifiedMapFeature by identifiedMapFeatureSlot
    val selectedCheckpointIdSlot = remember { mutableStateOf<String?>(null) }
    var selectedCheckpointId by selectedCheckpointIdSlot
    // The tapped feature's pin outlives its card unless the setting ties them together.
    val tappedFeaturePinSlot = remember { mutableStateOf<PhoneMapCoordinate?>(null) }
    var tappedFeaturePin by tappedFeaturePinSlot
    val checkpointTapTolerancePx = with(LocalDensity.current) { PHONE_MAP_CHECKPOINT_TAP_TOLERANCE.toPx() }
    val mapTapGuardMarginPx = with(LocalDensity.current) { PHONE_MAP_MODE_BUTTON_TAP_GUARD_DP.dp.toPx() }
    val mapTapGuard = remember(mapTapGuardMarginPx) { PhoneMapTapGuard(mapTapGuardMarginPx) }
    val idleMapTapSlot = remember { mutableStateOf<PhoneMapIdleTap?>(null) }
    val mapFeatureJobSlot = remember { mutableStateOf<Job?>(null) }
    val interactionState =
        remember {
            PhoneMapInteractionState(
                PhoneMapInteractionSlots(
                    selectedPoiSlot,
                    identifiedMapFeatureSlot,
                    selectedCheckpointIdSlot,
                    tappedFeaturePinSlot,
                    idleMapTapSlot,
                    mapFeatureJobSlot,
                ),
            )
        }
    val poiCreationActiveSlot = rememberSaveable { mutableStateOf(false) }
    val poiCreationSlots = rememberPhonePoiCreationSlots(poiCreationActiveSlot)
    var poiCreationActive by poiCreationActiveSlot
    val poiCreationPointSlot = poiCreationSlots.point
    var poiCreationPoint by poiCreationPointSlot
    val poiCreationDialogVisibleSlot = poiCreationSlots.dialogVisible
    var poiCreationDialogVisible by poiCreationDialogVisibleSlot
    val poiNameInputSlot = poiCreationSlots.name
    var poiNameInput by poiNameInputSlot
    val poiCreationBusySlot = poiCreationSlots.busy
    var poiCreationBusy by poiCreationBusySlot
    val poiCreationErrorSlot = poiCreationSlots.error
    var poiCreationError by poiCreationErrorSlot
    val contentDialogs = remember { PhoneMapContentDialogState() }
    val routeAnalysisState = rememberPhoneMapRouteAnalysisState()
    val routeAnalysis by routeAnalysisState.slots.analysis
    val routeAnalysisSelectingPointB by routeAnalysisState.slots.selectingPointB
    val clearRouteAnalysis = routeAnalysisState::clear
    var draggedMeasurementEndpoint by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(distanceMeasurement == null) {
        if (distanceMeasurement == null) draggedMeasurementEndpoint = null
    }
    val onMeasurementDragChanged: (Int?) -> Unit = { draggedMeasurementEndpoint = it }
    val pointSelectionMarkers =
        phoneMapPointSelectionMarkers(poiCreationPoint, routeToolsState) +
            phoneMapDistanceMeasurementMarkers(distanceMeasurement, draggedMeasurementEndpoint) +
            listOfNotNull(
                (
                    searchSelection?.point ?: discoverySearchPoint?.takeIf {
                        discoveryOpen && mapUiState.toolPanel.activeTool == MapTool.GPX
                    }
                )?.let {
                    PhoneMapPointSelectionMarker(PhoneMapPointSelectionMarkerKind.SEARCH, it)
                },
                tappedFeaturePin?.takeIf { selectedPoi == null }?.let { pin ->
                    PhoneMapPointSelectionMarker(PhoneMapPointSelectionMarkerKind.SELECTED_PLACE, pin)
                },
            ) +
            remember(hikeUi.model, hikeUi.plan, mapUiState.contentVisibility.gpxTracks, hikeTrackEnabled) {
                if (mapUiState.contentVisibility.gpxTracks &&
                    hikeTrackEnabled
                ) {
                    phoneHikeMapMarkers(hikeUi)
                } else {
                    emptyList()
                }
            } +
            missionLayer
                ?.markers
                .orEmpty()
                .takeIf { mapUiState.contentVisibility.gpxTracks }
                .orEmpty()
    val routePointSelectionPhase = routeToolsState.pointSelectionPhase()
    val currentLocationAvailable = mapLocation != null && hasLocationPermission
    // Another map prompt only hides the builder; its points stay and it returns afterwards.
    val routeBuilderVisible =
        routeToolsState.isMapBuilder() &&
            !weatherPointSelection &&
            !hikeUi.pickingCheckpoint &&
            !discoveryPickingPoint &&
            !poiCreationActive &&
            !poiCreationDialogVisible &&
            poiCreationPoint == null
    val routeBuilder = remember(routeToolsViewModel) { PhoneRouteBuilderController(routeToolsViewModel) }
    val routeBuilderScreen =
        PhoneRouteBuilderScreen(
            state = routeToolsState,
            gpxItems = gpxUiState.items,
            gpxSettings = gpxSettings,
            generalSettings = generalSettings,
            currentLocation =
                mapLocation?.takeIf { currentLocationAvailable }?.let { GeoPoint(it.latitude, it.longitude) },
            panelOpen = mapUiState.toolPanel.activeTool == MapTool.GPX_TOOLS,
        )
    val trackOverlays =
        rememberPhoneMapTrackOverlays(
            PhoneMapTrackOverlayInputs(
                items = gpxUiState.items,
                showTracks = mapUiState.contentVisibility.gpxTracks,
                showSavedActivities = recordingSettings.showSavedActivities,
                customization = gpxCustomization,
                settings = gpxSettings,
                organization = libraryOrganization,
                discoverySelection = discoveryMapSelection,
                discoveredPreview =
                    discoveredPreview.takeIf {
                        discoveryOpen && mapUiState.toolPanel.activeTool == MapTool.GPX
                    },
                recording = recordingState,
                hike = hikeUi.model.takeIf { hikeTrackEnabled },
                missionOverlays = missionLayer?.overlays,
                openedFiles = openedGpxFiles,
            ),
        )
    val savedGpxGeometry = trackOverlays.savedGeometry
    val savedGpxFitSegments = trackOverlays.fitSegments
    val gpxOverlays = trackOverlays.overlays
    val switchToOfflineMap: (PhoneOfflineMap) -> Unit = { selectedMap ->
        mapUiState = mapUiState.nextComparisonSelectionRequest()
        mapSourcePreference = mapSourcePreferences.saveOffline(selectedMap)
        missingStartupOfflineMap = false
        if (cameraState.publisher == PhoneMapCameraRenderer.BASE) {
            mapRuntime.map
                ?.cameraSnapshotOrNull(mapRuntime.mapView?.pixelRatio?.toDouble() ?: 1.0)
                ?.let { cameraState = PhoneMapCameraState(it) }
        }
        liveMapPosition = null
        mapRuntime = mapRuntime.invalidate()
        mapUiState =
            mapUiState
                .changeBaseSource(PhoneMapSource.Offline(selectedMap))
                .clearUnavailableComparison(offlineMaps)
        offlineMapError = null
        mapLocationMessage = null
    }
    val activateOnlineMap: (PhoneOnlineMapSource, Boolean) -> Unit =
        activateOnlineMap@{ requestedSource, persistSelection ->
            val onlineSource =
                requestedSource.takeIf(PhoneMapRendererCatalog::isOnlineSourceAvailable)
                    ?: return@activateOnlineMap
            if (persistSelection) {
                mapSourcePreference = mapSourcePreferences.saveOnline(onlineSource)
            }
            missingStartupOfflineMap = false
            liveMapPosition = null
            mapUiState =
                mapUiState
                    .nextComparisonSelectionRequest()
                    .copy(source = PhoneMapSource.Online)
                    .let { state ->
                        val comparisonLayer =
                            state.comparison.layer.takeUnless { layer ->
                                layer == PhoneMapComparisonLayer.Online(onlineSource)
                            }
                        if (comparisonLayer == state.comparison.layer) {
                            state
                        } else {
                            state.selectComparisonLayer(comparisonLayer)
                        }
                    }.clearUnavailableComparison(offlineMaps)
            offlineMapError = null
            mapLocationMessage = null
        }
    val selectOnlineMap: (PhoneOnlineMapSource) -> Unit = { requestedSource ->
        activateOnlineMap(requestedSource, true)
    }
    val switchToOnlineMap = {
        mapSourcePreference = mapSourcePreferences.restoreOnline()
        activateOnlineMap(selectedOnlineSource, false)
    }
    phoneMapCompassLifecycle(compassSensorSource, enabled = mapActive && !mapUiState.mapMode.isOffline)
    val guidanceNeedsLocation =
        guidanceState.session != null &&
            !guidanceState.paused &&
            guidanceState.guidance?.mode != TrailGuidanceMode.FINISHED
    val mapLocationProfile =
        selectPhoneMapLocationRequestProfile(
            mapActive = mapActive,
            gpsEnabled = !mapUiState.mapMode.isOffline,
            hasLocationPermission = hasLocationPermission,
            recordingServiceOwnsLocation =
                recordingState.session.acceptsFixes || recordingState.locationUpdatesActive || guidanceNeedsLocation,
            preferredProfile = preferredLocationProfile,
        )
    phoneMapLocationLifecycle(
        source = mapLocationSource,
        profile = mapLocationProfile,
        hasLocationPermission = hasLocationPermission,
        onPermissionChanged = { hasLocationPermission = it },
    )
    val markerTrustExpectedIntervalMillis =
        recordingState.locationIntervalMillis ?: mapLocationProfile?.expectedIntervalMillis ?: 10_000L
    val visualLocation =
        rememberPhoneMapVisualLocation(
            rawLocation = mapLocation,
            enabled = mapActive && hasLocationPermission && !mapUiState.mapMode.isOffline && terrainPreview == null,
            sourceKey = recordingState.locationUpdatesActive,
            following = mapUiState.mapMode.follow != PhoneMapFollowMode.FREE,
            expectedIntervalMillis = markerTrustExpectedIntervalMillis,
        )
    val markerTrustNowElapsedRealtimeMillis =
        rememberPhoneMapMarkerTrustNow(
            mapActive = mapActive,
            location = mapLocation,
            expectedGpsIntervalMillis = markerTrustExpectedIntervalMillis,
            compassSampleElapsedRealtimeMillis = compassState.sampleElapsedRealtimeMillis,
        )
    val locationMarkerFresh =
        isPhoneMapLocationFreshForMarker(
            location = mapLocation,
            nowElapsedRealtimeMillis = markerTrustNowElapsedRealtimeMillis,
            expectedIntervalMillis = markerTrustExpectedIntervalMillis,
        )
    val gpsRingState =
        rememberPhoneGpsRingState(
            PhoneGpsRingInput(
                locationOff = mapUiState.mapMode.isOffline,
                hasLocationPermission = hasLocationPermission,
                fixElapsedRealtimeMillis = mapLocation?.fixElapsedRealtimeMillis,
                accuracyMeters = mapLocation?.accuracyMeters,
                expectedIntervalMillis = markerTrustExpectedIntervalMillis,
            ),
        )
    val compassConeTrustworthy =
        rememberPhoneCompassConeVisibility(
            locationFresh = locationMarkerFresh,
            compassTrustworthy =
                isPhoneCompassTrustworthyForCone(
                    state = compassState,
                    nowElapsedRealtimeMillis = markerTrustNowElapsedRealtimeMillis,
                ),
        )
    LaunchedEffect(compassSettings) {
        compassSensorSource.configure(compassSettings)
    }
    LaunchedEffect(mapSettings.northReferenceMode, rawMapLocation) {
        compassSensorSource.setNorthReferenceMode(mapSettings.northReferenceMode)
        compassSensorSource.updateLocation(rawMapLocation)
    }
    LaunchedEffect(elevationStore) {
        hasElevationData = withContext(Dispatchers.IO) { elevationStore.hasData() }
    }
    val currentOfflineMapsSlot = rememberUpdatedState(offlineMaps)
    val gpxSourcesReady =
        !gpxSourcesLoading &&
            gpxFolderScanLoaded &&
            !gpxUiState.isLoading &&
            gpxViewModel.loadedSources == (gpxSources to gpxFolderScan.files)
    phoneMapRouteAnalysisEffects(
        state = routeAnalysisState,
        environment =
            PhoneMapRouteAnalysisEffectEnvironment(
                gpxUi = gpxUiStateSlot,
                mapUi = mapUiStateSlot,
                gpxSettings = gpxSettingsSlot,
                generalSettings = generalSettingsSlot,
                routeTools = routeToolsStateSlot,
                poiCreationActive = poiCreationActiveSlot,
                poiCreationPoint = poiCreationPointSlot,
                sourcesReady = gpxSourcesReady,
                latestItems = { gpxViewModel.uiState.value.items },
                tracksStillCurrent = { itemsSnapshot ->
                    gpxViewModel.loadedSources == (gpxSources to gpxFolderScan.files) &&
                        gpxViewModel.uiState.value.items === itemsSnapshot
                },
                restore = { selection, items, settings, general ->
                    withContext(Dispatchers.Default) {
                        restorePhoneMapRouteAnalysis(selection, items, settings, general)
                    }
                },
            ),
    )
    val liveMapElevation =
        rememberPhoneMapLiveElevation(
            inputs =
                PhoneMapLiveElevationInputs(
                    mapActive = mapActive,
                    liveElevationEnabled = mapSettings.liveElevationEnabled,
                    onlineElevationEnabled = mapSettings.onlineElevationEnabled,
                    detachedFromLocation = mapUiState.mapMode.isDetachedFromLocation,
                    terrainDataVersion = terrainDataVersion,
                ),
            liveMapPosition = liveMapPosition,
            mapLocation = mapLocation,
            elevationRepository = elevationRepository,
            onlineElevationRepository = onlineElevationRepository,
        )
    val compassPresentation =
        remember(mapUiState.mapMode, compassState.headingDegrees, compassState.isRenderable) {
            phoneMapCompassPresentation(
                mapMode = mapUiState.mapMode,
                headingDegrees = compassState.headingDegrees.takeIf { compassState.isRenderable },
            )
        }
    val locationState =
        MapLocationState(
            hasPermission = hasLocationPermission && !mapUiState.mapMode.isOffline,
            location = mapLocation,
        )
    val navigateToOfflineFeature =
        rememberOfflineFeatureNavigation(
            context = context,
            inputs =
                PhoneOfflineFeatureNavigation(
                    location = mapLocation,
                    locationAvailable = hasLocationPermission && !mapUiState.mapMode.isOffline && locationMarkerFresh,
                    general = generalSettings,
                    gpx = gpxSettings,
                ),
            onRouteSaved = onRouteSaved,
        )
    // Read here, not inside the condition below: a composable call that only runs sometimes makes
    // Compose rebuild what follows, including the map views, so the map blinked.
    val layerPreferences = rememberPhoneLayerPreferences()
    val liveRoute =
        rememberPhoneLiveRoute(
            PhoneLiveRouteInputs(
                enabled = mapSettings.liveRoutingEnabled,
                visible =
                    mapActive &&
                        // The Layers panel holds the toggle, so the card shows the moment it is turned on.
                        mapUiState.toolPanel.showsLiveRoute() &&
                        !mapUiState.mapMode.isOffline &&
                        !storageMigrationState.phase.isPhoneStorageMigrationActive() &&
                        terrainPreview == null &&
                        !routeToolsState.isOpen &&
                        !weatherPointSelection &&
                        !hikeUi.pickingCheckpoint &&
                        !discoveryPickingPoint &&
                        !poiCreationActive &&
                        !poiCreationDialogVisible &&
                        !searchOpen &&
                        searchSelection == null &&
                        selectedPoi == null &&
                        identifiedMapFeature == null &&
                        distanceMeasurement == null &&
                        routeAnalysis == null &&
                        (
                            !mapSettings.distanceMeasurementEnabled ||
                                layerPreferences.state.measureHintSeen
                        ),
                location = mapLocation.takeIf { locationState.hasPermission && locationMarkerFresh },
                target = liveMapPosition?.target.takeIf { mapUiState.mapMode.isDetachedFromLocation },
                routingDataVersion = routingDataVersion,
                gpx = gpxSettings,
                general = generalSettings,
            ),
        )
    val gpxOverlayState =
        rememberGpxOverlayState(
            gpxOverlays = gpxOverlays,
            routePreview =
                rememberPhoneRouteToolsPreviewOverlay(routeToolsState, gpxSettings) ?: liveRoute?.preview?.overlay,
            showTracks = mapUiState.contentVisibility.gpxTracks || trackOverlays.hasTemporaryOverlays,
            settings = gpxSettings,
        )
    val folderActions =
        phoneMapFolderActions(
            services = fileServices,
            state = folderState,
            hasElevationData = hasElevationDataSlot,
            terrainVersion = terrainDataVersionSlot,
            offlineUi =
                PhoneMapOfflineFolderUi(
                    maps = offlineMapsSlot,
                    error = offlineMapErrorSlot,
                    withLoading = { work -> withOfflineMapLoading { work() } },
                    switchToOffline = switchToOfflineMap,
                ),
        )
    val filePickers =
        rememberPhoneMapFilePickers(
            PhoneMapFilePickerHandlers(
                map = { uri ->
                    coroutineScope.launch {
                        folderActions.offline.importMap {
                            withContext(Dispatchers.IO) { offlineMapStore.import(context.contentResolver, uri) }
                        }
                    }
                },
                elevationFiles = { uris ->
                    coroutineScope.launch {
                        val imported =
                            withContext(Dispatchers.IO) {
                                elevationStore.import(context.contentResolver, uris)
                            }
                        folderActions.elevation.imported(imported)
                    }
                },
                elevationFolder = { treeUri ->
                    coroutineScope.launch {
                        folderActions.elevation.select {
                            withContext(Dispatchers.IO) { elevationFolderSource.selectFolder(treeUri) }
                        }
                    }
                },
                routingFolder = { treeUri ->
                    coroutineScope.launch {
                        folderActions.routing.select {
                            withContext(Dispatchers.IO) { routingFolderSource.selectFolder(treeUri) }
                        }
                    }
                },
                mapFolder = { treeUri ->
                    coroutineScope.launch {
                        folderActions.offline.select {
                            withContext(Dispatchers.IO) { mapFolderSource.selectFolder(treeUri) }
                        }
                    }
                },
                gpxFolder = { treeUri ->
                    coroutineScope.launch {
                        folderActions.gpx.select {
                            withContext(Dispatchers.IO) { gpxFolderSource.selectFolder(treeUri) }
                        }
                    }
                },
            ),
        )
    val locationPermissionLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.RequestMultiplePermissions(),
        ) { permissions ->
            hasLocationPermission = permissions.values.any { granted -> granted }
            if (discoveryNearMePending && !hasLocationPermission) {
                discoveryNearMePending = false
                mapLocationMessage = R.string.discovery_location_permission
            }
        }

    val startMap = (mapUiState.source as? PhoneMapSource.Offline)?.map
    val startMapIdentity = startMap?.rendererIdentity
    val startBounds by produceState<PhoneMapStartBounds?>(null, startMapIdentity) {
        value =
            PhoneMapStartBounds(
                startMapIdentity,
                startMap?.let { map ->
                    withContext(Dispatchers.IO) { readPhoneMapStartBounds(map) }
                },
            )
    }
    val startBoundsReady =
        startBounds?.mapIdentity == startMapIdentity &&
            startBounds != null &&
            (startMap == null || startBounds?.bounds != null)
    val startCenterContextKey =
        remember(savedGpxGeometry, startMap?.selectionIdentity) {
            phoneMapStartCenterContextKey(savedGpxGeometry.map(PhoneMapGpxOverlay::id), startMap?.selectionIdentity)
        }
    val startCenterGpxCenter =
        remember(savedGpxGeometry, startBounds) { phoneMapGpxStartCenter(savedGpxGeometry, startBounds?.bounds) }
    val startupFallbackSlot = rememberSaveable { mutableStateOf(PhoneMapStartupFallback.WAITING) }
    phoneMapStartCenterEffects(
        inputs =
            PhoneMapStartCenterInputs(
                location =
                    PhoneMapStartLocationInputs(
                        mapActive = mapActive,
                        location = mapLocation,
                        hasAcceptedLocation = hasAcceptedMapLocation,
                        hasPermission = hasLocationPermission,
                    ),
                center =
                    PhoneMapStartCenterContext(
                        boundsReady = startBoundsReady,
                        contextKey = startCenterContextKey,
                        gpxCenter = startCenterGpxCenter,
                        hasGpx = savedGpxGeometry.isNotEmpty(),
                        camera = mapCamera,
                    ),
            ),
        uiState = mapUiStateSlot,
        memoryState = startCenterMemorySlot,
        fallbackState = startupFallbackSlot,
    )

    LaunchedEffect(offlineMapStore, mapFolderSource) {
        runPhoneMapOfflineStartup(
            PhoneMapOfflineStartupActions(
                currentPreference = { mapSourcePreference },
                currentState = { mapUiState },
                setState = { mapUiState = it },
                discover = {
                    withOfflineMapLoading {
                        withContext(Dispatchers.IO) { offlineMapStore.discover() }
                    }
                },
                synchronizeFolder = { withContext(Dispatchers.IO) { mapFolderSource.syncSelectedFolder() } },
                currentMaps = { offlineMaps },
                setMaps = { offlineMaps = it },
                setDiscoveryFinished = { offlineMapDiscoveryFinished = it },
                setLoaded = { offlineMapsLoaded = it },
                hasSelectedFolder = { mapFolderSource.hasSelectedFolder() },
                setHasSelectedFolder = { hasSelectedMapFolder = it },
                setError = { offlineMapError = it },
                setMissing = { missingStartupOfflineMap = it },
                switchToOffline = switchToOfflineMap,
                activateOnline = { activateOnlineMap(selectedOnlineSource, false) },
            ),
        )
    }
    LaunchedEffect(offlineMaps, offlineMapsLoaded) {
        mapUiState = mapUiState.refreshOfflineMapSelections(offlineMaps.takeIf { offlineMapsLoaded })
    }
    LaunchedEffect(gpxFolderSource) {
        gpxFolderScan = withContext(Dispatchers.IO) { gpxFolderSource.scanSelectedFolder() }
        hasSelectedGpxFolder = gpxFolderSource.hasSelectedFolder()
        gpxFolderScanLoaded = true
    }
    LaunchedEffect(elevationFolderSource) {
        elevationFolderSync = withContext(Dispatchers.IO) { elevationFolderSource.syncSelectedFolder() }
        hasSelectedElevationFolder = elevationFolderSource.hasSelectedFolder()
        hasElevationData = withContext(Dispatchers.IO) { elevationStore.hasData() }
        terrainDataVersion += 1L
        elevationRepository.invalidate()
    }
    LaunchedEffect(routingFolderSource) {
        routingFolderSync = withContext(Dispatchers.IO) { routingFolderSource.syncSelectedFolder() }
        routingDataVersion += 1L
        hasSelectedRoutingFolder = routingFolderSource.hasSelectedFolder()
    }
    phoneMapPopupEffects(
        inputs =
            PhoneMapPopupEffectInputs(
                mapUiState.contentVisibility.pois,
                pois,
                captureSessionId,
                captureActive,
                mapUiState.source,
                poiSettings,
            ),
        slots =
            PhoneMapPopupEffectSlots(
                selectedPoiSlot,
                identifiedMapFeatureSlot,
                tappedFeaturePinSlot,
                poiCreationPointSlot,
                poiCreationDialogVisibleSlot,
            ),
        actions =
            PhoneMapPopupEffectActions(
                currentVisibility = { mapUiState.contentVisibility.pois },
                currentSettings = { poiSettings },
                currentCaptureActive = { captureActive },
                onVisibilityChanged = onPoiVisibilityChanged,
                onSourceChanged = interactionState::clearForSourceChange,
            ),
    )
    LaunchedEffect(completedBundle) {
        if (completedBundle != null) {
            offlineMaps = withContext(Dispatchers.IO) { offlineMapStore.discover() }
            hasElevationData = withContext(Dispatchers.IO) { elevationStore.hasData() }
            terrainDataVersion += 1L
            elevationRepository.invalidate()
            onPoiDataChanged()
        }
    }
    LaunchedEffect(
        mapActive,
        gpxSources,
        gpxFolderScan.files,
        initiallyEnabledGpxId,
        gpxSourcesLoading,
        gpxFolderScanLoaded,
    ) {
        if (mapActive && !gpxSourcesLoading && gpxFolderScanLoaded) {
            gpxViewModel.synchronize(gpxSources, gpxFolderScan.files, initiallyEnabledGpxId)
        }
    }
    // A previous map session's saved route must never be attached to a newly requested mission day.
    val initialPlannedSavedRouteId = remember(onPlannedRouteFinished != null) { routeToolsState.savedRouteId }
    LaunchedEffect(routeToolsState.savedRouteId) {
        val isPreviousPlannedResult =
            onPlannedRouteFinished != null && routeToolsState.savedRouteId == initialPlannedSavedRouteId
        if (routeToolsState.savedRouteId != null && !isPreviousPlannedResult) {
            onRouteSaved()
            onPlannedRouteFinished?.invoke(routeToolsState.savedRouteId)
            if (onPlannedRouteFinished != null) routeToolsViewModel.cancel()
            if (mapUiState.toolPanel.activeTool == MapTool.GPX_TOOLS) mapUiState = mapUiState.closeTool()
        }
    }
    PhoneRouteBuilderEffects(
        viewModel = routeToolsViewModel,
        screen = routeBuilderScreen,
        onClosePanel = { mapUiState = mapUiState.closeTool() },
        onLeft = { onPlannedRouteFinished?.invoke(null) },
    )
    LaunchedEffect(routePointSelectionPhase) {
        if (routePointSelectionPhase != null && mapUiState.toolPanel.activeTool == MapTool.GPX_TOOLS) {
            mapUiState = mapUiState.collapseTool()
        }
    }
    LaunchedEffect(mapSettings.distanceMeasurementEnabled) {
        if (!mapSettings.distanceMeasurementEnabled) distanceMeasurement = null
    }
    LaunchedEffect(
        mapActive,
        mapUiState.mapMode,
        mapSettings.autoRecenterEnabled,
        mapSettings.autoRecenterDelaySeconds,
    ) {
        if (!mapActive) return@LaunchedEffect
        if (!mapSettings.autoRecenterEnabled || !mapUiState.mapMode.canAutoRecenter) return@LaunchedEffect
        delay(mapSettings.autoRecenterDelaySeconds * 1_000L)
        if (mapUiState.mapMode.canAutoRecenter) {
            mapUiState = mapUiState.copy(mapMode = mapUiState.mapMode.recenterOnLocation())
            mapLocationMessage = null
        }
    }

    val onMapModePressed = {
        if (mapUiState.mapMode.isOffline) {
            mapUiState = mapUiState.toggleMapOrientation()
            cameraState = cameraState.copy(camera = cameraState.camera.forMapMode(mapUiState.mapMode))
        } else if (mapUiState.mapMode.isDetachedFromLocation) {
            if (!hasLocationPermission) {
                locationPermissionLauncher.launch(phoneMapLocationPermissions)
            } else if (mapLocation == null) {
                mapLocationMessage = R.string.map_location_waiting
            } else {
                mapUiState = mapUiState.copy(mapMode = mapUiState.mapMode.recenterOnLocation())
                mapLocationMessage = null
            }
        } else {
            mapUiState = mapUiState.toggleMapOrientation()
        }
    }

    val onToggleOfflineMode = {
        val mode = mapUiState.mapMode.toggleOfflineMode()
        mapUiState = mapUiState.copy(mapMode = mode)
        cameraState = cameraState.copy(camera = cameraState.camera.forMapMode(mode))
        mapLocationMessage = null
        if (!mode.isOffline && !hasLocationPermission) locationPermissionLauncher.launch(phoneMapLocationPermissions)
    }

    LaunchedEffect(mapGpsOff) {
        if (mapUiState.mapMode.isOffline != mapGpsOff) onToggleOfflineMode()
    }

    val onToggleAutoRecenter = {
        val enabled = !mapSettings.autoRecenterEnabled
        mapSettings = mapSettingsPreferences.save(mapSettings.copy(autoRecenterEnabled = enabled))
        Toast
            .makeText(
                context,
                if (enabled) R.string.map_auto_center_enabled else R.string.map_auto_center_disabled,
                Toast.LENGTH_SHORT,
            ).show()
    }

    val onStorageChangeRequested: (PhoneOfflineStorageLocation) -> Unit = onStorageChangeRequested@{ target ->
        val current = offlineStorage.location()
        val pendingMigration = storageMigration.pending()
        val migrationInProgress = storageMigrationJob?.isCompleted == false
        if (migrationInProgress || storageChangeIsNoOp(target, current, offlineStorage, pendingMigration)) {
            return@onStorageChangeRequested
        }
        val selectedOfflineMapName = (mapUiState.source as? PhoneMapSource.Offline)?.map?.displayName
        storageMigrationJob =
            coroutineScope.launch {
                try {
                    storageMigrationState =
                        PhoneOfflineStorageMigrationState(
                            phase = PhoneOfflineStorageMigrationPhase.COPYING,
                            source = current,
                            target = target,
                            canCancel =
                                pendingMigration == null ||
                                    pendingMigration.phase == PhoneOfflineStorageMigrationPhase.COPYING ||
                                    pendingMigration.phase == PhoneOfflineStorageMigrationPhase.VERIFYING,
                            checking = true,
                        )
                    liveMapPosition = null
                    bundleViewModel.cancel()
                    fileTransferViewModel.cancelTransfer()
                    fileTransferViewModel.cancelPoiImport(context)
                    fileTransferViewModel.cancelRoutingDownload(context)
                    if (selectedOfflineMapName != null) {
                        mapUiState = mapUiState.changeBaseSource(PhoneMapSource.Online)
                        mapRuntime = mapRuntime.invalidate()
                    }
                    val operationsStopped =
                        withTimeoutOrNull(PHONE_STORAGE_OPERATION_STOP_TIMEOUT_MS) {
                            while (phoneStorageOperationsActive(bundleViewModel, fileTransferViewModel)) {
                                delay(PHONE_STORAGE_OPERATION_POLL_DELAY_MS)
                            }
                        } != null
                    if (!operationsStopped) {
                        storageMigrationState =
                            PhoneOfflineStorageMigrationState(
                                phase = PhoneOfflineStorageMigrationPhase.FAILED,
                                source = current,
                                target = target,
                                message =
                                    migrationTextResources.getString(
                                        R.string.storage_migration_active_data_operations_did_not_stop_in,
                                    ),
                            )
                        return@launch
                    }
                    delay(PHONE_STORAGE_RENDER_STOP_DELAY_MS)
                    val result =
                        storageMigration.move(target) { progress ->
                            withContext(Dispatchers.Main.immediate) {
                                storageMigrationState =
                                    PhoneOfflineStorageMigrationState(
                                        phase = progress.phase,
                                        source = progress.source,
                                        target = progress.target,
                                        copiedFiles = progress.copiedFiles,
                                        totalFiles = progress.totalFiles,
                                        requiredSpaceBytes = progress.requiredSpaceBytes,
                                        availableSpaceBytes = progress.availableSpaceBytes,
                                        copiedBytes = progress.copiedBytes,
                                        totalBytes = progress.totalBytes,
                                        canCancel =
                                            progress.phase == PhoneOfflineStorageMigrationPhase.COPYING ||
                                                progress.phase == PhoneOfflineStorageMigrationPhase.VERIFYING,
                                    )
                            }
                        }
                    when (result) {
                        is PhoneOfflineStorageMigrationResult.Success -> {
                            storageMigrationState =
                                PhoneOfflineStorageMigrationState(
                                    phase = PhoneOfflineStorageMigrationPhase.COMPLETE,
                                    source = result.source,
                                    target = result.target,
                                    copiedFiles = result.copiedFiles,
                                    totalFiles = result.movedFiles,
                                    reusedFiles = result.reusedFiles,
                                    replacedFiles = result.replacedFiles,
                                )
                            bundleViewModel.refreshInstalledBundles()
                            elevationFolderSync =
                                withContext(Dispatchers.IO) { elevationFolderSource.syncSelectedFolder() }
                            hasSelectedElevationFolder = elevationFolderSource.hasSelectedFolder()
                            routingFolderSync = withContext(Dispatchers.IO) { routingFolderSource.syncSelectedFolder() }
                            hasSelectedRoutingFolder = routingFolderSource.hasSelectedFolder()
                            offlineMaps = withContext(Dispatchers.IO) { offlineMapStore.discover() }
                            hasElevationData = withContext(Dispatchers.IO) { elevationStore.hasData() }
                            terrainDataVersion += 1L
                            elevationRepository.invalidate()
                            onPoiDataChanged()
                            onRouteSaved()
                            selectedOfflineMapName
                                ?.let { name -> offlineMaps.firstOrNull { map -> map.displayName == name } }
                                ?.let { migratedMap ->
                                    switchToOfflineMap(migratedMap)
                                }
                        }

                        is PhoneOfflineStorageMigrationResult.Failure -> {
                            storageMigrationState =
                                PhoneOfflineStorageMigrationState(
                                    phase = PhoneOfflineStorageMigrationPhase.FAILED,
                                    source = current,
                                    target = target,
                                    message = result.message,
                                )
                        }
                    }
                } catch (cancelled: CancellationException) {
                    if (!coroutineScope.isActive) throw cancelled
                    storageMigrationState =
                        storageMigrationState.copy(
                            phase = PhoneOfflineStorageMigrationPhase.CANCELLED,
                            canCancel = false,
                            message = migrationTextResources.getString(R.string.storage_migration_cancelled_resume),
                        )
                    selectedOfflineMapName
                        ?.let { name -> offlineMaps.firstOrNull { map -> map.displayName == name } }
                        ?.let { originalMap -> switchToOfflineMap(originalMap) }
                } finally {
                    storageMigrationJob = null
                }
            }
    }

    val openContentRename: (PhoneMapManagedContent) -> Unit = contentDialogs::openRename
    val openContentDelete: (PhoneMapManagedContent) -> Unit = contentDialogs::openDelete
    val contentOperations =
        PhoneMapContentOperations(
            slots =
                PhoneMapContentOperationSlots(
                    mapUiStateSlot,
                    mapSourcePreferenceSlot,
                    offlineMapsSlot,
                    folderState.gpxScan,
                ),
            dependencies =
                phoneMapContentOperationDependencies(
                    services = fileServices,
                    preferences = mapSourcePreferences,
                    bundles = bundleViewModel,
                    callbacks =
                        PhoneMapContentOperationCallbacks(
                            selectOffline = switchToOfflineMap,
                            selectOnline = switchToOnlineMap,
                            renameRoute = onRenameRoute,
                            deleteRoute = onDeleteRoute,
                            renamePoi = onRenamePoiSource,
                            deletePoi = onDeletePoiSource,
                        ),
                ),
        )
    val renameContent: suspend (PhoneMapManagedContent, String) -> Unit = contentOperations::rename
    val deleteContent: suspend (PhoneMapManagedContent) -> Unit = contentOperations::delete

    val onlineMapTiltDegrees =
        phoneMapTiltDegrees(
            mapSettings.tiltedViewEnabled,
            mapUiState.source,
            selectedOnlineSource,
            mapUiState.comparison.layer,
        )
    val toolsState =
        phoneMapToolPanelState(
            PhoneMapToolPanelInputs(
                mapUiState = mapUiState,
                mapSettings = mapSettings,
                selectedOnlineSource = selectedOnlineSource,
                offlineMaps = offlineMaps,
                offlineMapDiscoveryFinished = offlineMapDiscoveryFinished,
                offlineMapLoadingCount = offlineMapLoadingCount,
                hasElevationData = hasElevationData,
                bundleUiState = bundleUiState,
                mapSourcePreference = mapSourcePreference,
                hasSelectedMapFolder = hasSelectedMapFolder,
                hasSelectedElevationFolder = hasSelectedElevationFolder,
                elevationFolderSync = elevationFolderSync,
                hasSelectedRoutingFolder = hasSelectedRoutingFolder,
                routingFolderSync = routingFolderSync,
                terrainDataVersion = terrainDataVersion,
                routingDataVersion = routingDataVersion,
                offlineThemeConfig = offlineThemeConfig,
                compassSettings = compassSettings,
                compassState = compassState,
                mapCamera = mapCamera,
                gpxUiState = gpxUiState,
                gpxSettings = gpxSettings,
                gpxSourceCount = gpxSources.size,
                hasSelectedGpxFolder = hasSelectedGpxFolder,
                gpxFolderScan = gpxFolderScan,
                gpxCustomization = gpxCustomization,
                gpxSourcesReady = gpxSourcesReady,
                poiSources = poiSources,
                poiSettings = poiSettings,
                effectiveBaseThemeConfig = effectiveBaseThemeConfig,
                comparisonThemeConfig = comparisonThemeConfig,
                terrainPreviewActive = terrainPreview != null,
                generalSettings = generalSettings,
                sensorCapabilities = sensorCapabilities,
                storageLocation = offlineStorage::location,
                externalStorageAvailable = offlineStorage::isExternalAvailable,
                storageNeedsCanonicalMigration = offlineStorage::needsCanonicalMigration,
                storageMigration = storageMigrationState,
            ),
        )
    val mapActions =
        MapToolsMapsActions(
            onSelectOnline = selectOnlineMap,
            onSwitchToOnline = switchToOnlineMap,
            onSelectOffline = { selectedMap ->
                coroutineScope.launch {
                    folderActions.offline.selectMap(selectedMap) {
                        withContext(Dispatchers.IO) { offlineMapStore.validate(selectedMap) }
                    }
                }
            },
            onRenameOfflineMap = { map -> openContentRename(PhoneMapManagedContent.OfflineMap(map)) },
            onDeleteOfflineMap = { map -> openContentDelete(PhoneMapManagedContent.OfflineMap(map)) },
            onDownloadMapData = { map, elevation, routing ->
                val started = bundleViewModel.startForMap(map, elevation, routing, mapSettings.demSource)
                if (started) showOfflineBundleDownload = true
                started
            },
            onDownloadElevationForBundleArea = { areaId ->
                elevationBundleAreaId = areaId
                showOfflineBundleDownload = true
            },
            onImportMap = { filePickers.map.launch(arrayOf("application/octet-stream")) },
            onImportElevation = {
                filePickers.elevationFiles.launch(
                    arrayOf("application/octet-stream", "application/gzip", "application/zip"),
                )
            },
            onOfflineDataChanged = {
                coroutineScope.launch { folderActions.elevation.refreshData() }
            },
            onSelectElevationFolder = { filePickers.elevationFolder.launch(null) },
            onRescanElevationFolder = {
                coroutineScope.launch { folderActions.elevation.rescan() }
            },
            onClearElevationFolder = folderActions.elevation::clear,
            onSelectRoutingFolder = { filePickers.routingFolder.launch(null) },
            onRescanRoutingFolder = {
                coroutineScope.launch { folderActions.routing.rescan() }
            },
            onClearRoutingFolder = folderActions.routing::clear,
            onSelectFolder = { filePickers.mapFolder.launch(null) },
            onRescanFolder = {
                coroutineScope.launch { folderActions.offline.rescan() }
            },
            onClearFolder = folderActions.offline::clear,
            onOpenTheme = { showOfflineThemeSelector = true },
            onOpenSettingsSection = { section ->
                mapUiState =
                    mapUiState.copy(
                        toolPanel = mapUiState.toolPanel.showFeatureSettingsSection(section),
                    )
            },
            onSettingsChanged = { settings ->
                val previousDemSource = mapSettings.demSource
                mapSettings = mapSettingsPreferences.save(settings)
                if (previousDemSource != mapSettings.demSource) {
                    terrainDataVersion += 1L
                    elevationRepository.invalidate()
                    hasElevationData = elevationStore.hasData()
                }
            },
            onCompassSettingsChanged = { settings ->
                compassSettings = compassSettingsPreferences.save(settings)
            },
            onCalibrateCompass = compassSensorSource::recalibrate,
        )

    val mapPointerCoordinate =
        liveMapPosition?.target
            ?: PhoneMapCoordinate(
                latitude = mapCamera.latitude,
                longitude = mapCamera.longitude,
            )
    val onSelectRoutePoint: (PhoneMapCoordinate) -> Unit = { point ->
        routeToolsViewModel.selectMapPoint(
            point = GeoPoint(latitude = point.latitude, longitude = point.longitude),
            currentLocation = routeBuilderScreen.currentLocation,
        )
    }
    val onOpenRouteToolsSettings = { mapUiState = mapUiState.openFeatureSettings(MapTool.GPX) }
    val routeToolsActions =
        PhoneRouteToolsActions(
            onChooseToolKind = routeToolsViewModel::chooseToolKind,
            onOnlineRouting = routeToolsViewModel::setOnlineRouting,
            onSelectModificationMode = routeToolsViewModel::chooseModificationMode,
            onSelectRoute = routeToolsViewModel::selectRoute,
            onCoordinatesChanged = routeToolsViewModel::updateCoordinates,
            onResetMapPoints = routeToolsViewModel::resetMapPoints,
            onCreate = { routeToolsViewModel.create(mapLocation) },
            onOpenSettings = onOpenRouteToolsSettings,
            onPlanAcrossDays =
                onPlanAcrossDays?.let { openPlanner ->
                    {
                        val routeId = routeToolsState.selectedRouteId
                        routeToolsViewModel.cancel()
                        openPlanner(routeId)
                    }
                },
            onDismiss = {
                routeToolsViewModel.cancel()
                onPlannedRouteFinished?.invoke(null)
                if (mapUiState.toolPanel.activeTool == MapTool.GPX_TOOLS) mapUiState = mapUiState.closeTool()
            },
        )
    val onOpenRouteTools = {
        // The route builder draws on the 2D map only.
        terrainPreviewRequested = false
        terrainPreview = null
        clearRouteAnalysis()
        poiCreationActive = false
        poiCreationPoint = null
        poiCreationDialogVisible = false
        selectedPoi = null
        identifiedMapFeature = null
        tappedFeaturePin = null
        selectedCheckpointId = null
        distanceMeasurement = null
        routeToolsViewModel.openBuilder(gpxUiState.items)
        mapUiState = mapUiState.closeTool().copy(toolLauncherExpanded = false)
    }
    val routeBuilderActions =
        PhoneRouteBuilderScreenActions(
            onAddPoint = { onSelectRoutePoint(mapPointerCoordinate) },
            onOpenPanel = { mapUiState = mapUiState.openToolPage(MapTool.GPX_TOOLS, featureSettings = false) },
            onOpenSettings = routeToolsActions.onOpenSettings,
            onDismiss = routeToolsActions.onDismiss,
            onCreate = routeToolsActions.onCreate,
            onPlanAcrossDays = routeToolsActions.onPlanAcrossDays,
        )
    val onAddPoi = {
        clearRouteAnalysis()
        selectedPoi = null
        searchOpen = false
        searchViewModel.controller.cancel()
        searchSelection = null
        distanceMeasurement = null
        discoveryPickingPoint = false
        discoveryNearMePending = false
        hikeController?.cancelCheckpoint()
        poiCreationActive = false
        poiCreationPoint = null
        poiCreationDialogVisible = true
        poiNameInput = ""
        poiCreationError = false
        mapUiState = mapUiState.closeTool().copy(toolLauncherExpanded = false)
    }
    val onDistanceMeasurementGesture: (PhoneMapCoordinate, PhoneMapCoordinate) -> Unit = { first, second ->
        if (mapSettings.distanceMeasurementEnabled) {
            distanceMeasurement = PhoneMapDistanceMeasurement(first, second)
        }
    }
    val onDistanceMeasurementPointMoved: (Int, PhoneMapCoordinate) -> Unit = { index, point ->
        if (mapSettings.distanceMeasurementEnabled) {
            distanceMeasurement = distanceMeasurement?.moveEndpoint(index, point)
        }
    }
    val onSelectPoiPoint: (PhoneMapCoordinate) -> Unit = { point ->
        poiCreationActive = false
        poiCreationPoint = point
        poiCreationDialogVisible = false
        poiCreationError = false
    }
    val onSelectDiscoveryPoint: (PhoneMapCoordinate) -> Unit = { point ->
        selectPhoneMapDiscoveryPoint(
            point = point,
            slots =
                PhoneMapDiscoveryPointSlots(
                    pickingPoint = discoveryPickingPointSlot,
                    nearMePending = discoveryNearMePendingSlot,
                    searchPoint = discoverySearchPointSlot,
                    searchSelection = searchSelectionSlot,
                    selectedPoi = selectedPoiSlot,
                    hasFittedGpx = hasFittedGpxOverlaySlot,
                    ui = mapUiStateSlot,
                ),
            submit = {
                discoveryViewModel.controller.submit(
                    TrailDiscoveryQuery(GeoPoint(it.latitude, it.longitude)),
                    discoveryViewModel.settings.value.enabled,
                )
            },
            bearing = { mapCamera.bearingDegrees },
        )
    }
    LaunchedEffect(discoveryNearMePending, hasLocationPermission, mapLocation) {
        if (discoveryNearMePending && hasLocationPermission) {
            val nearby = discoveryCurrentLocationQuery(mapLocation, android.os.SystemClock.elapsedRealtime())
            if (nearby != null) {
                mapLocationMessage = null
                onSelectDiscoveryPoint(PhoneMapCoordinate(nearby.center.latitude, nearby.center.longitude))
            }
        }
    }
    LaunchedEffect(weatherPointSelection) {
        if (weatherPointSelection) {
            enterPhoneMapWeatherSelection(
                slots =
                    PhoneMapWeatherSelectionSlots(
                        toolbarHidden = mapToolbarHiddenSlot,
                        searchOpen = searchOpenSlot,
                        fittedGpx = hasFittedGpxOverlaySlot,
                        discoveryPicking = discoveryPickingPointSlot,
                        discoveryPending = discoveryNearMePendingSlot,
                        discoveryOpen = discoveryOpenSlot,
                        poiActive = poiCreationActiveSlot,
                        poiPoint = poiCreationPointSlot,
                        poiDialog = poiCreationDialogVisibleSlot,
                        selectedPoi = selectedPoiSlot,
                        searchSelection = searchSelectionSlot,
                        ui = mapUiStateSlot,
                    ),
                clearRouteAnalysis = clearRouteAnalysis,
                cancelSearch = searchViewModel.controller::cancel,
                bearing = { mapCamera.bearingDegrees },
            )
        }
    }
    val onMapTap: (PhoneMapCoordinate) -> Unit = { point ->
        handlePhoneMapTap(
            point,
            PhoneMapTapActions(
                guarded = { mapTapGuard.isLastTouchGuarded() },
                storageMoveActive = { storageMigrationState.phase.isPhoneStorageMigrationActive() },
                clearSelection = interactionState::clearForMapTap,
                checkpointAt = { tap ->
                    phoneMapCheckpointAtTap(
                        hike = hikeUi.takeIf { mapUiState.contentVisibility.gpxTracks && hikeTrackEnabled },
                        camera = mapCamera,
                        tap = tap,
                        tolerancePx = checkpointTapTolerancePx,
                    )
                },
                weatherSelection = { weatherPointSelection },
                checkpointPicking = { hikeUi.pickingCheckpoint },
                discoveryPicking = { discoveryPickingPoint },
                measurementActive = { distanceMeasurement != null },
                poiCreation = { poiCreationActive },
                routeToolsOpen = { routeToolsState.isOpen },
                selectWeather = { onWeatherPointSelected(it, null) },
                selectCheckpointPoint = { hikeController?.checkpointAt(GeoPoint(it.latitude, it.longitude)) },
                selectDiscoveryPoint = onSelectDiscoveryPoint,
                selectPoiPoint = onSelectPoiPoint,
                selectRoutePoint = onSelectRoutePoint,
                selectCheckpoint = { checkpoint ->
                    selectedPoi = null
                    selectedCheckpointId = checkpoint
                },
                idleTap = { tap ->
                    interactionState.handleIdleTap(
                        tap,
                        !searchOpen && mapSettings.tapTogglesFullscreen(mapToolbarHidden),
                        mapToolbarHiddenSlot,
                        mapUiStateSlot,
                    )
                },
            ),
        )
    }
    val onMapFeatureTap: (PhoneOfflineMapFeatureQuery) -> Unit = { query ->
        interactionState.identifyFeature(
            scope = coroutineScope,
            query = query,
            onRestoreToolbar = { mapToolbarHidden = !mapToolbarHidden },
        )
    }
    val onHikeAwarePoiSelected: (PhoneMapPoi) -> Unit = { poi ->
        handlePhoneMapPoiTap(
            poi,
            PhoneMapPoiTapActions(
                weatherSelection = { weatherPointSelection },
                checkpointPicking = { hikeUi.pickingCheckpoint },
                discoveryPicking = { discoveryPickingPoint },
                poiCreation = { poiCreationActive },
                selectWeather = onWeatherPointSelected,
                selectCheckpoint = { point, label, id ->
                    hikeController?.checkpointAt(point, label, id, requireOnRoute = false)
                },
                selectDiscovery = onSelectDiscoveryPoint,
                selectPoiPoint = onSelectPoiPoint,
                showPoi = interactionState::selectPoi,
            ),
        )
    }

    val routeAnalysisAvailable = {
        isPhoneMapRouteAnalysisAvailable(
            inspectionEnabled = gpxSettings.inspectionEnabled,
            gpxTracksVisible = mapUiState.contentVisibility.gpxTracks,
            routeToolsOpen = routeToolsState.isOpen,
            poiCreationActive = poiCreationActive,
            poiCreationPointSet = poiCreationPoint != null,
        )
    }
    val handleMapLongPress: (PhoneMapCoordinate) -> Unit = { point ->
        handlePhoneMapLongPress(
            point,
            PhoneMapLongPressActions(
                weatherSelection = { weatherPointSelection },
                checkpointPicking = { hikeUi.pickingCheckpoint },
                discoveryPicking = { discoveryPickingPoint },
                missionTakesPress = { press ->
                    // A moon is grabbed within the same finger reach as a checkpoint callout.
                    handlePhoneMapMissionLongPress(
                        press,
                        mapCamera,
                        checkpointTapTolerancePx,
                        missionLayer != null,
                        onMissionLongPress,
                    )
                },
                routeAnalysisAvailable = routeAnalysisAvailable,
                selectWeather = { onWeatherPointSelected(it, null) },
                selectCheckpointPoint = { hikeController?.checkpointAt(GeoPoint(it.latitude, it.longitude)) },
                selectDiscoveryPoint = onSelectDiscoveryPoint,
                analyzeRoute = { press ->
                    startPhoneMapRouteAnalysis(
                        scope = coroutineScope,
                        point = press,
                        actions =
                            routeAnalysisState.actions(
                                PhoneMapRouteAnalysisEnvironment(
                                    items = { gpxViewModel.uiState.value.items },
                                    settings = { gpxSettings },
                                    generalSettings = { generalSettings },
                                    available = routeAnalysisAvailable,
                                    gpxTracksVisible = { mapUiState.contentVisibility.gpxTracks },
                                    onPointASelected = { selectedPoi = null },
                                ),
                            ),
                    )
                },
            ),
        )
    }
    // Map tools read or write the data being moved, so the map stays view-only during a move.
    val onMapLongPress: (PhoneMapCoordinate) -> Unit = { point ->
        if (!storageMigrationState.phase.isPhoneStorageMigrationActive()) handleMapLongPress(point)
    }
    val backNavigation =
        PhoneMapBackNavigation(
            inputs =
                PhoneMapBackInputs(
                    weatherSelection = weatherPointSelection,
                    hikePickingCheckpoint = hikeUi.pickingCheckpoint,
                    settingsPage = settingsPage,
                    initialToolSettings = initialToolSettings,
                    routeBuilderVisible = routeBuilderVisible,
                    isVisible = isVisible,
                ),
            slots =
                PhoneMapBackSlots(
                    ui = mapUiStateSlot,
                    discoveryPicking = discoveryPickingPointSlot,
                    discoveryNearMe = discoveryNearMePendingSlot,
                    searchOpen = searchOpenSlot,
                    searchSelection = searchSelectionSlot,
                    analysis = routeAnalysisState,
                    poiActive = poiCreationActiveSlot,
                    poiDialog = poiCreationDialogVisibleSlot,
                    poiBusy = poiCreationBusySlot,
                    poiPoint = poiCreationPointSlot,
                    poiError = poiCreationErrorSlot,
                ),
            actions =
                PhoneMapBackActions(
                    cancelWeather = onCancelWeatherPoint,
                    cancelCheckpoint = { hikeController?.cancelCheckpoint() },
                    cancelSearch = searchViewModel.controller::cancel,
                    closeRouteBuilder = { routeBuilder.close(routeToolsActions.onDismiss) },
                    openMenu = onOpenMenu,
                ),
        )
    val onToolPanelBack = backNavigation::onToolPanelBack
    BackHandler(enabled = backNavigation.isEnabled()) { backNavigation.onBack() }
    val waitingForOfflineMaps =
        shouldWaitForPhoneOfflineMapStartup(
            startupComplete = offlineMapsLoaded,
            source = mapUiState.source,
            comparison = mapUiState.comparison.layer,
            installedMaps = offlineMaps,
        )
    val comparisonOverlayAlpha = mapUiState.comparison.overlayAlpha()
    val storageMoveActive = storageMigrationState.phase.isPhoneStorageMigrationActive()
    val comparisonSelection =
        phoneMapComparisonSelection(
            layer = mapUiState.comparison.layer,
            alpha = comparisonOverlayAlpha,
            storageMoveActive = storageMoveActive,
        )
    val offlineComparison = comparisonSelection.offline
    val offlineComparisonSelectionGeneration = mapUiState.comparison.selectionGeneration
    val offlineComparisonActive = comparisonSelection.offlineActive
    val onlineComparison = comparisonSelection.online
    val onlineComparisonProvider = comparisonSelection.onlineProvider
    val onlineComparisonRendererProvider = comparisonSelection.onlineRendererProvider
    val onlineComparisonActive = comparisonSelection.onlineActive
    val handover =
        rememberPhoneMapComparisonHandover(
            comparisonOwns = offlineComparisonActive || onlineComparisonActive,
            comparisonCoversBase =
                mapUiState.source is PhoneMapSource.Offline && terrainPreview == null && comparisonOverlayAlpha >= 1f,
        )
    val activeOnlineBaseSource = selectedOnlineSource.takeIf { mapUiState.source == PhoneMapSource.Online }
    val activeOnlineBaseProviderId = selectedOnlineProvider.id.takeIf { activeOnlineBaseSource != null }
    val activeOnlineComparisonSource = onlineComparison?.source
    val activeOnlineComparisonProviderId = onlineComparisonProvider?.id
    val terrainAttributionLabel = stringResource(R.string.map_tools_maps_terrain_attribution)
    // The 3D view drapes the base map only, so an offline overlay is credited in 2D alone.
    val visibleOfflineMaps =
        listOfNotNull(
            (mapUiState.source as? PhoneMapSource.Offline)?.map?.takeIf { handover.baseVisible },
            offlineComparison?.map?.takeIf { terrainPreview == null && offlineComparisonActive },
        )
    val offlineMapCreditKey = visibleOfflineMaps.map(PhoneOfflineMap::rendererIdentity)
    val offlineMapAttributions by produceState(emptyList<String>(), offlineMapCreditKey) {
        value =
            withContext(Dispatchers.IO) {
                visibleOfflineMaps.mapNotNull { map ->
                    phoneOfflineMapAttribution(readPhoneOfflineMapHeaderComment(map))
                }
            }
    }
    val mapProviderAttributions =
        offlineMapAttributions +
            listOfNotNull(
                selectedOnlineProvider.takeIf { activeOnlineBaseSource != null },
                onlineComparisonProvider.takeIf { terrainPreview == null && onlineComparisonActive },
            ).map(OnlineMapProvider::attribution) +
            listOfNotNull(
                terrainPreview
                    ?.takeIf { it.onlineProvider != null && it.onlineElevationEnabled }
                    ?.let { "<a href=\"$PHONE_ONLINE_DEM_ATTRIBUTION_URL\">$terrainAttributionLabel</a>" },
            )
    val activeOnlineBase = PhoneMapLibreActiveSource(activeOnlineBaseSource, activeOnlineBaseProviderId)
    val activeOnlineComparison =
        PhoneMapLibreActiveSource(activeOnlineComparisonSource, activeOnlineComparisonProviderId)
    val activeMapLibreRenderErrors =
        mapLibreRenderErrors.errorsForSources(
            baseSource = activeOnlineBase,
            comparisonSource = activeOnlineComparison,
        )
    LaunchedEffect(activeOnlineBase, activeOnlineComparison) {
        mapLibreRenderErrors =
            mapLibreRenderErrors.clearObsoleteSources(
                baseSource = activeOnlineBase,
                comparisonSource = activeOnlineComparison,
            )
    }
    val comparisonOwnsSemanticOverlays =
        phoneMapComparisonOwnsSemanticOverlays(
            offlineComparisonActive = offlineComparisonActive,
            onlineComparisonActive = onlineComparisonActive,
        )
    val comparisonOwnsUserCamera =
        phoneMapComparisonOwnsUserCamera(
            offlineComparisonActive = offlineComparisonActive,
            onlineComparisonActive = onlineComparisonActive,
        )
    val currentComparisonActive = {
        mapUiState.comparison.layer != null && mapUiState.comparison.overlayAlpha() > 0f
    }
    val onBaseCameraInput = { cameraState = cameraState.beginInput(PhoneMapCameraRenderer.BASE) }
    val zoomHold = remember { PhoneMapZoomHold() }
    val onComparisonCameraInput = {
        if (currentComparisonActive()) cameraState = cameraState.beginInput(PhoneMapCameraRenderer.COMPARISON)
    }
    val onBaseCameraChanged: (PhoneMapCameraSnapshot) -> Unit = { camera ->
        cameraState =
            cameraState.update(
                PhoneMapCameraRenderer.BASE,
                camera.forMapMode(mapUiState.mapMode),
                currentComparisonActive(),
            )
    }
    val onComparisonCameraChanged: (PhoneMapCameraSnapshot) -> Unit = { camera ->
        cameraState =
            cameraState.update(
                PhoneMapCameraRenderer.COMPARISON,
                camera.forMapMode(mapUiState.mapMode),
                currentComparisonActive(),
            )
    }
    val comparisonOwnsFollowAndCommands =
        phoneMapComparisonOwnsFollowAndCommands(
            baseSource = mapUiState.source,
            onlineComparisonActive = onlineComparisonActive,
            offlineComparisonActive = offlineComparisonActive,
        )
    val comparisonOwnsInitialGpxFit =
        phoneMapComparisonOwnsInitialGpxFit(
            baseSource = mapUiState.source,
            onlineComparisonActive = onlineComparisonActive,
            offlineComparisonActive = offlineComparisonActive,
        )
    val panelLayoutKey = mapUiState.toolPanel.layoutKey()
    // Opening, resizing or closing a tool panel keeps a free map where it is instead of sliding it.
    LaunchedEffect(hikeMapViewport) {
        val (oldSize, oldPanelLayout) = keptMapViewport
        keptMapViewport = hikeMapViewport to panelLayoutKey
        val panelResized = oldPanelLayout != null && oldPanelLayout != panelLayoutKey
        if (!panelResized || mapUiState.mapMode.follow != PhoneMapFollowMode.FREE || terrainPreview != null) {
            return@LaunchedEffect
        }
        phoneMapCenterKeepingVisibleMap(
            mapCamera,
            oldSize.width,
            oldSize.height,
            hikeMapViewport.width,
            hikeMapViewport.height,
        )?.let { center -> mapUiState = mapUiState.requestPanelViewportCenter(center) }
    }
    val focusActions =
        PhoneMapFocusActions(
            ui = mapUiStateSlot,
            hasFittedGpx = hasFittedGpxOverlaySlot,
            bearingDegrees = mapCamera.bearingDegrees,
            comparisonOwns = comparisonOwnsFollowAndCommands,
            onBaseCameraInput = onBaseCameraInput,
            onComparisonCameraInput = onComparisonCameraInput,
        )
    // The Mission tab moves the camera only when the user picks another day, not on every recomposition.
    LaunchedEffect(missionLayer?.focusKey) {
        val focus = missionLayer?.focus ?: return@LaunchedEffect
        focusActions.onMissionFocus(focus)
    }
    PhoneOfflineBundleBackgroundEffects(
        viewModel = bundleViewModel,
        mapVisible = isVisible,
        popupOpen = showOfflineBundleDownload,
    ) { showOfflineBundleDownload = true }
    PhoneGpxOpenFocusEffect(mapActive = mapActive, viewport = hikeMapViewport, onFocus = focusActions::onGpxOpen)
    // The tool bar sits over the bottom of the visible map, so a centred Hike cursor stays above it.
    val hikeToolbarInsetPx =
        with(LocalDensity.current) { (if (mapToolbarVisible) LocalMapToolbarHeight.current else 0.dp).roundToPx() }
    PhoneHikeMapEffects(
        controller = hikeController,
        ui = hikeUi,
        location = mapLocation,
        visible = mapUiState.contentVisibility.gpxTracks && hikeTrackEnabled && !settingsPage,
        followingLocation = !mapUiState.mapMode.isDetachedFromLocation,
        onPan = { point, kind -> focusActions.onHikePan(point, kind, hikeToolbarInsetPx) },
        onReturnToLive = focusActions::onReturnToLive,
    )
    LaunchedEffect(comparisonOwnsFollowAndCommands, offlineComparisonActive) {
        if (comparisonOwnsFollowAndCommands && offlineComparisonActive) {
            onComparisonCameraInput()
        } else if (!currentComparisonActive()) {
            onBaseCameraInput()
        }
    }
    val baseOfflineMap = (mapUiState.source as? PhoneMapSource.Offline)?.map
    phoneMapTerrainPreviewEffect(
        inputs =
            PhoneMapTerrainPreviewInputs(
                source = mapUiState.source,
                onlineSource = selectedOnlineSource,
                onlineProvider = selectedOnlineProvider,
                theme = offlineThemeConfig,
                settings = mapSettings,
                terrainDataVersion = terrainDataVersion,
                camera = mapCamera,
            ),
        slots = terrainSlots,
        current =
            PhoneMapTerrainPreviewCurrentValues(
                source = { mapUiState.source },
                settings = { mapSettings },
                theme = { offlineThemeConfig },
                terrainDataVersion = { terrainDataVersion },
            ),
    )
    phoneMapDiagnosticsEffects(
        snapshotInputs =
            PhoneMapDiagnosticSnapshotInputs(
                mapUiState = mapUiState,
                baseOfflineMap = baseOfflineMap,
                missingStartupOfflineMap = missingStartupOfflineMap,
                preferredOnlineSource = mapSourcePreference.onlineSource,
                activeBaseProviderId = selectedOnlineProvider.id,
                activeComparisonProviderId = onlineComparisonProvider?.id,
                offlineMapsLoaded = offlineMapsLoaded,
                offlineMaps = offlineMaps,
                offlineRendererRefs = offlineRendererRefs,
                baseRuntime = mapRuntime,
                comparisonRuntime = comparisonMapRuntime,
                comparisonOverlayAlpha = comparisonOverlayAlpha,
                cameraState = cameraState,
                comparisonOwnsUserCamera = comparisonOwnsUserCamera,
                comparisonOwnsSemanticOverlays = comparisonOwnsSemanticOverlays,
                offlineComparisonActive = offlineComparisonActive,
                onlineComparisonActive = onlineComparisonActive,
                comparisonOwnsFollowAndCommands = comparisonOwnsFollowAndCommands,
            ),
        capture =
            PhoneMapCaptureDiagnosticsState(
                sessionId = captureSessionId,
                active = captureActive,
                currentSessionId = { captureSessionId },
                currentActive = { captureActive },
                currentGpxLoading = { gpxUiState.isLoading },
            ),
        features =
            PhoneMapFeatureDiagnosticInputs(
                overlays = gpxOverlays,
                gpxLoading = gpxUiState.isLoading,
                markerCount = pointSelectionMarkers.size,
                measurementActive = distanceMeasurement != null,
                routeAnalysis = routeAnalysis,
                selectingPointB = routeAnalysisSelectingPointB,
                routePointSelectionPhase = { routeToolsState.pointSelectionPhase() },
                poiCreationActive = poiCreationActive,
                searchSelected = searchSelection != null,
            ),
        mapLocationSource = mapLocationSource,
    )

    val mapSearchActions =
        PhoneMapSearchActions(
            onFocus = { searchOpen = true },
            onQueryChanged = { query ->
                searchViewModel.controller.edit(query, PhoneMapCoordinate(mapCamera.latitude, mapCamera.longitude))
            },
            onOnlineChanged = { enabled ->
                generalSettingsPreferences.setOnlineSearchEnabled(enabled)
                onlinePlaceSearchEnabled = enabled
                searchViewModel.controller.setContext(enabled, poiSources.enabledFileNames())
            },
            onSearch = {
                searchViewModel.controller.submit(
                    PhoneMapCoordinate(mapCamera.latitude, mapCamera.longitude),
                )
            },
            onResultSelected = { result ->
                if (searchViewModel.controller.state.value.reply.results
                        .any { it.id == result.id }
                ) {
                    searchViewModel.controller.cancel()
                    searchOpen = false
                    selectedPoi = null
                    searchSelection = result
                    if (weatherPointSelection) {
                        onWeatherPointSelected(result.point, result.label)
                    } else if (discoveryOpen && mapUiState.toolPanel.activeTool == MapTool.GPX) {
                        discoveryPickingPoint = false
                        discoveryNearMePending = false
                        discoverySearchPoint = result.point
                        discoveryViewModel.controller.submit(
                            TrailDiscoveryQuery(
                                GeoPoint(result.point.latitude, result.point.longitude),
                            ),
                            discoveryViewModel.settings.value.enabled,
                        )
                    }
                    hasFittedGpxOverlay = true
                    if (terrainPreview == null && comparisonOwnsFollowAndCommands) {
                        onComparisonCameraInput()
                    } else {
                        onBaseCameraInput()
                    }
                    mapUiState =
                        mapUiState.requestSearchTarget(result.point, mapCamera.bearingDegrees)
                }
            },
            onDismiss = {
                searchOpen = false
                searchViewModel.controller.cancel()
            },
        )

    val poiCreation =
        PhonePoiCreationCoordinator(
            slots = poiCreationSlots,
            create = { point, name -> userPoiStore.create(point.latitude, point.longitude, name) },
            onCreated = onPoiDataChanged,
            onCoordinatesSelected = { point ->
                hasFittedGpxOverlay = true
                if (comparisonOwnsFollowAndCommands) {
                    onComparisonCameraInput()
                } else {
                    onBaseCameraInput()
                }
                mapUiState = mapUiState.requestSearchTarget(point, mapCamera.bearingDegrees)
            },
        )

    // Shared by the 2D map and the 3D terrain view.
    val poiCreationSheet: @Composable () -> Unit = {
        phonePoiCreationSheet(
            state =
                PhonePoiCreationState(
                    point = poiCreationPoint,
                    name = poiNameInput,
                    saving = poiCreationBusy,
                    saveFailed = poiCreationError,
                ),
            coordinateSeed = mapPointerCoordinate,
            actions =
                PhonePoiCreationActions(
                    onPickMap = poiCreation::pickMap,
                    onCoordinatesSelected = poiCreation::selectCoordinates,
                    onNameChanged = poiCreation::changeName,
                    onSave = { poiCreation.save(coroutineScope) },
                    onDismiss = poiCreation::dismiss,
                    onImportFile = { uri ->
                        poiCreationDialogVisible = false
                        coroutineScope.launchPhonePoiFileImport(context, uri, onPoiDataChanged)
                    },
                ),
        )
    }

    val mapControlsState =
        PhoneMapControlsState(
            camera = mapCamera,
            compassHeadingDegrees =
                compassState.headingDegrees.takeIf {
                    compassState.isRenderable && !mapUiState.mapMode.isOffline
                },
            mapMode = mapUiState.mapMode,
            mapSettings = mapSettings,
            northIndicatorVisible =
                mapSettings.northIndicatorMode.isVisibleFor(mapUiState.mapMode, compassState.isRenderable),
            showModeControl = true,
            toolbarVisible = mapToolbarVisible,
            gpsRingState = gpsRingState,
        )
    val mapControlsActions =
        PhoneMapControlsActions(
            onOpenMenu = onOpenMenu,
            onZoomIn = { mapUiState = mapUiState.requestZoom(1) },
            onZoomOut = { mapUiState = mapUiState.requestZoom(-1) },
            onCycleMapMode = onMapModePressed,
            onToggleAutoRecenter = onToggleAutoRecenter,
            onModeButtonBounds = mapTapGuard::updateGuardedBounds,
        )
    val commonOverlayActions =
        PhoneMapCommonOverlayActions(
            controls = mapControlsActions,
            search = mapSearchActions,
            onOpenBundle = { showOfflineBundleDownload = true },
            onDismissSearchResult = { searchSelection = null },
            onNavigateSearchResult = { result -> navigateToOfflineFeature(result.navigationTarget()) },
            onSaveSearchResult = { result ->
                poiNameInput = result.label
                onSelectPoiPoint(result.point)
                searchSelection = null
            },
        )
    val selectionOverlayActions =
        PhoneMapSelectionOverlayActions(
            onSelectPoi = onSelectPoiPoint,
            onCancelPoi = { poiCreationActive = false },
            onSelectWeather = { onWeatherPointSelected(it, null) },
            onCancelWeather = onCancelWeatherPoint,
        )

    fun commonOverlayState(
        controls: PhoneMapControlsState,
        terrain: Boolean,
    ) = PhoneMapCommonOverlayState(
        controls = controls,
        attributions = mapProviderAttributions,
        search = PhoneMapSearchControlState(searchState, searchOpen, mapCamera, generalSettings.isMetric),
        visible = isVisible,
        download = bundleUiState.download,
        terrain = terrain,
        searchResult = searchSelection,
        hasSelectedPoi = !terrain && selectedPoi != null,
        hasSelectedFeature = !terrain && identifiedMapFeature != null,
    )

    MapToolScaffold(
        headerContent = header@{ tool ->
            if (!isVisible) return@header
            phoneMapToolHeader(
                tool = tool,
                state = toolsState,
                contentMode = mapUiState.toolPanel.contentMode,
                resources = migrationTextResources,
                actions =
                    PhoneMapToolHeaderActions(
                        onGeneralSettingsChanged = { settings ->
                            generalSettings = generalSettingsPreferences.save(settings)
                        },
                        hikeHeaderAction = hikeHeaderAction,
                        libraryHeaderContent = libraryHeaderContent,
                        onMapLegend = navigation.onMapLegend,
                        onRouteToolSettings = routeToolsActions.onOpenSettings,
                    ),
            )
        },
        presentation =
            MapToolScaffoldState(
                panel = mapUiState.toolPanel,
                launcherExpanded = mapUiState.toolLauncherExpanded,
                fullScreenPage = settingsPage,
                toolbarVisible = mapToolbarVisible,
                layersActive =
                    terrainPreview != null ||
                        mapSettings.hasActiveMapLayer(
                            offlineBase = mapUiState.source is PhoneMapSource.Offline,
                            hasElevationData = hasElevationData,
                            comparisonActive = offlineComparisonActive || onlineComparisonActive,
                        ),
            ),
        actions =
            phoneMapScaffoldActions(
                PhoneMapScaffoldActionInputs(
                    ui = mapUiStateSlot,
                    settingsPage = settingsPage,
                    savePanelSizing = mapSettingsPreferences::saveToolPanelSizing,
                    onAddPoi = onAddPoi,
                    onOpenGpxTools = onOpenRouteTools,
                    onBack = onToolPanelBack,
                    onOpenMenu = onOpenMenu,
                ),
            ),
        mapContent = map@{
            // One place runs a swap of A and B, requested from the Layers panel or the blend bar.
            LaunchedEffect(mapUiState.comparison.swapRequested) {
                requestPhoneMapComparisonSwap(
                    coroutineScope,
                    PhoneMapComparisonSwapActions(
                        currentState = { mapUiState },
                        setState = { mapUiState = it },
                        validateOffline = { withContext(Dispatchers.IO) { offlineMapStore.validate(it) } },
                        onValidationError = { offlineMapError = it },
                        currentBaseTheme = ::currentBaseThemeConfig,
                        currentComparisonTheme = { comparisonThemeConfig },
                        currentOnlineSource = { selectedOnlineSource },
                        selectOnline = selectOnlineMap,
                        selectOffline = switchToOfflineMap,
                        changeBaseTheme = changeBaseTheme,
                        saveComparisonTheme = { comparisonThemeConfig = offlineThemePreferences.saveComparison(it) },
                    ),
                )
            }
            val preview = terrainPreview?.takeIf { isVisible }
            if (preview != null) {
                val worldWindLocation =
                    locationState.location
                        ?.takeIf { locationState.hasPermission }
                        ?.let { GeoPoint(it.latitude, it.longitude) }
                val terrainInteraction =
                    PhoneMapTerrainInteraction(
                        terrain = terrainSlots,
                        ui = mapUiStateSlot,
                        camera = cameraStateSlot,
                        position = liveMapPositionSlot,
                        dependencies =
                            PhoneMapTerrainInteractionDependencies(
                                currentMapCamera = { mapCamera },
                                location = worldWindLocation,
                                onUserMapPan = discoveryViewModel.controller::onUserMapPan,
                                poiCreationActive = { poiCreationActive },
                                selectPoiPoint = onSelectPoiPoint,
                            ),
                    )
                phoneMapTerrainSurface(
                    state =
                        PhoneMapTerrainSurfaceState(
                            preview = preview,
                            onlineElevation = onlineElevationRepository,
                            tiltControl = terrainTiltControl,
                            live =
                                PhoneWorldWindLiveState(
                                    tracks = gpxOverlayState.segments.takeIf { gpxOverlayState.isVisible }.orEmpty(),
                                    trackColor = gpxOverlayState.settings.trackColorArgb,
                                    location = worldWindLocation,
                                    locationFresh = locationMarkerFresh,
                                    mode = mapUiState.mapMode,
                                    compassBearingDegrees = compassPresentation.mapBearingDegrees,
                                    cameraCommand = mapUiState.cameraCommand,
                                    mapSettings = mapSettings,
                                    pois = pois.takeIf { mapUiState.contentVisibility.pois }.orEmpty(),
                                    poiSettings = poiSettings,
                                    selectedPoint = poiCreationPoint,
                                ),
                            callbacks = terrainInteraction.callbacks(),
                            camera = cameraState.camera,
                            poisVisible = mapUiState.contentVisibility.pois,
                        ),
                    actions =
                        PhoneMapTerrainSurfaceActions(
                            onHidden = terrainInteraction::onHidden,
                            currentCamera = { cameraState.camera },
                            poisVisible = { mapUiState.contentVisibility.pois },
                            onPoiViewportChanged = onPoiViewportChanged,
                        ),
                ) {
                    phoneMapTerrainOverlays(
                        state =
                            PhoneMapTerrainOverlaysState(
                                common =
                                    commonOverlayState(
                                        mapControlsState.copy(tiltControl = terrainTiltControl),
                                        terrain = true,
                                    ),
                                location = mapLocation,
                                elevationMeters = liveMapElevation,
                                position = liveMapPosition,
                                mapMode = mapUiState.mapMode,
                                mapSettings = mapSettings,
                                isMetric = generalSettings.isMetric,
                                locationMessage = mapLocationMessage,
                                selection =
                                    PhoneMapSelectionOverlayState(
                                        terrain = true,
                                        poiCreationActive = poiCreationActive,
                                        pointer = mapPointerCoordinate,
                                    ),
                                poiDialogVisible = poiCreationDialogVisible,
                            ),
                        commonActions = commonOverlayActions,
                        selectionActions = selectionOverlayActions,
                        onDismissLocation = { mapLocationMessage = null },
                        poiSheet = poiCreationSheet,
                    )
                }
                return@map
            }
            val displayLocationState = locationState.copy(location = visualLocation.value)
            val offlineSurfaceInputs =
                PhoneMapOfflineSurfaceInputs(
                    mapUiState = mapUiState,
                    mapSettings = mapSettings,
                    cameraState = cameraState,
                    gpx = gpxOverlayState,
                    routeAnalysis = routeAnalysis,
                    pointSelectionMarkers = pointSelectionMarkers,
                    distanceMeasurement = distanceMeasurement,
                    pois = pois,
                    poiSettings = poiSettings,
                    location = displayLocationState,
                    locationMarkerFresh = locationMarkerFresh,
                    compassConeTrustworthy = compassConeTrustworthy,
                    compassPresentation = compassPresentation,
                    compassHeading = compassState.headingDegrees,
                    compassRenderable = compassState.isRenderable,
                    comparisonOwnsUserCamera = comparisonOwnsUserCamera,
                    comparisonOwnsSemanticOverlays = comparisonOwnsSemanticOverlays,
                    comparisonOwnsFollowAndCommands = comparisonOwnsFollowAndCommands,
                    offlineComparisonActive = offlineComparisonActive,
                    handover = handover,
                    comparisonOpacity = comparisonOverlayAlpha,
                    terrainDataVersion = terrainDataVersion,
                    hasElevationData = hasElevationData,
                )
            val onlineGestureActions =
                phoneMapOnlineGestureActions(
                    ui = mapUiStateSlot,
                    gesture = onlineGestureStateSlot,
                    onUserMapPan = discoveryViewModel.controller::onUserMapPan,
                )
            val comparisonSnapshot =
                PhoneMapComparisonCoordinatorSnapshot(
                    common = offlineSurfaceInputs,
                    runtime = activeComparisonMapRuntime,
                    tiltDegrees = onlineMapTiltDegrees,
                    compassSource = compassSensorSource,
                    comparisonActive = onlineComparisonActive,
                    fitSegments = savedGpxFitSegments,
                    comparisonOwnsInitialFit = comparisonOwnsInitialGpxFit,
                    routePointSelectionPhase = routePointSelectionPhase,
                    location = mapLocation,
                    storageMoveActive = storageMoveActive,
                    zoomHold = zoomHold,
                    gestures = onlineGestureActions,
                    camera = mapCamera,
                    provider = onlineComparisonRendererProvider,
                    visible = isVisible && handover.comparisonVisible,
                    activeSource = activeOnlineComparison,
                )
            val comparisonSlots =
                PhoneMapComparisonCoordinatorSlots(
                    runtime = comparisonMapRuntimeSlot,
                    camera = cameraStateSlot,
                    ui = mapUiStateSlot,
                    settings = mapSettingsSlot,
                    gesture = onlineGestureStateSlot,
                    hasFittedGpx = hasFittedGpxOverlaySlot,
                    analysis = routeAnalysisState.slots.analysis,
                    poiSettings = poiSettingsSlot,
                    measurement = distanceMeasurementSlot,
                    poiCreationActive = poiCreationActiveSlot,
                    livePosition = liveMapPositionSlot,
                    errors = mapLibreRenderErrorsSlot,
                )
            val onlineComparisonSlots =
                phoneMapComparisonCoordinator(
                    snapshot = comparisonSnapshot,
                    slots = comparisonSlots,
                    callbacks =
                        PhoneMapComparisonCoordinatorCallbacks(
                            onCameraChanged = onComparisonCameraChanged,
                            onCameraInput = onComparisonCameraInput,
                            onViewportChanged = onPoiViewportChanged,
                            onPoiSelected = onHikeAwarePoiSelected,
                        ),
                )
            val offlineCallbackOwnership =
                PhoneMapOfflineCallbackOwnership(
                    comparisonActive = offlineComparisonActive,
                    comparisonOwnsFollow = comparisonOwnsFollowAndCommands,
                    comparisonOwnsOverlays = comparisonOwnsSemanticOverlays,
                )
            val offlineRendererErrors =
                PhoneMapOfflineRendererErrors(
                    ui = mapUiStateSlot,
                    error = offlineMapErrorSlot,
                    locationMessage = mapLocationMessageSlot,
                    comparison = offlineComparison,
                    comparisonSelectionGeneration = offlineComparisonSelectionGeneration,
                    switchToOnline = switchToOnlineMap,
                )
            val offlineCallbackActions =
                PhoneMapOfflineCallbackActions(
                    onBaseCameraChanged = onBaseCameraChanged,
                    onComparisonCameraChanged = onComparisonCameraChanged,
                    onBaseCameraInput = onBaseCameraInput,
                    onComparisonCameraInput = onComparisonCameraInput,
                    onLivePositionChanged = { liveMapPosition = it },
                    onViewportChanged = onPoiViewportChanged,
                    onPoiSelected = onHikeAwarePoiSelected,
                    onMapTap = onMapTap,
                    onMapFeatureTap = onMapFeatureTap,
                    onMapLongPress = onMapLongPress,
                    onTwoFingerTap = onDistanceMeasurementGesture,
                    onMeasurementPointMoved = onDistanceMeasurementPointMoved,
                    onMeasurementDragChanged = onMeasurementDragChanged,
                    onUserPan = onlineGestureActions.onUserPan,
                    onUserRotation = onlineGestureActions.onUserRotation,
                    onCameraCommandHandled = { commandId -> mapUiState = mapUiState.consumeCommand(commandId) },
                    onBaseMapError = offlineRendererErrors::onBaseError,
                    onComparisonMapError = offlineRendererErrors::onComparisonError,
                    onBaseFollowUnavailable = offlineRendererErrors::onFollowUnavailable,
                    onComparisonFollowUnavailable = offlineRendererErrors::onFollowUnavailable,
                )
            val offlineRendererInputs =
                PhoneMapOfflineRendererInputs(
                    surfaceInputs = offlineSurfaceInputs,
                    baseTheme = effectiveBaseThemeConfig,
                    currentComparisonTheme = { comparisonThemeConfig },
                    ownership = offlineCallbackOwnership,
                    actions = offlineCallbackActions,
                    zoomHold = zoomHold,
                    visible = isVisible,
                )
            Box(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .onSizeChanged { hikeMapViewport = it }
                        .observePhoneMapTouchDowns(mapTapGuard),
            ) {
                phoneMap2DRendererLayers(
                    state =
                        PhoneMap2DRendererState(
                            hidden =
                                phoneMapHiddenDuringStorageMove(storageMoveActive, mapUiState.source) ||
                                    waitingForOfflineMaps,
                            source = mapUiState.source,
                            onlineComparison = onlineComparison,
                            offlineComparison = offlineComparison,
                        ),
                    slots =
                        PhoneMap2DRendererSlots(
                            onlineBase = {
                                phoneMapOnlineBaseRenderer(
                                    presentation =
                                        PhoneMapOnlineBasePresentation(
                                            common = offlineSurfaceInputs,
                                            runtime = activeMapRuntime,
                                            source = selectedOnlineSource,
                                            provider = selectedOnlineProvider,
                                            activeSource = activeOnlineBase,
                                            tiltDegrees = onlineMapTiltDegrees,
                                            compassSource = compassSensorSource,
                                            fitSegments = savedGpxFitSegments,
                                            storageMoveActive = storageMoveActive,
                                            routePointSelectionPhase = routePointSelectionPhase,
                                            location = mapLocation,
                                            gestures = onlineGestureActions,
                                            zoomHold = zoomHold,
                                            visible = isVisible,
                                        ),
                                    slots =
                                        PhoneMapOnlineBaseSlots(
                                            runtime = mapRuntimeSlot,
                                            ui = mapUiStateSlot,
                                            settings = mapSettingsSlot,
                                            camera = cameraStateSlot,
                                            gesture = onlineGestureStateSlot,
                                            hasFittedGpx = hasFittedGpxOverlaySlot,
                                            poiCreationActive = poiCreationActiveSlot,
                                            errors = mapLibreRenderErrorsSlot,
                                            routeAnalysis = routeAnalysisState.slots.analysis,
                                            poiSettings = poiSettingsSlot,
                                            measurement = distanceMeasurementSlot,
                                        ),
                                    callbacks = offlineCallbackActions,
                                )
                            },
                            offlineBase = { map ->
                                phoneMapOfflineRenderer(
                                    phoneMapOfflineBaseRendererPresentation(map, offlineRendererInputs),
                                )
                            },
                            onlineComparison = { comparison, onlineBase ->
                                phoneMapOnlineComparisonContent(
                                    active = onlineComparisonActive,
                                    onlineBase = onlineBase,
                                    slots = onlineComparisonSlots,
                                ) {
                                    phoneMapComparisonSurface(
                                        snapshot = comparisonSnapshot,
                                        slots = comparisonSlots,
                                        callbacks = offlineCallbackActions,
                                        comparison = comparison,
                                        attribution = if (onlineBase) selectedOnlineProvider.attribution else null,
                                    )
                                }
                            },
                            offlineComparison = { comparison ->
                                phoneMapOfflineRenderer(
                                    phoneMapOfflineComparisonRendererPresentation(
                                        comparison.map,
                                        offlineRendererInputs,
                                    ),
                                )
                            },
                        ),
                )

                if (mapSettings.nightModeEnabled) {
                    Box(
                        modifier =
                            Modifier
                                .fillMaxSize()
                                .background(Color.Black.copy(alpha = 0.32f)),
                    )
                }
                phoneMapCommonOverlays(
                    state = commonOverlayState(mapControlsState.copy(zoomHold = zoomHold), terrain = false),
                    actions = commonOverlayActions,
                ) {
                    phoneMap2DComparisonOverlay(
                        ui = mapUiStateSlot,
                        comparisonTheme = comparisonThemeConfigSlot,
                        inputs =
                            PhoneMap2DComparisonOverlayInputs(
                                selectedOnlineSource = selectedOnlineSource,
                                baseTheme = effectiveBaseThemeConfig,
                                toolbarVisible = mapToolbarVisible,
                                routeBuilderVisible = routeBuilderVisible,
                            ),
                    )
                }

                phoneMapSelectionOverlays(
                    state =
                        PhoneMapSelectionOverlayState(
                            weatherSelection = weatherPointSelection,
                            searchOpen = searchOpen,
                            detachedFromLocation = mapUiState.mapMode.isDetachedFromLocation,
                            routePointSelection = routePointSelectionPhase != null,
                            poiCreationActive = poiCreationActive,
                            pointer = mapPointerCoordinate,
                        ),
                    actions = selectionOverlayActions,
                )
                phoneMapPlaceOverlays(
                    inputs =
                        PhoneMapPlaceOverlayInputs(
                            isMetric = generalSettings.isMetric,
                            hikeController = hikeController,
                            hike = hikeUi,
                            camera = mapCamera,
                            viewport = { hikeMapViewport },
                        ),
                    slots =
                        PhoneMapPlaceOverlaySlots(
                            cards =
                                PhoneMapPlaceCardSlots(
                                    selectedPoiSlot,
                                    identifiedMapFeatureSlot,
                                    poiNameInputSlot,
                                    mapUiStateSlot,
                                ),
                            checkpoint = selectedCheckpointIdSlot,
                        ),
                    navigate = navigateToOfflineFeature,
                    selectPoint = onSelectPoiPoint,
                )
                phoneMap2DInfoOverlays(
                    inputs =
                        PhoneMap2DInfoOverlayInputs(
                            services = fileServices,
                            preferences = preferences,
                            scope = coroutineScope,
                            routeToolsViewModel = routeToolsViewModel,
                            liveRoute = liveRoute,
                            location = mapLocation,
                            liveElevation = liveMapElevation,
                            missingStartupOfflineMap = missingStartupOfflineMap,
                            activeRenderErrors = activeMapLibreRenderErrors,
                            hikeMessage = hikeUi.mapNotice,
                            hikeController = hikeController,
                            dialogs = contentDialogs,
                        ),
                    slots =
                        PhoneMap2DInfoOverlaySlots(
                            ui = mapUiStateSlot,
                            mapSettings = mapSettingsSlot,
                            generalSettings = generalSettingsSlot,
                            measurement = distanceMeasurementSlot,
                            terrainVersion = terrainDataVersionSlot,
                            livePosition = liveMapPositionSlot,
                            offlineError = offlineMapErrorSlot,
                            renderErrors = mapLibreRenderErrorsSlot,
                            locationMessage = mapLocationMessageSlot,
                            gpxUi = gpxUiStateSlot,
                            routeTools = routeToolsStateSlot,
                            routeAnalysis = routeAnalysisState,
                        ),
                )
                if (isVisible && poiCreationDialogVisible) poiCreationSheet()
                if (isVisible && routeBuilderVisible) {
                    PhoneRouteBuilderOverlay(
                        controller = routeBuilder,
                        screen = routeBuilderScreen,
                        screenActions = routeBuilderActions,
                        showCard =
                            !searchOpen &&
                                searchSelection == null &&
                                selectedPoi == null &&
                                identifiedMapFeature == null &&
                                distanceMeasurement == null,
                        toolbarHeight = if (mapToolbarVisible) LocalMapToolbarHeight.current else 0.dp,
                    )
                }
            }
        },
        panelContent = panel@{ tool, contentMode, featureSettingsSection ->
            if (!isVisible) return@panel
            val panelOwners =
                phoneMapToolPanelOwners(
                    PhoneMapToolPanelOwnerInputs(
                        scope = coroutineScope,
                        services = fileServices,
                        preferences = preferences,
                        ui = mapUiStateSlot,
                        comparisonTheme = comparisonThemeConfigSlot,
                        offlineError = offlineMapErrorSlot,
                        selectedPoi = selectedPoiSlot,
                        poiSettings = poiSettingsSlot,
                        mapSettings = mapSettingsSlot,
                        offlineTheme = offlineThemeConfigSlot,
                        terrainVersion = terrainDataVersionSlot,
                        terrain = terrainSlots,
                        gpxViewModel = gpxViewModel,
                        gpxUi = gpxUiStateSlot,
                        gpxSettings = gpxSettingsSlot,
                        routeAnalysis = routeAnalysisState,
                        gpxCustomization = gpxCustomizationSlot,
                        currentOfflineMaps = currentOfflineMapsSlot,
                        camera = mapCamera,
                        baseOfflineMap = baseOfflineMap,
                        onlineProvider = selectedOnlineProvider,
                        selectOnline = mapActions.onSelectOnline,
                        selectOffline = mapActions.onSelectOffline,
                    ),
                )
            MapToolPanelContent(
                tool = tool,
                contentMode = contentMode,
                featureSettingsSection = featureSettingsSection,
                state = toolsState,
                hikeContent = hikeContent,
                routeToolsContent = {
                    PhoneRouteToolsPanel(
                        state = routeToolsState,
                        currentLocationAvailable = currentLocationAvailable,
                        actions = routeToolsActions,
                    )
                },
                libraryContent = libraryContent,
                discoveryOpen = discoveryOpen,
                discoveryContent = {
                    phoneMapDiscoveryPanel(
                        viewModel = discoveryViewModel,
                        camera = mapCamera,
                        slots =
                            PhoneMapDiscoveryPanelSlots(
                                ui = mapUiStateSlot,
                                open = discoveryOpenSlot,
                                pickingPoint = discoveryPickingPointSlot,
                                nearMePending = discoveryNearMePendingSlot,
                                preview = discoveredPreviewSlot,
                                hasFittedGpx = hasFittedGpxOverlaySlot,
                            ),
                        dependencies =
                            PhoneMapDiscoveryPanelDependencies(
                                currentCamera = { mapCamera },
                                hasLocationPermission = { hasLocationPermission },
                                requestLocationPermission = {
                                    locationPermissionLauncher.launch(phoneMapLocationPermissions)
                                },
                                currentPointer = { mapPointerCoordinate },
                                selectPoint = onSelectDiscoveryPoint,
                                searchPlace = {
                                    onlinePlaceSearchEnabled = true
                                    searchViewModel.controller.setContext(true, poiSources.enabledFileNames())
                                    searchOpen = true
                                },
                            ),
                    )
                },
                actions =
                    phoneMapToolPanelActions(
                        PhoneMapToolPanelActionInputs(
                            ui = mapUiStateSlot,
                            maps = mapActions,
                            gpx = panelOwners.gpx,
                            poi = panelOwners.poi,
                            layer = panelOwners.layer,
                            terrain = panelOwners.terrain,
                            dialogs = contentDialogs,
                            deleteContent = deleteContent,
                            onAddPoi = onAddPoi,
                            saveGpxCustomization = gpxCustomizationPreferences::save,
                            selectGpxFolder = { filePickers.gpxFolder.launch(null) },
                            rescanGpxFolder = { coroutineScope.launch { folderActions.gpx.rescan() } },
                            clearGpxFolder = folderActions.gpx::clear,
                            onPoiSourceVisibilityChanged = onPoiSourceVisibilityChanged,
                            changeBaseTheme = changeBaseTheme,
                            saveMapSettings = mapSettingsPreferences::save,
                            mapSettings = mapSettingsSlot,
                            settingsPage = settingsPage,
                            onOpenSettings = navigation.onOpenSettings,
                            saveGeneralSettings = generalSettingsPreferences::save,
                            generalSettings = generalSettingsSlot,
                            openBundleDownload = {
                                elevationBundleAreaId = null
                                showOfflineBundleDownload = true
                            },
                            onStorageChangeRequested = onStorageChangeRequested,
                            onStorageMigrationCancelled = {
                                if (storageMigrationState.canCancel) {
                                    storageMigrationState =
                                        storageMigrationState.copy(
                                            canCancel = false,
                                            message =
                                                migrationTextResources.getString(
                                                    R.string.map_tools_settings_storage_cancelling,
                                                ),
                                        )
                                    storageMigrationJob?.cancel()
                                }
                            },
                        ),
                    ),
            )
        },
    )

    phoneMapContentDialogs(
        state = contentDialogs,
        visible = isVisible,
        scope = coroutineScope,
        renameContent = renameContent,
        deleteContent = deleteContent,
    )

    if (isVisible && showOfflineThemeSelector) {
        offlineThemeSelector(
            config = offlineThemeConfig,
            onDismiss = { showOfflineThemeSelector = false },
            onChange = { config -> offlineThemeConfig = offlineThemePreferences.save(config) },
            onCatalogChanged = {
                offlineThemeConfig = offlineThemePreferences.load()
                comparisonThemeConfig = offlineThemePreferences.loadComparison()
            },
        )
    }

    if (isVisible && showOfflineBundleDownload) {
        PhoneOfflineBundleDialog(
            uiState = bundleUiState,
            onDismiss = {
                showOfflineBundleDownload = false
                elevationBundleAreaId = null
            },
            onStart = { selection ->
                mapSettings = mapSettingsPreferences.save(mapSettings.copy(demSource = selection.demSource))
                bundleViewModel.start(selection)
            },
            onPause = bundleViewModel::pause,
            onStop = bundleViewModel::stop,
            onCancel = bundleViewModel::cancel,
            onResume = bundleViewModel::resume,
            onUpdatePausedSelection = bundleViewModel::updatePausedSelection,
            onCheckForUpdates = bundleViewModel::checkForUpdates,
            onRefreshSelected = bundleViewModel::refreshSelected,
            onToggleRefreshSelection = bundleViewModel::toggleRefreshSelection,
            onClearUpdateChecks = bundleViewModel::clearUpdateChecks,
            initialDemSource = mapSettings.demSource,
            initialAreaId = elevationBundleAreaId,
            initialIncludeRouting = elevationBundleAreaId == null,
        )
    }
}

internal const val PHONE_MAP_LIBRE_DIAGNOSTICS_TAG = "PhoneMapLibre"

internal fun PhoneMapLocation.toAndroidLocation(): android.location.Location =
    android.location.Location("phone-map").apply {
        latitude = this@toAndroidLocation.latitude
        longitude = this@toAndroidLocation.longitude
        val metadata = this@toAndroidLocation.toAndroidLocationMetadata()
        metadata.accuracyMeters?.let(::setAccuracy)
        metadata.altitudeMeters?.let(::setAltitude)
        metadata.elapsedRealtimeNanos?.let { elapsedRealtimeNanos = it }
    }
