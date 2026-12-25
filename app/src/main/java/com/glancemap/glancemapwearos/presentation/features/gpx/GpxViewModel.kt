package com.glancemap.glancemapwearos.presentation.features.gpx

import android.content.res.Resources
import android.location.Location
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.glancemap.glancemapwearos.R
import com.glancemap.glancemapwearos.core.gpx.GpxElevationFilterConfig
import com.glancemap.glancemapwearos.core.gpx.GpxElevationFilterDefaults
import com.glancemap.glancemapwearos.core.routing.RoutePlanner
import com.glancemap.glancemapwearos.core.routing.RoutePlannerRequest
import com.glancemap.glancemapwearos.core.service.diagnostics.DebugTelemetry
import com.glancemap.glancemapwearos.core.service.location.policy.LocationFixPolicy
import com.glancemap.glancemapwearos.data.repository.GpxExportRepository
import com.glancemap.glancemapwearos.data.repository.GpxRepositoryImpl
import com.glancemap.glancemapwearos.data.repository.PoiRepository
import com.glancemap.glancemapwearos.data.repository.SettingsRepository
import com.glancemap.glancemapwearos.presentation.SyncManager
import com.glancemap.glancemapwearos.presentation.features.navigate.guidance.GpxGuidanceSession
import com.glancemap.glancemapwearos.presentation.features.recording.RecordingElevationProvider
import com.glancemap.glancemapwearos.presentation.features.routetools.RouteToolCreatePreview
import com.glancemap.glancemapwearos.presentation.features.routetools.RouteToolKind
import com.glancemap.glancemapwearos.presentation.features.routetools.RouteToolModifyPreview
import com.glancemap.glancemapwearos.presentation.features.routetools.RouteToolSaveResult
import com.glancemap.glancemapwearos.presentation.features.routetools.RouteToolSession
import com.glancemap.glancemapwearos.presentation.features.routetools.routeToolFailureMessage
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.mapsforge.core.model.LatLong
import java.io.File

private fun String.telemetryToken(): String =
    replace(Regex("\\s+"), "_")
        .take(100)

data class GpxRouteServices(
    val planner: RoutePlanner,
    val elevationProvider: RecordingElevationProvider,
)

// Keep the existing UI API; resource-backed defaults and labels do not change its inputs.
@Suppress("LongParameterList")
class GpxViewModel(
    private val resources: Resources,
    private val gpxRepository: GpxRepositoryImpl,
    private val gpxExportRepository: GpxExportRepository,
    private val syncManager: SyncManager,
    private val settingsRepository: SettingsRepository,
    private val poiRepository: PoiRepository,
    private val routeServices: GpxRouteServices,
) : ViewModel() {
    private val _gpxFiles = MutableStateFlow<List<GpxFileState>>(emptyList())
    val gpxFiles: StateFlow<List<GpxFileState>> = _gpxFiles.asStateFlow()

    private val _lastVisitedGpxListPage =
        MutableStateFlow(SettingsRepository.DEFAULT_GPX_LIST_PAGE)
    val lastVisitedGpxListPage: StateFlow<String> = _lastVisitedGpxListPage.asStateFlow()

    private val _activeGpxDetails = MutableStateFlow<List<GpxTrackDetails>>(emptyList())
    val activeGpxDetails: StateFlow<List<GpxTrackDetails>> = _activeGpxDetails.asStateFlow()

    private val trackInspection =
        GpxTrackInspection(
            scope = viewModelScope,
            activeTracks = { activeGpxDetails.value },
            cachedProfile = { trackId -> cachedProfile(trackId) },
            etaProjectionFor = { trackId, profile ->
                getOrBuildEtaProjection(path = trackId, sig = profile.sig, profile = profile)
            },
        )
    val inspectionUiState: StateFlow<GpxInspectionUiState?> = trackInspection.uiState
    val selectedPointA: StateFlow<LatLong?> = trackInspection.selectedPointA
    val selectedPointB: StateFlow<LatLong?> = trackInspection.selectedPointB
    val selectingPointB: StateFlow<Boolean> = trackInspection.selectingPointB

    private val _elevationProfileUiState = MutableStateFlow<GpxElevationProfileUiState?>(null)
    val elevationProfileUiState: StateFlow<GpxElevationProfileUiState?> =
        _elevationProfileUiState.asStateFlow()
    private val _elevationProfileLocationMarker = MutableStateFlow<ElevationProfileLocationMarker?>(null)
    val elevationProfileLocationMarker: StateFlow<ElevationProfileLocationMarker?> =
        _elevationProfileLocationMarker.asStateFlow()

    private val _exportUiState = MutableStateFlow(GpxExportUiState())
    val exportUiState: StateFlow<GpxExportUiState> = _exportUiState.asStateFlow()

    private val turnByTurnGuidance =
        GpxTurnByTurnGuidanceController(
            scope = viewModelScope,
            resources = resources,
            gpxRepository = gpxRepository,
            settingsRepository = settingsRepository,
            loadProfile = { absolutePath, file ->
                getOrBuildProfile(path = absolutePath, file = file, sig = sigOf(file))
            },
            displayTitleFor = { absolutePath -> _gpxFiles.value.firstOrNull { it.path == absolutePath }?.displayTitle },
        )
    val turnByTurnGuidanceSession: StateFlow<GpxGuidanceSession?> = turnByTurnGuidance.session
    val turnByTurnGuidancePaused: StateFlow<Boolean> = turnByTurnGuidance.paused

    private var lastObservedActiveGpxPaths: Set<String>? = null
    private var previousGpxWaypointPoiFolderLinkEnabled: Boolean? = null

    private var elevationProfileLocationJob: Job? = null

    // ----------------------------
    // CACHES
    // ----------------------------
    private data class CachedEta(
        val sig: FileSig,
        val modelConfig: GpxEtaModelConfig,
        val projection: GpxEtaProjection?,
    )

    private data class UserProfileWeights(
        val userWeightKg: Float,
        val backpackWeightKg: Float,
        val bikeWeightKg: Float,
        val activityProfile: String,
    )

    private val metaCache = LinkedHashMap<String, GpxLibrarySummary>(64, 0.75f, true)
    private val profileCache = LinkedHashMap<String, TrackProfile>(16, 0.75f, true)
    private val etaCache = LinkedHashMap<String, CachedEta>(16, 0.75f, true)
    private val cacheLock = Any()
    private var reloadGeneration = 0L
    private var hasObservedInitialActivePaths = false
    private val initialGpxLoadCompleted = CompletableDeferred<Unit>()
    private var openEtaRefreshJob: Job? = null
    private val reloadCoordinator =
        GpxReloadCoordinator(
            scope = viewModelScope,
            reload = ::reloadFromDisk,
            onFailure = { error ->
                DebugTelemetry.log(
                    "GpxViewModel",
                    "reload failed type=${error.javaClass.simpleName}",
                )
            },
        )

    // Reading a longer list in order would drop each summary just before the next reload needs it.
    private val maxMetaCacheEntries = 512
    private val maxProfileCacheEntries = 24
    private var etaModelConfig =
        GpxEtaModelConfig(
            flatSpeedMps = SettingsRepository.DEFAULT_GPX_FLAT_SPEED_MPS.toDouble(),
            advancedVerticalRateEnabled = SettingsRepository.DEFAULT_GPX_ADVANCED_ETA_ENABLED,
            staminaAdjustmentEnabled = SettingsRepository.DEFAULT_GPX_STAMINA_ADJUSTMENT_ENABLED,
            activityProfile = SettingsRepository.DEFAULT_ACTIVITY_PROFILE,
            userWeightKg = SettingsRepository.DEFAULT_USER_WEIGHT_KG.toDouble(),
            backpackWeightKg = SettingsRepository.DEFAULT_BACKPACK_WEIGHT_KG.toDouble(),
            bikeWeightKg = SettingsRepository.DEFAULT_BIKE_WEIGHT_KG.toDouble(),
            uphillVerticalMetersPerHour = SettingsRepository.DEFAULT_GPX_UPHILL_VERTICAL_METERS_PER_HOUR.toDouble(),
            downhillVerticalMetersPerHour = SettingsRepository.DEFAULT_GPX_DOWNHILL_VERTICAL_METERS_PER_HOUR.toDouble(),
        )
    private var elevationFilterConfig = GpxElevationFilterDefaults.defaultConfig()
    private var userWeightKg = SettingsRepository.DEFAULT_USER_WEIGHT_KG
    private var backpackWeightKg = SettingsRepository.DEFAULT_BACKPACK_WEIGHT_KG
    private var bikeWeightKg = SettingsRepository.DEFAULT_BIKE_WEIGHT_KG
    private var activeActivityProfile = SettingsRepository.DEFAULT_ACTIVITY_PROFILE
    private val routeToolOperations =
        GpxRouteToolOperations(
            resources = resources,
            gpxRepository = gpxRepository,
            routePlanner = routeServices.planner,
            activeGpxFiles = { _gpxFiles.value },
            elevationFilterConfig = { elevationFilterConfig },
            etaModelConfig = { etaModelConfig },
        )

    init {
        settingsRepository.gpxLastVisitedListPage
            .onEach { page -> _lastVisitedGpxListPage.value = page }
            .launchIn(viewModelScope)

        combine(
            combine(
                settingsRepository.gpxFlatSpeedMps,
                settingsRepository.gpxAdvancedEtaEnabled,
                settingsRepository.gpxStaminaAdjustmentEnabled,
                settingsRepository.gpxUphillVerticalMetersPerHour,
                settingsRepository.gpxDownhillVerticalMetersPerHour,
            ) { flatSpeedMps, advancedEnabled, staminaEnabled, uphillMetersPerHour, downhillMetersPerHour ->
                GpxEtaModelConfig(
                    flatSpeedMps =
                        flatSpeedMps
                            .toDouble()
                            .coerceIn(0.0, SettingsRepository.MAX_GPX_FLAT_SPEED_MPS.toDouble()),
                    advancedVerticalRateEnabled = advancedEnabled,
                    staminaAdjustmentEnabled = staminaEnabled,
                    uphillVerticalMetersPerHour =
                        uphillMetersPerHour
                            .toDouble()
                            .coerceIn(
                                SettingsRepository.MIN_GPX_VERTICAL_METERS_PER_HOUR.toDouble(),
                                SettingsRepository.MAX_GPX_UPHILL_VERTICAL_METERS_PER_HOUR.toDouble(),
                            ),
                    downhillVerticalMetersPerHour =
                        downhillMetersPerHour
                            .toDouble()
                            .coerceIn(
                                SettingsRepository.MIN_GPX_VERTICAL_METERS_PER_HOUR.toDouble(),
                                SettingsRepository.MAX_GPX_DOWNHILL_VERTICAL_METERS_PER_HOUR.toDouble(),
                            ),
                )
            },
            settingsRepository.activityProfile,
            settingsRepository.userWeightKg,
            settingsRepository.backpackWeightKg,
            settingsRepository.bikeWeightKg,
        ) { config, activityProfile, userWeightKg, backpackWeightKg, bikeWeightKg ->
            config.copy(
                activityProfile = activityProfile.resolvedActivityProfile(),
                userWeightKg = userWeightKg.toDouble(),
                backpackWeightKg = backpackWeightKg.toDouble(),
                bikeWeightKg = bikeWeightKg.toDouble(),
            )
        }.onEach { config ->
            if (config == etaModelConfig) return@onEach

            etaModelConfig = config
            clearEtaProjectionCache()

            requestGpxReloadAndRefreshOpenEtaUi()
        }.launchIn(viewModelScope)

        combine(
            settingsRepository.gpxElevationSmoothingDistanceMeters,
            settingsRepository.gpxElevationNeutralDiffThresholdMeters,
            settingsRepository.gpxElevationTrendActivationThresholdMeters,
            settingsRepository.gpxElevationAutoAdjustPerGpx,
        ) { smoothingDistanceMeters, neutralDiffThresholdMeters, trendActivationThresholdMeters, autoAdjustPerGpx ->
            GpxElevationFilterDefaults.sanitize(
                GpxElevationFilterConfig(
                    smoothingDistanceMeters = smoothingDistanceMeters,
                    neutralDiffThresholdMeters = neutralDiffThresholdMeters,
                    trendActivationThresholdMeters = trendActivationThresholdMeters,
                    autoAdjustPerGpx = autoAdjustPerGpx,
                ),
            )
        }.onEach { config ->
            if (config == elevationFilterConfig) return@onEach

            elevationFilterConfig = config
            clearProfileMetadataCaches()

            requestGpxReloadAndRefreshOpenEtaUi()
        }.launchIn(viewModelScope)

        combine(
            settingsRepository.userWeightKg,
            settingsRepository.backpackWeightKg,
            settingsRepository.bikeWeightKg,
            settingsRepository.activityProfile,
        ) { userWeightKg, backpackWeightKg, bikeWeightKg, activityProfile ->
            UserProfileWeights(
                userWeightKg = userWeightKg,
                backpackWeightKg = backpackWeightKg,
                bikeWeightKg = bikeWeightKg,
                activityProfile = activityProfile,
            )
        }.onEach { profileWeights ->
            if (
                profileWeights.userWeightKg == userWeightKg &&
                profileWeights.backpackWeightKg == backpackWeightKg &&
                profileWeights.bikeWeightKg == bikeWeightKg &&
                profileWeights.activityProfile == activeActivityProfile
            ) {
                return@onEach
            }

            userWeightKg = profileWeights.userWeightKg
            backpackWeightKg = profileWeights.backpackWeightKg
            bikeWeightKg = profileWeights.bikeWeightKg
            activeActivityProfile = profileWeights.activityProfile
            clearMetadataCache()

            requestGpxReload()
        }.launchIn(viewModelScope)

        viewModelScope.launch {
            initialGpxLoadCompleted.await()
            turnByTurnGuidance.restore()
        }

        gpxRepository
            .getActiveGpxFiles()
            .onEach { activePaths ->
                val isInitial = !hasObservedInitialActivePaths
                hasObservedInitialActivePaths = true
                val reloadId = reloadCoordinator.request()
                reloadCoordinator.await(reloadId)
                syncLinkedGpxWaypointPoiFolders(activePaths)
                if (isInitial) initialGpxLoadCompleted.complete(Unit)
            }.launchIn(viewModelScope)

        settingsRepository.linkGpxWaypointPoiFolders
            .onEach { enabled ->
                val wasEnabled = previousGpxWaypointPoiFolderLinkEnabled
                previousGpxWaypointPoiFolderLinkEnabled = enabled
                if (enabled && wasEnabled == false) {
                    gpxRepository
                        .getActiveGpxFiles()
                        .first()
                        .forEach { path -> setLinkedGpxWaypointPoiEnabled(path = path, enabled = true) }
                }
            }.launchIn(viewModelScope)

        syncManager.gpxSyncRequest
            .onEach { requestGpxReload() }
            .launchIn(viewModelScope)
    }

    fun loadGpxFiles() {
        requestGpxReload()
    }

    fun setLastVisitedGpxListPage(page: String) {
        if (_lastVisitedGpxListPage.value == page) return

        _lastVisitedGpxListPage.value = page
        viewModelScope.launch {
            settingsRepository.setGpxLastVisitedListPage(page)
        }
    }

    private fun beginReloadGeneration(): Long =
        synchronized(cacheLock) {
            reloadGeneration += 1L
            reloadGeneration
        }

    private fun isCurrentReloadGeneration(generation: Long): Boolean =
        synchronized(cacheLock) {
            generation == reloadGeneration
        }

    private fun clearAllGpxCaches() {
        synchronized(cacheLock) {
            reloadGeneration += 1L
            metaCache.clear()
            profileCache.clear()
            etaCache.clear()
        }
    }

    private fun clearEtaProjectionCache() {
        synchronized(cacheLock) {
            reloadGeneration += 1L
            etaCache.clear()
        }
    }

    private fun clearProfileMetadataCaches() {
        synchronized(cacheLock) {
            reloadGeneration += 1L
            metaCache.clear()
            profileCache.clear()
            etaCache.clear()
        }
    }

    private fun clearMetadataCache() {
        synchronized(cacheLock) {
            reloadGeneration += 1L
            metaCache.clear()
        }
    }

    /** Entries of the other files stay: each one is checked against its file's size and time when it is read. */
    private fun removeCachedGpx(path: String) {
        synchronized(cacheLock) {
            reloadGeneration += 1L
            metaCache.remove(path)
            profileCache.remove(path)
            etaCache.remove(path)
        }
    }

    private fun pruneCachesToExistingPaths(existingPaths: Set<String>) {
        synchronized(cacheLock) {
            metaCache.keys.retainAll(existingPaths)
            profileCache.keys.retainAll(existingPaths)
            etaCache.keys.retainAll(existingPaths)
        }
    }

    private fun cachedMeta(
        path: String,
        sig: FileSig,
    ): GpxLibrarySummary? =
        synchronized(cacheLock) {
            metaCache[path]?.takeIf { it.sig == sig }
        }

    private fun cachedProfile(
        path: String,
        sig: FileSig? = null,
        elevationConfig: GpxElevationFilterConfig? = null,
    ): TrackProfile? =
        synchronized(cacheLock) {
            profileCache[path]?.takeIf { profile ->
                (sig == null || profile.sig == sig) &&
                    (elevationConfig == null || profile.elevationFilterConfig == elevationConfig)
            }
        }

    private fun putProfileCache(
        path: String,
        profile: TrackProfile,
    ) {
        synchronized(cacheLock) {
            profileCache[path] = profile
            profileCache.trimTo(maxProfileCacheEntries)
        }
    }

    private fun putMetaCache(
        path: String,
        meta: GpxLibrarySummary,
        cacheGeneration: Long,
    ) {
        synchronized(cacheLock) {
            if (cacheGeneration != reloadGeneration) return
            metaCache[path] = meta
            metaCache.trimTo(maxMetaCacheEntries)
        }
    }

    private fun cachedEta(
        path: String,
        sig: FileSig,
        modelConfig: GpxEtaModelConfig,
    ): CachedEta? =
        synchronized(cacheLock) {
            etaCache[path]
                ?.takeIf { cached ->
                    cached.sig == sig && cached.modelConfig == modelConfig
                }
        }

    private fun putEtaCache(
        path: String,
        sig: FileSig,
        modelConfig: GpxEtaModelConfig,
        projection: GpxEtaProjection?,
    ) {
        synchronized(cacheLock) {
            etaCache[path] =
                CachedEta(
                    sig = sig,
                    modelConfig = modelConfig,
                    projection = projection,
                )
            etaCache.trimTo(maxProfileCacheEntries)
        }
    }

    suspend fun clearDerivedCaches() {
        clearAllGpxCaches()
        reloadGpxFilesAndWait()
        refreshOpenEtaUi()
    }

    private fun requestGpxReload(): Long? {
        if (!hasObservedInitialActivePaths) return null
        return reloadCoordinator.request()
    }

    private fun requestGpxReloadAndRefreshOpenEtaUi() {
        val reloadId = requestGpxReload()
        openEtaRefreshJob?.cancel()
        openEtaRefreshJob =
            viewModelScope.launch {
                if (reloadId == null) {
                    initialGpxLoadCompleted.await()
                } else {
                    reloadCoordinator.await(reloadId)
                }
                refreshOpenEtaUi()
            }
    }

    private suspend fun reloadGpxFilesAndWait() {
        val reloadId = requestGpxReload()
        if (reloadId == null) {
            initialGpxLoadCompleted.await()
        } else {
            reloadCoordinator.await(reloadId)
        }
    }

    // Each guard avoids another filesystem read when a newer reload request has superseded this one.
    @Suppress("ReturnCount")
    private suspend fun reloadFromDisk(requestId: Long) {
        if (!reloadCoordinator.isCurrent(requestId)) return
        val files = gpxRepository.listGpxFiles()
        if (!reloadCoordinator.isCurrent(requestId)) return
        val activePaths = gpxRepository.getActiveGpxFiles().first()
        if (!reloadCoordinator.isCurrent(requestId)) return
        loadAndProcessGpxFiles(files, activePaths, requestId)
    }

    // Keep the validated cold-load and activity recovery pipeline after the summary fast path.
    @Suppress("LongMethod", "CyclomaticComplexMethod")
    private suspend fun loadAndProcessGpxFiles(
        files: List<File>,
        activePaths: Set<String>,
        requestId: Long,
    ) {
        if (!reloadCoordinator.isCurrent(requestId)) return
        val reloadId = beginReloadGeneration()
        val existingPaths = files.asSequence().map { it.absolutePath }.toSet()
        pruneCachesToExistingPaths(existingPaths)
        val filterConfig = elevationFilterConfig
        val etaConfig = etaModelConfig

        val fileStates =
            withContext(Dispatchers.IO) {
                processFilesUntilCurrent(
                    files = files,
                    isCurrent = { reloadCoordinator.isCurrent(requestId) },
                    onFileFailure = { file, error ->
                        logGpxFileFailure("list", error)
                        unreadableGpxFileState(file, isActive = file.absolutePath in activePaths)
                    },
                    processFile = { file ->
                        val path = file.absolutePath
                        val sig = sigOf(file)

                        val cachedSummary = cachedMeta(path, sig)
                        cachedSummary.loadOrReuseGpxFileState(
                            sig = sig,
                            elevationFilterConfig = filterConfig,
                            etaModelConfig = etaConfig,
                            isActive = path in activePaths,
                        ) {
                            val cachedMeta = cachedSummary?.fileState
                            val cachedProfile =
                                cachedProfile(
                                    path = path,
                                    sig = sig,
                                    elevationConfig = filterConfig,
                                )

                            val parsed =
                                if (cachedMeta != null && cachedProfile != null) {
                                    null
                                } else {
                                    parseGpxData(file)
                                }
                            val profile =
                                cachedProfile ?: buildProfile(
                                    sig = sig,
                                    pts = parsed?.points ?: emptyList(),
                                    elevationFilterConfig = filterConfig,
                                ).also { created ->
                                    if (isCurrentReloadGeneration(reloadId)) {
                                        putProfileCache(path, created)
                                    }
                                }
                            val isActivity =
                                cachedMeta?.isActivity
                                    ?: parsed?.isActivity
                                    ?: file.name.startsWith("Recording-", ignoreCase = true)
                            val activityProfile =
                                if (isActivity) {
                                    recoverActivityDemProfileIfNeeded(
                                        sig = sig,
                                        profile = profile,
                                        parsed = parsed,
                                    )
                                } else {
                                    profile
                                }
                            val activitySummary =
                                when {
                                    !isActivity -> null
                                    cachedMeta?.activitySummary?.hasElevationData == true -> cachedMeta.activitySummary
                                    parsed != null ->
                                        buildSavedActivitySummary(
                                            profile = activityProfile,
                                            parsed = parsed,
                                            profileContext = savedActivityProfileContext(),
                                        )
                                    cachedMeta?.activitySummary != null ->
                                        cachedMeta.activitySummary.withRecoveredElevationIfAvailable(
                                            activityProfile,
                                            savedActivityProfileContext(),
                                        )
                                    else -> null
                                }
                            val recordingActivityProfile =
                                if (isActivity) {
                                    parsed?.activitySummary?.activityProfile?.resolvedActivityProfile()
                                        ?: cachedMeta?.activityProfile
                                        ?: SettingsRepository.ACTIVITY_PROFILE_HIKE
                                } else {
                                    null
                                }
                            val etaSeconds =
                                getOrBuildEtaProjection(
                                    path = path,
                                    sig = sig,
                                    profile = profile,
                                    modelConfig = etaConfig,
                                    cacheGeneration = reloadId,
                                )?.totalSeconds

                            val fileState =
                                GpxFileState(
                                    name =
                                        normalizeUserFacingGpxText(file.nameWithoutExtension)
                                            ?: file.nameWithoutExtension,
                                    path = path,
                                    title = cachedMeta?.title ?: parsed?.title,
                                    distance =
                                        resolveGpxDisplayDistance(
                                            profileDistance = profile.totalDistance,
                                            parsedDistance = parsed?.totalDistance,
                                            activityDistance = activitySummary?.distanceMeters,
                                        ),
                                    elevationGain = activityProfile.totalAscent,
                                    elevationLoss = activityProfile.totalDescent,
                                    estimatedDurationSec = etaSeconds,
                                    isActive = path in activePaths,
                                    isActivity = isActivity,
                                    activityProfile = recordingActivityProfile,
                                    activityDurationSec =
                                        cachedMeta?.activityDurationSec ?: parsed?.activityDurationSec,
                                    activitySummary = activitySummary,
                                )
                            putMetaCache(
                                path = path,
                                meta =
                                    GpxLibrarySummary(
                                        sig = sig,
                                        elevationFilterConfig = filterConfig,
                                        etaModelConfig = etaConfig,
                                        fileState = fileState,
                                        requiresDemRecovery = isActivity && !profile.points.hasElevationData(),
                                    ),
                                cacheGeneration = reloadId,
                            )
                            fileState
                        }
                    },
                )
            }

        if (
            fileStates == null ||
            !reloadCoordinator.isCurrent(requestId) ||
            !isCurrentReloadGeneration(reloadId)
        ) {
            DebugTelemetry.log(
                "GpxViewModel",
                "reload skipped stale generation=$reloadId files=${files.size}",
            )
            return
        }
        _gpxFiles.value = fileStates
        updateActiveGpxDetails(
            activeFiles = fileStates.filter { it.isActive },
            reloadId = reloadId,
        )

        val aTrack = trackInspection.inspectedTrackId
        if (aTrack != null && aTrack !in existingPaths) {
            dismissInspection()
        }
        val elevationTrack = _elevationProfileUiState.value?.trackPath
        if (elevationTrack != null && elevationTrack !in existingPaths) {
            dismissElevationProfile()
        }
        val guidanceTrack = turnByTurnGuidance.session.value?.trackId
        if (guidanceTrack != null && guidanceTrack !in existingPaths) {
            turnByTurnGuidance.clear()
        } else {
            turnByTurnGuidance.followReplacedRoute()
        }
    }

    private suspend fun recoverActivityDemProfileIfNeeded(
        sig: FileSig,
        profile: TrackProfile,
        parsed: ParsedGpxData?,
    ): TrackProfile {
        if (profile.points.hasElevationData()) return profile
        val selectedDemSource = settingsRepository.demSource.first()
        val recoveredPoints =
            profile.points.map { point ->
                val demElevation =
                    routeServices.elevationProvider
                        .resolveElevation(
                            latitude = point.latLong.latitude,
                            longitude = point.latLong.longitude,
                            gpsAltitudeMeters = null,
                            source = SettingsRepository.RECORDING_ELEVATION_SOURCE_DEM,
                            demSource = selectedDemSource,
                        ).elevationMeters
                if (demElevation != null) point.copy(elevation = demElevation) else point
            }
        val recoveredCount = recoveredPoints.count { it.elevation?.isFinite() == true }
        if (recoveredCount == 0) return profile
        DebugTelemetry.log(
            "TraceRecording",
            "event=activity_dem_recovered points=${profile.points.size} recoveredPoints=$recoveredCount " +
                "parsedPoints=${parsed?.points?.size ?: -1} summaryPoints=${parsed?.activitySummary?.pointCount ?: -1} " +
                "summaryDistanceMeters=${parsed?.activitySummary?.distanceMeters?.toInt() ?: -1}",
        )
        return buildProfile(
            sig = sig,
            pts = recoveredPoints,
            elevationFilterConfig = elevationFilterConfig,
        )
    }

    private fun savedActivityProfileContext() =
        SavedActivityProfileContext(
            activityProfile = activeActivityProfile,
            userWeightKg = userWeightKg,
            backpackWeightKg = backpackWeightKg,
            bikeWeightKg = bikeWeightKg,
        )

    fun toggleGpxFile(path: String) {
        viewModelScope.launch {
            val currentFiles = _gpxFiles.value
            val currentActive =
                if (currentFiles.any { it.path == path }) {
                    currentFiles
                        .asSequence()
                        .filter { it.isActive }
                        .map { it.path }
                        .toSet()
                } else {
                    gpxRepository.getActiveGpxFiles().first()
                }
            val newActive =
                if (currentActive.contains(path)) currentActive - path else currentActive + path
            _gpxFiles.value =
                currentFiles.map { file ->
                    if (file.path == path) {
                        file.copy(isActive = path in newActive)
                    } else {
                        file
                    }
                }
            DebugTelemetry.log(
                "GpxViewModel",
                "event=toggle_active_optimistic path=${File(path).name.telemetryToken()} active=${path in newActive}",
            )
            gpxRepository.setActiveGpxFiles(newActive)
        }
    }

    suspend fun resetActiveGpxFilesAndWait() {
        gpxRepository.setActiveGpxFiles(emptySet())
        _gpxFiles.value = _gpxFiles.value.map { file -> file.copy(isActive = false) }
        _activeGpxDetails.value = emptyList()
        DebugTelemetry.log("GpxViewModel", "event=reset_active_files")
    }

    private suspend fun syncLinkedGpxWaypointPoiFolders(activePaths: Set<String>) {
        val previousPaths = lastObservedActiveGpxPaths
        lastObservedActiveGpxPaths = activePaths
        if (previousPaths == null) {
            activePaths.forEach { path -> setLinkedGpxWaypointPoiEnabled(path = path, enabled = true) }
            return
        }
        (previousPaths - activePaths).forEach { path ->
            setLinkedGpxWaypointPoiEnabled(path = path, enabled = false)
        }
        (activePaths - previousPaths).forEach { path ->
            setLinkedGpxWaypointPoiEnabled(path = path, enabled = true)
        }
    }

    private suspend fun setLinkedGpxWaypointPoiEnabled(
        path: String,
        enabled: Boolean,
    ) {
        if (settingsRepository.linkGpxWaypointPoiFolders.first()) {
            val gpxFileName = File(path).name
            val linkedPoiFiles = findLinkedGpxWaypointPoiFiles(gpxFileName)
            if (linkedPoiFiles.isNotEmpty()) {
                val changed = syncLinkedGpxWaypointPoiFiles(linkedPoiFiles, gpxFileName, enabled)
                if (changed) {
                    syncManager.requestPoiSync()
                    DebugTelemetry.log(
                        "GpxViewModel",
                        "event=linked_waypoints_sync file=${gpxFileName.telemetryToken()} " +
                            "active=$enabled folders=${linkedPoiFiles.size}",
                    )
                }
            }
        }
    }

    private suspend fun findLinkedGpxWaypointPoiFiles(gpxFileName: String): List<File> =
        runCatching { poiRepository.findGpxWaypointPoiFiles(gpxFileName) }
            .getOrElse { error ->
                DebugTelemetry.log(
                    "GpxViewModel",
                    "event=linked_waypoints_sync_failed file=${gpxFileName.telemetryToken()} " +
                        "reason=${error.javaClass.simpleName}",
                )
                emptyList()
            }

    private suspend fun syncLinkedGpxWaypointPoiFiles(
        linkedPoiFiles: List<File>,
        gpxFileName: String,
        enabled: Boolean,
    ): Boolean {
        var changed = false
        linkedPoiFiles.forEach { poiFile ->
            runCatching {
                val categories = poiRepository.readCategories(poiFile.absolutePath)
                poiRepository.setFileEnabled(poiFile.absolutePath, enabled)
                poiRepository.setEnabledCategories(
                    path = poiFile.absolutePath,
                    enabledCategoryIds = if (enabled) categories.map { it.id }.toSet() else emptySet(),
                )
                changed = true
            }.onFailure { error ->
                DebugTelemetry.log(
                    "GpxViewModel",
                    "event=linked_waypoints_sync_failed file=${gpxFileName.telemetryToken()} " +
                        "poi=${poiFile.name.telemetryToken()} reason=${error.javaClass.simpleName}",
                )
            }
        }
        return changed
    }

    fun startTurnByTurnGuidance(
        path: String,
        onComplete: (Result<GpxGuidanceStartResult>) -> Unit,
    ) = turnByTurnGuidance.start(path, onComplete)

    fun stopTurnByTurnGuidance() = turnByTurnGuidance.stop()

    fun pauseTurnByTurnGuidance() = turnByTurnGuidance.setPaused(true)

    fun resumeTurnByTurnGuidance() = turnByTurnGuidance.setPaused(false)

    fun buildTurnByTurnGuideBackRoute(
        origin: LatLong,
        destination: LatLong,
        onComplete: (Result<List<LatLong>>) -> Unit,
    ) {
        viewModelScope.launch {
            val result =
                withContext(Dispatchers.IO) {
                    runCatching {
                        routeServices.planner
                            .createRoute(
                                RoutePlannerRequest(
                                    origin = origin,
                                    destination = destination,
                                ),
                            ).points
                            .map { it.latLong }
                            .also { points ->
                                require(
                                    points.size >= 2,
                                ) { resources.getString(R.string.gpx_brouter_did_not_return_a_guide_back_route) }
                            }
                    }
                }
            onComplete(result)
        }
    }

    fun markTurnByTurnStartReached() = turnByTurnGuidance.markStartReached()

    fun reverseTurnByTurnGuidance() = turnByTurnGuidance.reverse()

    fun deleteGpxFile(path: String) {
        viewModelScope.launch {
            gpxRepository.deleteGpxFile(path)
            removeCachedGpx(path)
            if (turnByTurnGuidance.session.value?.trackId == path) stopTurnByTurnGuidance()
            if (trackInspection.inspectedTrackId == path) dismissInspection()
            if (_elevationProfileUiState.value?.trackPath == path) dismissElevationProfile()
            reloadGpxFilesAndWait()
        }
    }

    fun renameGpxFile(
        filePath: String,
        newName: String,
        onComplete: (Result<Unit>) -> Unit,
    ) {
        viewModelScope.launch {
            val result =
                withContext(Dispatchers.IO) {
                    runCatching {
                        routeToolOperations.renameGpxFileOnDisk(
                            filePath = filePath,
                            newName = newName,
                        )
                    }
                }
            result.getOrNull()?.let { savedFile ->
                val renamedWaypointFolders =
                    poiRepository.updateLinkedGpxWaypointFileName(
                        previousGpxFileName = File(filePath).name,
                        newGpxFileName = savedFile.name,
                    )
                if (renamedWaypointFolders > 0) {
                    syncManager.requestPoiSync()
                    val activePaths = gpxRepository.getActiveGpxFiles().first()
                    setLinkedGpxWaypointPoiEnabled(
                        path = savedFile.absolutePath,
                        enabled = savedFile.absolutePath in activePaths,
                    )
                }
                removeCachedGpx(filePath)
                if (turnByTurnGuidance.session.value?.trackId == filePath) stopTurnByTurnGuidance()
                if (trackInspection.inspectedTrackId == filePath) dismissInspection()
                if (_elevationProfileUiState.value?.trackPath == filePath) dismissElevationProfile()
                reloadGpxFilesAndWait()
            }
            onComplete(result.map { })
        }
    }

    fun sendGpxToPhone(path: String) {
        val fileState = _gpxFiles.value.firstOrNull { it.path == path }
        val displayName = fileState?.displayTitle ?: File(path).nameWithoutExtension
        viewModelScope.launch {
            _exportUiState.value =
                GpxExportUiState(
                    filePath = path,
                    isSending = true,
                    message = resources.getString(R.string.gpx_sending, displayName.take(18)),
                )
            val result =
                withContext(Dispatchers.IO) {
                    gpxExportRepository.sendGpxToPhone(
                        file = File(path),
                        displayName = displayName,
                    )
                }
            _exportUiState.value =
                result.fold(
                    onSuccess = {
                        GpxExportUiState(
                            filePath = path,
                            message = resources.getString(R.string.gpx_sent_to_phone),
                        )
                    },
                    onFailure = { error ->
                        GpxExportUiState(
                            filePath = path,
                            message =
                                error
                                    .routeToolFailureMessage(resources)
                                    ?.takeIf { it.isNotBlank() }
                                    ?: resources.getString(R.string.gpx_send_failed),
                        )
                    },
                )
            delay(3_000L)
            if (_exportUiState.value.filePath == path && !_exportUiState.value.isSending) {
                _exportUiState.value = GpxExportUiState()
            }
        }
    }

    fun sendGpxFilesToPhone(paths: List<String>) {
        val uniquePaths = paths.distinct().filter { path -> _gpxFiles.value.any { it.path == path } }
        if (uniquePaths.isEmpty()) return
        viewModelScope.launch {
            var sentCount = 0
            var failedCount = 0
            uniquePaths.forEachIndexed { index, path ->
                val fileState = _gpxFiles.value.firstOrNull { it.path == path }
                val displayName = fileState?.displayTitle ?: File(path).nameWithoutExtension
                _exportUiState.value =
                    GpxExportUiState(
                        filePath = path,
                        isSending = true,
                        message = resources.getString(R.string.gpx_sending_2, index + 1, uniquePaths.size),
                    )
                val result =
                    withContext(Dispatchers.IO) {
                        gpxExportRepository.sendGpxToPhone(
                            file = File(path),
                            displayName = displayName,
                        )
                    }
                result.fold(
                    onSuccess = {
                        sentCount += 1
                        _exportUiState.value =
                            GpxExportUiState(
                                filePath = path,
                                message = resources.getString(R.string.gpx_sent, index + 1, uniquePaths.size),
                            )
                    },
                    onFailure = { error ->
                        failedCount += 1
                        _exportUiState.value =
                            GpxExportUiState(
                                filePath = path,
                                message =
                                    error
                                        .routeToolFailureMessage(resources)
                                        ?.takeIf { it.isNotBlank() }
                                        ?: resources.getString(R.string.gpx_send_failed),
                            )
                    },
                )
                delay(500L)
            }

            _exportUiState.value =
                GpxExportUiState(
                    filePath = uniquePaths.last(),
                    message = batchSendSummary(sentCount = sentCount, failedCount = failedCount, resources = resources),
                )
            delay(3_000L)
            if (!_exportUiState.value.isSending) {
                _exportUiState.value = GpxExportUiState()
            }
        }
    }

    internal suspend fun loadActivityElevationProfile(path: String): ActivityElevationProfile? =
        withContext(Dispatchers.IO) {
            val file = File(path)
            if (!file.isFile) return@withContext null
            buildActivityElevationProfile(getOrBuildProfile(path = path, file = file, sig = sigOf(file)))
        }

    fun showElevationProfile(path: String) {
        if (_elevationProfileUiState.value?.trackPath != path) {
            elevationProfileLocationJob?.cancel()
            _elevationProfileLocationMarker.value = null
        }
        viewModelScope.launch {
            val uiState =
                withContext(Dispatchers.IO) {
                    val file = File(path)
                    if (!file.exists()) return@withContext null

                    val profile = getOrBuildProfile(path = path, file = file, sig = sigOf(file))
                    val totalDistance = profile.totalDistance
                    val totalAscent = profile.totalAscent
                    val totalDescent = profile.totalDescent
                    val etaProjection = getOrBuildEtaProjection(path = path, sig = profile.sig, profile = profile)
                    val totalDurationSec = etaProjection?.totalSeconds
                    val rawSamples = buildElevationProfileSamples(profile = profile, etaProjection = etaProjection)
                    val samples = downsampleElevationSamples(rawSamples, maxSamples = 120)
                    val trackTitle =
                        _gpxFiles.value.firstOrNull { it.path == path }?.displayTitle
                            ?: file.nameWithoutExtension

                    GpxElevationProfileUiState(
                        trackPath = path,
                        trackTitle = trackTitle,
                        totalDistance = totalDistance,
                        totalAscent = totalAscent,
                        totalDescent = totalDescent,
                        totalDurationSec = totalDurationSec,
                        samples = samples,
                        minElevation = samples.minOfOrNull { it.elevation },
                        maxElevation = samples.maxOfOrNull { it.elevation },
                    )
                }
            _elevationProfileUiState.value = uiState
        }
    }

    fun dismissElevationProfile() {
        elevationProfileLocationJob?.cancel()
        _elevationProfileLocationMarker.value = null
        _elevationProfileUiState.value = null
    }

    fun updateElevationProfileLocation(
        location: Location?,
        hasFreshFix: Boolean,
    ) {
        val trackPath = _elevationProfileUiState.value?.trackPath
        elevationProfileLocationJob?.cancel()
        val usableLocation =
            location?.takeIf { candidate ->
                hasFreshFix && LocationFixPolicy.hasValidCoordinates(candidate)
            }
        if (trackPath == null || usableLocation == null) {
            _elevationProfileLocationMarker.value = null
            return
        }

        val currentLocation = LatLong(usableLocation.latitude, usableLocation.longitude)
        val accuracyMeters = usableLocation.accuracy
        elevationProfileLocationJob =
            viewModelScope.launch {
                val marker =
                    withContext(Dispatchers.IO) {
                        val file = File(trackPath)
                        if (!file.exists()) {
                            null
                        } else {
                            elevationProfileLocationMarker(
                                profile =
                                    getOrBuildProfile(
                                        path = trackPath,
                                        file = file,
                                        sig = sigOf(file),
                                    ),
                                currentLocation = currentLocation,
                                accuracyMeters = accuracyMeters,
                            )
                        }
                    }
                if (_elevationProfileUiState.value?.trackPath == trackPath) {
                    _elevationProfileLocationMarker.value = marker
                }
            }
    }

    private suspend fun updateActiveGpxDetails(
        activeFiles: List<GpxFileState>,
        reloadId: Long,
    ) {
        val details =
            withContext(Dispatchers.IO) {
                activeFiles.mapNotNull { fileState ->
                    val file = File(fileState.path)
                    if (!file.exists()) return@mapNotNull null

                    val path = file.absolutePath
                    val profile =
                        runCatching {
                            getOrBuildProfile(
                                path = path,
                                file = file,
                                sig = sigOf(file),
                                cacheGeneration = reloadId,
                            )
                        }.onFailure { error -> logGpxFileFailure("map", error) }
                            .getOrNull() ?: return@mapNotNull null

                    val start = profile.points.firstOrNull()?.latLong
                    val end = profile.points.lastOrNull()?.latLong

                    GpxTrackDetails(
                        id = path,
                        points = profile.points.map { it.latLong },
                        trackPoints = profile.points,
                        title = fileState.displayTitle,
                        distance = profile.totalDistance,
                        elevationGain = profile.totalAscent,
                        startPoint = start,
                        endPoint = end,
                        isActivity = fileState.isActivity,
                    )
                }
            }

        if (!isCurrentReloadGeneration(reloadId)) {
            DebugTelemetry.log(
                "GpxViewModel",
                "active details skipped stale generation=$reloadId activeFiles=${activeFiles.size}",
            )
            return
        }
        _activeGpxDetails.value = details
    }

    private fun getOrBuildProfile(
        path: String,
        file: File,
        sig: FileSig,
        cacheGeneration: Long? = null,
    ): TrackProfile {
        val filterConfig = elevationFilterConfig
        val cached =
            cachedProfile(
                path = path,
                sig = sig,
                elevationConfig = filterConfig,
            )
        if (
            cached != null
        ) {
            return cached
        }

        return buildProfile(
            sig = sig,
            pts = parseGpxPoints(file),
            elevationFilterConfig = filterConfig,
        ).also { profile ->
            if (cacheGeneration == null || isCurrentReloadGeneration(cacheGeneration)) {
                putProfileCache(path, profile)
            }
        }
    }

    private fun getOrBuildEtaProjection(
        path: String,
        sig: FileSig,
        profile: TrackProfile,
        modelConfig: GpxEtaModelConfig = etaModelConfig,
        cacheGeneration: Long? = null,
    ): GpxEtaProjection? {
        val cached =
            cachedEta(
                path = path,
                sig = sig,
                modelConfig = modelConfig,
            )
        if (cached != null) {
            return cached.projection
        }

        val projection = buildEtaProjection(profile, modelConfig)
        if (cacheGeneration == null || isCurrentReloadGeneration(cacheGeneration)) {
            putEtaCache(
                path = path,
                sig = sig,
                modelConfig = modelConfig,
                projection = projection,
            )
        }
        return projection
    }

    private suspend fun refreshOpenEtaUi() {
        trackInspection.refreshOpenPopup()

        val openProfilePath = _elevationProfileUiState.value?.trackPath
        if (openProfilePath != null) {
            showElevationProfile(openProfilePath)
        }
    }

    suspend fun inspectMapLongPress(press: LatLong): Boolean = trackInspection.inspectMapLongPress(press)

    fun startSelectingB() = trackInspection.startSelectingB()

    fun cancelSelectingB() = trackInspection.cancelSelectingB()

    fun dismissInspection() = trackInspection.dismiss()

    internal fun applyRouteToolModification(
        session: RouteToolSession,
        onProgress: (String) -> Unit = {},
        onComplete: (Result<RouteToolSaveResult>) -> Unit,
    ) {
        if (session.options.toolKind != RouteToolKind.MODIFY) {
            onComplete(
                Result.failure(
                    IllegalArgumentException(
                        resources.getString(R.string.gpx_only_gpx_modify_actions_are_supported_here),
                    ),
                ),
            )
            return
        }

        viewModelScope.launch {
            val result =
                withContext(Dispatchers.IO) {
                    runCatching { routeToolOperations.applyModification(session, onProgress) }
                }
            if (result.isSuccess) {
                removeCachedGpx(result.getOrThrow().filePath)
                dismissInspection()
                reloadGpxFilesAndWait()
                onComplete(result)
            } else {
                onComplete(result)
            }
        }
    }

    internal fun previewRouteToolModification(
        session: RouteToolSession,
        onComplete: (Result<RouteToolModifyPreview>) -> Unit,
    ) {
        if (session.options.toolKind != RouteToolKind.MODIFY) {
            onComplete(
                Result.failure(
                    IllegalArgumentException(
                        resources.getString(R.string.gpx_only_gpx_modify_actions_are_supported_here),
                    ),
                ),
            )
            return
        }

        viewModelScope.launch {
            val result =
                withContext(Dispatchers.IO) {
                    runCatching { routeToolOperations.previewModification(session) }
                }
            onComplete(result)
        }
    }

    internal fun previewRouteToolCreation(
        session: RouteToolSession,
        currentLocation: LatLong?,
        onComplete: (Result<RouteToolCreatePreview>) -> Unit,
    ) {
        if (session.options.toolKind != RouteToolKind.CREATE) {
            onComplete(
                Result.failure(
                    IllegalArgumentException(
                        resources.getString(R.string.gpx_only_gpx_create_actions_are_supported_here),
                    ),
                ),
            )
            return
        }

        viewModelScope.launch {
            val result =
                withContext(Dispatchers.IO) {
                    runCatching { routeToolOperations.previewCreation(session, currentLocation) }
                }
            onComplete(result)
        }
    }

    internal fun applyRouteToolCreation(
        session: RouteToolSession,
        currentLocation: LatLong?,
        preview: RouteToolCreatePreview? = null,
        onProgress: (String) -> Unit = {},
        onComplete: (Result<RouteToolSaveResult>) -> Unit,
    ) {
        if (session.options.toolKind != RouteToolKind.CREATE) {
            onComplete(
                Result.failure(
                    IllegalArgumentException(
                        resources.getString(R.string.gpx_only_gpx_create_actions_are_supported_here),
                    ),
                ),
            )
            return
        }

        viewModelScope.launch {
            val result =
                withContext(Dispatchers.IO) {
                    runCatching {
                        routeToolOperations.applyCreation(
                            session = session,
                            currentLocation = currentLocation,
                            preview = preview,
                            onProgress = onProgress,
                        )
                    }
                }
            if (result.isSuccess) {
                removeCachedGpx(result.getOrThrow().filePath)
                dismissInspection()
                onComplete(result)
                requestGpxReload()
            } else {
                onComplete(result)
            }
        }
    }

    internal fun renameRouteToolResult(
        filePath: String,
        newName: String,
        onComplete: (Result<RouteToolSaveResult>) -> Unit,
    ) {
        viewModelScope.launch {
            val result =
                withContext(Dispatchers.IO) {
                    runCatching { routeToolOperations.renameSavedRoute(filePath, newName) }
                }
            if (result.isSuccess) {
                removeCachedGpx(filePath)
                if (trackInspection.inspectedTrackId == filePath) dismissInspection()
                if (_elevationProfileUiState.value?.trackPath == filePath) dismissElevationProfile()
                reloadGpxFilesAndWait()
            }
            onComplete(result)
        }
    }
}

private fun batchSendSummary(
    sentCount: Int,
    failedCount: Int,
    resources: Resources,
): String =
    when {
        failedCount == 0 -> {
            resources.getQuantityString(R.plurals.gpx_sent_gpx_2, sentCount, sentCount)
        }
        sentCount == 0 -> resources.getString(R.string.gpx_send_failed)
        else ->
            resources.getString(
                R.string.gpx_sent_failed,
                resources.getQuantityString(R.plurals.gpx_sent_count, sentCount, sentCount),
                resources.getQuantityString(R.plurals.gpx_failed_count, failedCount, failedCount),
            )
    }
