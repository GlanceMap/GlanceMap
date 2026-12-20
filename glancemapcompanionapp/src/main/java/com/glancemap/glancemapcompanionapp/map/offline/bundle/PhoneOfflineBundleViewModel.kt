package com.glancemap.glancemapcompanionapp.map.offline.bundle

import android.app.Application
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.glancemap.glancemapcompanionapp.library.PhoneOfflineDataCheckCache
import com.glancemap.glancemapcompanionapp.map.PhoneMapDataRequest
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMap
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMapStore
import com.glancemap.glancemapcompanionapp.map.phoneMapDataSelection
import com.glancemap.glancemapcompanionapp.map.storage.PhoneOfflineStorage
import com.glancemap.trailcore.oam.OamDownloadCatalog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal sealed interface PhoneOfflineBundleDownloadState {
    data object Idle : PhoneOfflineBundleDownloadState

    data class Downloading(
        val areaId: String,
        val progress: PhoneOfflineBundleProgress,
    ) : PhoneOfflineBundleDownloadState

    data class Paused(
        val areaId: String,
        val progress: PhoneOfflineBundleProgress,
    ) : PhoneOfflineBundleDownloadState

    data class Stopped(
        val areaId: String,
        val progress: PhoneOfflineBundleProgress,
    ) : PhoneOfflineBundleDownloadState

    data class Completed(
        val bundle: PhoneInstalledBundle,
        /** False when the run found everything already on the phone and changed no file. */
        val filesChanged: Boolean = true,
    ) : PhoneOfflineBundleDownloadState

    data class Failed(
        val reason: PhoneOfflineBundleFailure,
        val areaId: String? = null,
        val context: PhoneOfflineBundleFailureContext? = null,
    ) : PhoneOfflineBundleDownloadState

    data object Cancelled : PhoneOfflineBundleDownloadState
}

internal data class PhoneOfflineBundleUiState(
    val installedBundles: List<PhoneInstalledBundle> = emptyList(),
    val installedAreaIds: Set<String> = emptySet(),
    val statusByAreaId: Map<String, PhoneOfflineBundleHealth> = emptyMap(),
    val download: PhoneOfflineBundleDownloadState = PhoneOfflineBundleDownloadState.Idle,
    val pausedSelection: PhoneOfflineBundleSelection? = null,
    val isCheckingUpdates: Boolean = false,
    val updateChecks: List<PhoneOfflineBundleUpdateCheck> = emptyList(),
    val selectedRefreshAreaIds: Set<String> = emptySet(),
    /** A bundle this screen saw downloading and then finish, until the screen has said so. */
    val finishedInBackground: PhoneOfflineBundleDownloadState.Completed? = null,
)

/** Keeps the temporary bundle dialog independent of the companion map renderer and storage UI. */
@Suppress("TooManyFunctions") // Splitting this type is a separate refactor; lint cleanup keeps it intact.
internal class PhoneOfflineBundleViewModel(
    deps: PhoneOfflineBundleDependencies,
) : ViewModel() {
    private val installed = deps.installed
    private val checkBundleUpdates = deps.checkUpdates
    private val downloadClient = deps.downloads
    private val downloadState = deps.downloadState
    private val io = deps.io
    private val _uiState = MutableStateFlow(PhoneOfflineBundleUiState())
    val uiState: StateFlow<PhoneOfflineBundleUiState> = _uiState.asStateFlow()

    init {
        downloadState
            .onEach(::handleDownloadState)
            .launchIn(viewModelScope)
        refreshInstalledBundles()
        downloadClient.resumeIfNeeded()
    }

    fun start(selection: PhoneOfflineBundleSelection) {
        val area = OamDownloadCatalog.areas.firstOrNull { it.id == selection.area.id } ?: return
        downloadClient.start(selection.copy(area = area))
    }

    fun startForMap(
        map: PhoneOfflineMap,
        request: PhoneMapDataRequest,
        source: PhoneOfflineDemSource,
    ): Boolean {
        if ((!request.includeElevation && !request.includeRouting) || downloadClient.hasSavedOperation()) return false
        val existing = installed.list().firstOrNull { it.mapFileName == map.displayName }
        val selection =
            phoneMapDataSelection(map, existing, request.includeElevation, request.includeRouting, source)
        downloadClient.start(
            listOf(selection),
            listOf(
                PhoneOfflineBundleRefreshForces(
                    forceDemTileIds = request.forceDemTileIds,
                    forceRoutingFileNames = request.forceRoutingFileNames,
                    retryUnavailable = request.retryUnavailable,
                ),
            ),
        )
        return true
    }

    fun pause() = downloadClient.pause()

    fun stop() = downloadClient.stop()

    fun cancel() = downloadClient.cancel()

    fun resume() = downloadClient.resume()

    fun updatePausedSelection(selection: PhoneOfflineBundleSelection) {
        downloadClient.updatePausedSelection(selection)?.let { updated ->
            _uiState.update { it.copy(pausedSelection = updated) }
        }
    }

    fun refreshInstalledBundles() {
        viewModelScope.launch {
            val statuses =
                withContext(io) {
                    bundleStatuses()
                }
            _uiState.value =
                _uiState.value.copy(
                    installedBundles = installed.list(),
                    installedAreaIds = statuses.completeAreaIds(),
                    statusByAreaId = statuses,
                )
        }
    }

    fun checkForUpdates() {
        if (isDownloadActive() || _uiState.value.isCheckingUpdates) return
        viewModelScope.launch {
            val bundles =
                withContext(io) {
                    installed.list()
                }
            _uiState.update {
                it.copy(
                    isCheckingUpdates = true,
                    updateChecks = emptyList(),
                    selectedRefreshAreaIds = emptySet(),
                )
            }
            val checks =
                bundles.map { bundle ->
                    runCatching { checkBundleUpdates(bundle) }
                        .onFailure { if (it is CancellationException) throw it }
                        .getOrElse {
                            PhoneOfflineBundleUpdateCheck(
                                bundle = bundle,
                                status = PhoneOfflineBundleUpdateStatus.UNKNOWN,
                                checkedFileCount = 0,
                                unknownFileNames = listOf(it.message ?: "Update check failed"),
                            )
                        }
                }
            _uiState.update {
                val selectedRefreshAreaIds =
                    checks
                        .filter { check ->
                            check.status == PhoneOfflineBundleUpdateStatus.UPDATE_AVAILABLE ||
                                check.status == PhoneOfflineBundleUpdateStatus.REPAIR_NEEDED ||
                                check.status == PhoneOfflineBundleUpdateStatus.UNKNOWN
                        }.map { check -> check.bundle.areaId }
                        .toSet()
                it.copy(
                    isCheckingUpdates = false,
                    updateChecks = checks,
                    selectedRefreshAreaIds = selectedRefreshAreaIds,
                )
            }
        }
    }

    fun toggleRefreshSelection(areaId: String) {
        if (isDownloadActive() || _uiState.value.isCheckingUpdates) return
        _uiState.update { state ->
            val selected = state.selectedRefreshAreaIds
            state.copy(
                selectedRefreshAreaIds =
                    if (areaId in selected) selected - areaId else selected + areaId,
            )
        }
    }

    fun clearRefreshSelection() {
        _uiState.update { it.copy(selectedRefreshAreaIds = emptySet()) }
    }

    fun clearUpdateChecks() {
        _uiState.update { it.copy(updateChecks = emptyList(), selectedRefreshAreaIds = emptySet()) }
    }

    fun refreshSelected() {
        if (isDownloadActive() || _uiState.value.isCheckingUpdates) return
        val state = _uiState.value
        val checks = state.updateChecks.filter { it.bundle.areaId in state.selectedRefreshAreaIds }
        if (checks.isEmpty()) return
        val requests =
            checks.mapNotNull { check ->
                OamDownloadCatalog.areas
                    .firstOrNull { area -> area.id == check.bundle.areaId }
                    ?.let { area ->
                        check.bundle.toSelection(area) to check.refreshForces(area)
                    }
            }
        if (requests.isNotEmpty()) {
            downloadClient.start(
                selections = requests.map { request -> request.first },
                refreshForces = requests.map { request -> request.second },
            )
        }
    }

    override fun onCleared() {
        super.onCleared()
    }

    companion object {
        val Factory =
            viewModelFactory {
                initializer {
                    PhoneOfflineBundleViewModel(phoneOfflineBundleDependencies(checkNotNull(this[APPLICATION_KEY])))
                }
            }
    }

    private fun isDownloadActive(): Boolean =
        downloadState.value is
            PhoneOfflineBundleDownloadState.Downloading

    fun consumeFinishedInBackground() {
        _uiState.update { it.copy(finishedInBackground = null) }
    }

    private fun handleDownloadState(state: PhoneOfflineBundleDownloadState) {
        _uiState.update { current ->
            current.copy(
                download = state,
                finishedInBackground =
                    phoneOfflineBundleFinished(current.download, state) ?: current.finishedInBackground,
                pausedSelection =
                    if (state is PhoneOfflineBundleDownloadState.Paused) {
                        downloadClient.pausedSelection()
                    } else {
                        null
                    },
                updateChecks =
                    if (state is PhoneOfflineBundleDownloadState.Completed) emptyList() else current.updateChecks,
                selectedRefreshAreaIds =
                    if (state is PhoneOfflineBundleDownloadState.Completed) {
                        emptySet()
                    } else {
                        current.selectedRefreshAreaIds
                    },
            )
        }
        if (state !is PhoneOfflineBundleDownloadState.Downloading) {
            refreshInstalledBundles()
        }
    }

    private fun bundleStatuses(): Map<String, PhoneOfflineBundleHealth> {
        val statuses =
            installed
                .list()
                .associate { bundle -> bundle.areaId to installed.health(bundle) }
        return installed.recoveries().fold(statuses) { result, recovery ->
            if (recovery.areaId in result) {
                result
            } else {
                result +
                    (
                        recovery.areaId to
                            PhoneOfflineBundleHealth(
                                status = PhoneOfflineBundleStatus.RECOVERY_NEEDED,
                                missingFileNames =
                                    (recovery.routingFileNames + recovery.demTileIds).filterNot { fileName ->
                                        fileName in recovery.unavailableRoutingFileNames ||
                                            fileName in recovery.unavailableDemTileIds
                                    },
                                unavailableFileNames =
                                    recovery.unavailableRoutingFileNames + recovery.unavailableDemTileIds,
                                hasRecovery = true,
                            )
                    )
            }
        }
    }
}

/** What [PhoneOfflineBundleViewModel] reads or starts outside itself; tests pass in-memory stand-ins. */
internal class PhoneOfflineBundleDependencies(
    val installed: PhoneOfflineBundleInstalled,
    val downloads: PhoneOfflineBundleDownloads,
    val checkUpdates: suspend (PhoneInstalledBundle) -> PhoneOfflineBundleUpdateCheck,
    val downloadState: StateFlow<PhoneOfflineBundleDownloadState> = PhoneOfflineBundleDownloadRuntime.state,
    val io: CoroutineDispatcher = Dispatchers.IO,
)

/** The installed bundles, the interrupted ones waiting for recovery, and how complete each bundle is. */
internal class PhoneOfflineBundleInstalled(
    val list: () -> List<PhoneInstalledBundle>,
    val recoveries: () -> List<PhoneOfflineBundleRecovery>,
    val health: (PhoneInstalledBundle) -> PhoneOfflineBundleHealth,
)

internal fun phoneOfflineBundleDependencies(application: Application): PhoneOfflineBundleDependencies {
    val bundleStore = PhoneOfflineBundleStore(application)
    val mapStore = PhoneOfflineMapStore(application)
    val downloader = PhoneOfflineBundleDownloader(application, bundleStore = bundleStore)
    val checks = PhoneOfflineDataCheckCache.shared(application)
    val storage = PhoneOfflineStorage(application)
    return PhoneOfflineBundleDependencies(
        installed =
            PhoneOfflineBundleInstalled(
                list = bundleStore::list,
                recoveries = bundleStore::recoveries,
                health = { bundle ->
                    phoneOfflineBundleHealth(
                        context = application,
                        mapStore = mapStore,
                        bundle = bundle,
                        recovery = bundleStore.findRecovery(bundle.areaId),
                        verifiedOfflineFiles = phoneOfflineBundleCachedDemChecks(storage, checks, bundle),
                    )
                },
            ),
        downloads = PhoneOfflineBundleDownloadClient(application),
        checkUpdates = { bundle ->
            downloader.checkBundleUpdates(bundle).withOsmPoiRefresh(System.currentTimeMillis())
        },
    )
}

internal fun PhoneOfflineBundleDownloadState.canCancelSavedOperation(): Boolean =
    this is PhoneOfflineBundleDownloadState.Paused ||
        this is PhoneOfflineBundleDownloadState.Stopped ||
        this is PhoneOfflineBundleDownloadState.Failed

private fun PhoneInstalledBundle.toSelection(
    area: com.glancemap.trailcore.oam.OamDownloadArea,
): PhoneOfflineBundleSelection =
    PhoneOfflineBundleSelection(
        area = area,
        includeMap = mapFileName.isNotBlank(),
        includePoi = poiFileName.isNotBlank(),
        includeRouting = routingFileNames.isNotEmpty(),
        includeDem = demTileIds.isNotEmpty(),
        demSource = demSource,
        includeRefugesInfo = refugesInfoFileName != null,
        poiSource = poiSource,
    )

/** The check cache's results for a bundle's elevation tiles, so refreshing statuses does not decompress them again. */
private fun phoneOfflineBundleCachedDemChecks(
    storage: PhoneOfflineStorage,
    checks: PhoneOfflineDataCheckCache,
    bundle: PhoneInstalledBundle,
): Map<String, Boolean> =
    bundle.downloadedDemTileIds
        .map { tileId -> phoneOfflineDemFile(storage.elevationDirectory(), bundle.demSource, tileId) }
        .filter(java.io.File::isFile)
        .associate { file -> file.absolutePath to checks.isUsable(file) { isUsablePhoneDemFile(it) } }

private fun Map<String, PhoneOfflineBundleHealth>.completeAreaIds(): Set<String> {
    val complete = filterValues { health -> health.isComplete }
    return complete.keys
}
