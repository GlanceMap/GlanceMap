package com.glancemap.glancemapcompanionapp.transfer

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.net.Uri
import android.os.IBinder
import android.util.Log
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.brouter.RoutingDownloadController
import com.glancemap.glancemapcompanionapp.brouter.RoutingDownloadRequest
import com.glancemap.glancemapcompanionapp.diagnostics.CompanionDiagnosticsEmailComposer
import com.glancemap.glancemapcompanionapp.diagnostics.PhoneDebugCapture
import com.glancemap.glancemapcompanionapp.diagnostics.PhoneDebugCaptureSlot
import com.glancemap.glancemapcompanionapp.diagnostics.PhoneDebugCaptureState
import com.glancemap.glancemapcompanionapp.diagnostics.PhoneTransferDiagnostics
import com.glancemap.glancemapcompanionapp.livehike.CompanionLiveHikeSyncPreferences
import com.glancemap.glancemapcompanionapp.livehike.PhoneActiveHikeSnapshot
import com.glancemap.glancemapcompanionapp.livehike.PhoneEndedRecording
import com.glancemap.glancemapcompanionapp.refuges.PoiBboxImportRequest
import com.glancemap.glancemapcompanionapp.refuges.PoiImportController
import com.glancemap.glancemapcompanionapp.refuges.RefugesGeoJsonPoiImporter
import com.glancemap.glancemapcompanionapp.refuges.RefugesImportRequest
import com.glancemap.glancemapcompanionapp.refuges.RefugesRegionPreset
import com.glancemap.glancemapcompanionapp.refuges.RefugesRegionPresetMode
import com.glancemap.glancemapcompanionapp.refuges.RefugesRegionPresetRepository
import com.glancemap.glancemapcompanionapp.refuges.defaultOsmPoiCategoryIds
import com.glancemap.glancemapcompanionapp.transfer.TransferSelectionController
import com.glancemap.glancemapcompanionapp.transfer.WatchInstalledMapsController
import com.glancemap.glancemapcompanionapp.transfer.service.FileTransferService
import com.glancemap.glancemapcompanionapp.transfer.watchMapsResetFor
import com.glancemap.shared.transfer.LiveHikeSyncSettingsCodec
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.lang.ref.WeakReference
import java.util.ArrayList

enum class PoiImportSource {
    REFUGES,
    OSM,
    OPEN_BETA,
}

data class PoiImportProgressState(
    val isRunning: Boolean = false,
    val progressPercent: Int = 0,
    val status: String = "",
    val completed: Boolean = false,
    val success: Boolean = false,
    val message: String = "",
)

data class RoutingDownloadProgressState(
    val isRunning: Boolean = false,
    val progressPercent: Int = 0,
    val status: String = "",
    val detail: String = "",
    val completed: Boolean = false,
    val success: Boolean = false,
    val message: String = "",
)

data class GeneratedPhoneFile(
    val uri: Uri,
    val fileName: String,
)

class FileTransferViewModel : ViewModel() {
    private var serviceRef: WeakReference<FileTransferService>? = null
    var isBound = false
        private set
    private var isBinding = false
    private var acceptsServiceConnection = false

    private val _uiState = MutableStateFlow(FileTransferUiState())
    val uiState: StateFlow<FileTransferUiState> = _uiState.asStateFlow()

    private val _activeHikeSnapshot = MutableStateFlow<PhoneActiveHikeSnapshot?>(null)
    val activeHikeSnapshot: StateFlow<PhoneActiveHikeSnapshot?> = _activeHikeSnapshot.asStateFlow()
    private val _endedRecording = MutableStateFlow<PhoneEndedRecording?>(null)
    val endedRecording: StateFlow<PhoneEndedRecording?> = _endedRecording.asStateFlow()

    private val _liveHikeSyncEnabled = MutableStateFlow(LiveHikeSyncSettingsCodec.DEFAULT_ENABLED)
    val liveHikeSyncEnabled: StateFlow<Boolean> = _liveHikeSyncEnabled.asStateFlow()

    private val selection =
        TransferSelectionController(
            scope = viewModelScope,
            service = { serviceRef?.get() },
            isBound = { isBound },
            transferState = { _uiState.value },
            refugesImporter = { context -> poiImport.importers.refuges(context) },
        )
    private val poiImport =
        PoiImportController(
            scope = viewModelScope,
            transferState = { _uiState.value },
            selectFiles = ::loadFilesFromUris,
        )
    private val routingDownload =
        RoutingDownloadController(
            scope = viewModelScope,
            transferState = { _uiState.value },
            selectFiles = ::loadFilesFromUris,
        )

    val isImportingRefuges: StateFlow<Boolean> = poiImport.isImporting
    val poiImportProgress: StateFlow<PoiImportProgressState> = poiImport.progress
    val lastRefugesRequest: StateFlow<RefugesImportRequest?> = poiImport.lastRequest

    val isDownloadingRouting: StateFlow<Boolean> = routingDownload.isDownloading
    val routingDownloadProgress: StateFlow<RoutingDownloadProgressState> = routingDownload.progress
    val lastRoutingRequest: StateFlow<RoutingDownloadRequest?> = routingDownload.lastRequest

    private val _refugesRegionPresets =
        MutableStateFlow(RefugesRegionPresetRepository.defaultPresets())
    val refugesRegionPresets: StateFlow<List<RefugesRegionPreset>> = _refugesRegionPresets.asStateFlow()
    private val _useDetailedRefugesRegionPresets = MutableStateFlow(false)
    val useDetailedRefugesRegionPresets: StateFlow<Boolean> =
        _useDetailedRefugesRegionPresets.asStateFlow()

    private val watchMaps = WatchInstalledMapsController(viewModelScope)
    val watchInstalledMaps: StateFlow<List<WatchInstalledMap>> = watchMaps.maps
    val watchInstalledCoverageAreas: StateFlow<List<WatchInstalledCoverageArea>> = watchMaps.coverageAreas
    val isLoadingWatchInstalledMaps: StateFlow<Boolean> = watchMaps.isLoading
    val watchInstalledMapsStatusMessage: StateFlow<String?> = watchMaps.statusMessage

    val lastImportedPoiFile: StateFlow<GeneratedPhoneFile?> = poiImport.lastImportedFile
    val lastRoutingDownloadedFiles: StateFlow<List<GeneratedPhoneFile>> = routingDownload.lastDownloadedFiles

    val debugCaptureState: StateFlow<PhoneDebugCaptureState> = PhoneDebugCapture.state

    private var refugesRegionPresetRepository: RefugesRegionPresetRepository? = null
    private var hasLoadedRefugesPresets = false
    private var loadedRefugesRegionPresetMode: RefugesRegionPresetMode? = null
    private var hasLoadedLiveHikeSyncSetting = false

    private var stateCollectJob: Job? = null
    private var activeHikeSnapshotCollectJob: Job? = null
    private var lastRequestsLoadJob: Job? = null

    private val connection =
        object : ServiceConnection {
            override fun onServiceConnected(
                className: ComponentName,
                binder: IBinder,
            ) {
                isBinding = false
                if (!acceptsServiceConnection) return
                val localBinder = binder as? FileTransferService.LocalBinder
                if (localBinder == null) {
                    Log.e("FileTransferVM", "Unexpected binder type: ${binder::class.java.name}")
                    PhoneTransferDiagnostics.warn("Service", "unexpected binder type")
                    isBound = false
                    acceptsServiceConnection = false
                    serviceRef = null
                    return
                }
                val boundService = localBinder.getService()
                serviceRef = WeakReference(boundService)
                isBound = true
                boundService.updateLiveHikeSync(_liveHikeSyncEnabled.value)

                // ✅ Prevent multiple collectors
                stateCollectJob?.cancel()
                stateCollectJob =
                    viewModelScope.launch {
                        var previousSelectedWatchId: String? = null
                        var previousSelectedWatchReachable = false
                        boundService.uiState.collect { serviceState ->
                            _uiState.value = serviceState
                            val currentSelectedWatchId = serviceState.selectedWatch?.id
                            val currentSelectedWatchReachable =
                                isSelectedWatchReachable(
                                    selectedWatch = serviceState.selectedWatch,
                                    availableWatches = serviceState.availableWatches,
                                )
                            watchMaps.apply(
                                watchMapsResetFor(
                                    previousWatchId = previousSelectedWatchId,
                                    previousReachable = previousSelectedWatchReachable,
                                    currentWatchId = currentSelectedWatchId,
                                    currentReachable = currentSelectedWatchReachable,
                                ),
                            )

                            previousSelectedWatchId = currentSelectedWatchId
                            previousSelectedWatchReachable = currentSelectedWatchReachable
                        }
                    }

                activeHikeSnapshotCollectJob?.cancel()
                activeHikeSnapshotCollectJob =
                    viewModelScope.launch {
                        launch { boundService.endedRecording.collect { _endedRecording.value = it } }
                        boundService.activeHikeSnapshot.collect { snapshot ->
                            _activeHikeSnapshot.value = snapshot
                        }
                    }

                // Apply the latest prepared multi-selection after delayed binding.
                selection.applyPendingSelection(boundService)
                if (watchMaps.pendingRefresh && _uiState.value.selectedWatch != null) {
                    refreshWatchInstalledMaps(
                        context = boundService,
                        showToastIfUnavailable = false,
                    )
                }
            }

            override fun onServiceDisconnected(name: ComponentName) {
                clearServiceCollectors()
                isBound = false
                isBinding = false
                acceptsServiceConnection = false
                serviceRef = null
            }
        }

    fun bindService(context: Context) {
        val appContext = context.applicationContext
        loadLiveHikeSyncSetting(appContext)
        loadLastRequests(appContext)
        if (isBound || isBinding) return

        acceptsServiceConnection = true
        val intent = Intent(appContext, FileTransferService::class.java)
        isBinding = appContext.bindService(intent, connection, Context.BIND_AUTO_CREATE)
        if (!isBinding) {
            acceptsServiceConnection = false
            Log.w("FileTransferVM", "Unable to bind FileTransferService")
            PhoneTransferDiagnostics.warn("Service", "bind failed")
        }
    }

    fun unbindService(context: Context) {
        if (!isBound && !isBinding) return
        acceptsServiceConnection = false
        runCatching { context.applicationContext.unbindService(connection) }
        clearServiceCollectors()
        isBound = false
        isBinding = false
        serviceRef = null
    }

    @Suppress("TooGenericExceptionCaught")
    private fun loadLastRequests(context: Context) {
        if (
            (poiImport.lastRequest.value != null && routingDownload.lastRequest.value != null) ||
            lastRequestsLoadJob?.isActive == true
        ) {
            return
        }
        lastRequestsLoadJob =
            viewModelScope.launch(Dispatchers.IO) {
                try {
                    poiImport.restoreLastRequest(context)
                    routingDownload.restoreLastRequest(context)
                } catch (cancellation: CancellationException) {
                    throw cancellation
                } catch (error: Throwable) {
                    Log.w("FileTransferVM", "Unable to restore previous requests", error)
                    PhoneTransferDiagnostics.warn(
                        "Service",
                        "restore previous requests failed ${error.javaClass.simpleName}",
                    )
                }
            }
    }

    private fun clearServiceCollectors() {
        stateCollectJob?.cancel()
        stateCollectJob = null
        activeHikeSnapshotCollectJob?.cancel()
        activeHikeSnapshotCollectJob = null
    }

    fun setLiveHikeSyncEnabled(
        context: Context,
        enabled: Boolean,
    ) {
        val appContext = context.applicationContext
        loadLiveHikeSyncSetting(appContext)
        if (_liveHikeSyncEnabled.value == enabled) return

        _liveHikeSyncEnabled.value = enabled
        CompanionLiveHikeSyncPreferences.setEnabled(appContext, enabled)
        serviceRef?.get()?.updateLiveHikeSync(enabled)
    }

    fun clearEndedRecording() {
        _endedRecording.value = null
        serviceRef?.get()?.clearEndedRecording()
    }

    fun requestActiveHikeSnapshot() {
        serviceRef?.get()?.requestActiveHikeSnapshot()
    }

    private fun loadLiveHikeSyncSetting(context: Context) {
        if (hasLoadedLiveHikeSyncSetting) return
        _liveHikeSyncEnabled.value = CompanionLiveHikeSyncPreferences.isEnabled(context)
        hasLoadedLiveHikeSyncSetting = true
    }

    fun findWatchNodes() {
        serviceRef?.get()?.searchForWatches()
    }

    fun onWatchSelected(
        context: Context,
        watch: WatchNode,
    ) {
        serviceRef?.get()?.onWatchSelected(watch)
        _uiState.value = _uiState.value.copy(selectedWatch = watch)
        watchMaps.clear()
        refreshWatchInstalledMaps(
            context = context.applicationContext,
            showToastIfUnavailable = false,
        )
    }

    // ✅ multi-load from picker
    fun loadFilesFromUris(
        context: Context,
        uris: List<Uri>,
    ) {
        selection.loadFilesFromUris(context, uris)
    }

    /** Selects GPX files confirmed in the open sheet and starts sending them once they are prepared. */
    fun sendOpenedGpx(
        context: Context,
        uris: List<Uri>,
        watch: WatchNode,
        extractWaypoints: Boolean,
    ) {
        if (uris.isEmpty() || selection.isTransferInProgress()) return
        val appContext = context.applicationContext
        selection.prepareAndPublish(
            context = context,
            uris = uris,
            extractGpxWaypoints = extractWaypoints,
            beforeLaunch = { onWatchSelected(context, watch) },
        ) { prepared ->
            if (prepared.isNotEmpty()) startTransfer(appContext, prepared, watch)
        }
    }

    /**
     * Opens the transfer screen with existing files selected, without importing or transforming them.
     *
     * Route Library owns already-imported GPX files, so passing one through the general picker pipeline
     * would needlessly parse it again and may create an extra POI file.  The explicit route hand-off is
     * deliberately selection-only; an actual transfer still requires the user to press Send in the
     * transfer screen.
     */
    fun selectFilesForTransfer(
        context: Context,
        uris: List<Uri>,
    ) {
        selection.selectWithoutImport(context, uris)
    }

    fun sendFiles(context: Context) {
        val uris = _uiState.value.selectedFileUris
        val watch = _uiState.value.selectedWatch

        if (uris.isEmpty() || watch == null) {
            Log.e("FileTransferVM", "Missing URIs or watch.")
            return
        }
        startTransfer(context, uris, watch)
    }

    private fun startTransfer(
        context: Context,
        uris: List<Uri>,
        watch: WatchNode,
    ) {
        val intent =
            Intent(context, FileTransferService::class.java).apply {
                action = FileTransferService.ACTION_START_MULTI
                putParcelableArrayListExtra(FileTransferService.EXTRA_FILE_URIS, ArrayList(uris))
                putExtra(FileTransferService.EXTRA_NODE_ID, watch.id)
                putExtra(FileTransferService.EXTRA_NODE_DISPLAY_NAME, watch.displayName)
            }

        ContextCompat.startForegroundService(context, intent)
    }

    fun loadRefugesDefaults(context: Context) {
        val appContext = context.applicationContext

        poiImport.restoreLastRequest(appContext)
        routingDownload.restoreLastRequest(appContext)

        val mode =
            if (_useDetailedRefugesRegionPresets.value) {
                RefugesRegionPresetMode.DETAILED_MASSIFS
            } else {
                RefugesRegionPresetMode.COMPACT_ZONES
            }
        if (hasLoadedRefugesPresets && loadedRefugesRegionPresetMode == mode) return
        loadRefugesRegionPresets(appContext, mode = mode, forceRefresh = false)
    }

    fun setUseDetailedRefugesRegionPresets(
        context: Context,
        enabled: Boolean,
    ) {
        val mode =
            if (enabled) {
                RefugesRegionPresetMode.DETAILED_MASSIFS
            } else {
                RefugesRegionPresetMode.COMPACT_ZONES
            }
        if (
            _useDetailedRefugesRegionPresets.value == enabled &&
            hasLoadedRefugesPresets &&
            loadedRefugesRegionPresetMode == mode
        ) {
            return
        }
        _useDetailedRefugesRegionPresets.value = enabled
        loadRefugesRegionPresets(context.applicationContext, mode = mode, forceRefresh = false)
    }

    fun refreshWatchInstalledMaps(
        context: Context,
        showToastIfUnavailable: Boolean = true,
    ) {
        watchMaps.refresh(
            context = context,
            transferState = _uiState.value,
            service = serviceRef?.get()?.takeIf { isBound },
            showToastIfUnavailable = showToastIfUnavailable,
        )
    }

    fun importRefugesByBbox(
        context: Context,
        bbox: String,
        fileName: String,
        selectedTypeIds: Set<Int> = RefugesGeoJsonPoiImporter.defaultPointTypeIds(),
        appendToSelection: Boolean = true,
    ) {
        importPoiByBbox(
            context = context,
            bbox = bbox,
            fileName = fileName,
            source = PoiImportSource.REFUGES,
            enrichWithOsm = false,
            selectedRefugesTypeIds = selectedTypeIds,
            appendToSelection = appendToSelection,
        )
    }

    fun importPoiByBbox(
        context: Context,
        bbox: String,
        fileName: String,
        source: PoiImportSource,
        enrichWithOsm: Boolean,
        selectedRefugesTypeIds: Set<Int> = RefugesGeoJsonPoiImporter.defaultPointTypeIds(),
        selectedOsmCategoryIds: Set<String> = defaultOsmPoiCategoryIds(),
        appendToSelection: Boolean = true,
    ) {
        poiImport.importPoiByBbox(
            context = context,
            request =
                PoiBboxImportRequest(
                    bbox = bbox,
                    fileName = fileName,
                    source = source,
                    enrichWithOsm = enrichWithOsm,
                    refugesTypeIds = selectedRefugesTypeIds,
                    osmCategoryIds = selectedOsmCategoryIds,
                ),
            appendToSelection = appendToSelection,
        )
    }

    fun refreshLastRefuges(
        context: Context,
        appendToSelection: Boolean = true,
    ) {
        poiImport.refreshLast(context, appendToSelection)
    }

    fun importRefugesFromMapUri(
        context: Context,
        mapUri: Uri,
        fileName: String,
        selectedTypeIds: Set<Int> = RefugesGeoJsonPoiImporter.defaultPointTypeIds(),
        appendToSelection: Boolean = true,
    ) {
        poiImport.importFromMapUri(context, mapUri, fileName, selectedTypeIds, appendToSelection)
    }

    fun importRefugesFromGeoJson(
        context: Context,
        uri: Uri,
        appendToSelection: Boolean = true,
    ) {
        poiImport.importFromGeoJson(context, uri, appendToSelection)
    }

    fun resetPoiImportProgress() {
        poiImport.resetProgress()
    }

    fun cancelPoiImport(context: Context) {
        poiImport.cancel(context)
    }

    fun resetRoutingDownloadProgress() {
        routingDownload.resetProgress()
    }

    fun cancelRoutingDownload(context: Context) {
        routingDownload.cancel(context)
    }

    fun downloadRoutingByBbox(
        context: Context,
        bbox: String,
        appendToSelection: Boolean = true,
        forceRefresh: Boolean = false,
    ) {
        routingDownload.downloadByBbox(context, bbox, appendToSelection, forceRefresh)
    }

    fun refreshLastRouting(
        context: Context,
        appendToSelection: Boolean = true,
    ) {
        routingDownload.refreshLast(context, appendToSelection)
    }

    private fun getRefugesRegionPresetRepository(context: Context): RefugesRegionPresetRepository =
        refugesRegionPresetRepository
            ?: RefugesRegionPresetRepository(context).also { refugesRegionPresetRepository = it }

    private fun loadRefugesRegionPresets(
        appContext: Context,
        mode: RefugesRegionPresetMode,
        forceRefresh: Boolean,
    ) {
        hasLoadedRefugesPresets = true
        loadedRefugesRegionPresetMode = mode
        viewModelScope.launch {
            val presets =
                runCatching {
                    withContext(Dispatchers.IO) {
                        getRefugesRegionPresetRepository(appContext).loadPresets(
                            forceRefresh = forceRefresh,
                            mode = mode,
                        )
                    }
                }.onFailure { if (it is CancellationException) throw it }
                    .getOrDefault(RefugesRegionPresetRepository.defaultPresets())
            _refugesRegionPresets.value = presets
        }
    }

    fun cancelTransfer() {
        serviceRef?.get()?.cancelTransfer()
    }

    fun pauseTransfer() {
        serviceRef?.get()?.pauseTransfer()
    }

    fun resumeTransfer() {
        serviceRef?.get()?.resumeTransfer()
    }

    fun clearSelectedFiles() {
        selection.invalidate()
        val service = serviceRef?.get()
        if (service != null) {
            service.clearSelectedFiles()
        } else {
            _uiState.value =
                _uiState.value.copy(
                    selectedFileUris = emptyList(),
                    selectedFileDisplayNames = emptyList(),
                )
        }
    }

    fun clearHistory() {
        serviceRef?.get()?.clearHistory()
    }

    fun startPhoneDebugCapture(context: Context) {
        PhoneDebugCapture.initialize(context.applicationContext)
        PhoneDebugCapture.start()
        Toast
            .makeText(
                context.applicationContext,
                context.getString(R.string.phone_files_phone_debug_capture_started),
                Toast.LENGTH_SHORT,
            ).show()
    }

    /** Saves the capture first, so it stays shareable from the dialog if the share sheet is dismissed. */
    fun stopAndSharePhoneDebugCapture(context: Context) {
        PhoneDebugCapture.stop()
        shareLatestPhoneDebugCapture(context)
    }

    fun shareLatestPhoneDebugCapture(context: Context) {
        viewModelScope.launch {
            runCatching {
                if (PhoneDebugCapture.hasCapture(PhoneDebugCaptureSlot.CURRENT)) {
                    CompanionDiagnosticsEmailComposer.composePhoneDiagnosticsEmail(context)
                } else {
                    CompanionDiagnosticsEmailComposer.composeLatestPhoneDiagnosticsEmail(context)
                }
            }.onFailure { error ->
                Toast
                    .makeText(
                        context.applicationContext,
                        error.localizedMessage ?: context.getString(R.string.phone_files_no_phone_recording_available),
                        Toast.LENGTH_LONG,
                    ).show()
            }
        }
    }

    fun sharePreviousPhoneDebugCapture(context: Context) {
        viewModelScope.launch {
            runCatching {
                CompanionDiagnosticsEmailComposer.composePreviousPhoneDiagnosticsEmail(context)
            }.onFailure { error ->
                Toast
                    .makeText(
                        context.applicationContext,
                        error.localizedMessage
                            ?: context.getString(R.string.phone_files_no_previous_phone_recording_available),
                        Toast.LENGTH_LONG,
                    ).show()
            }
        }
    }

    override fun onCleared() {
        clearServiceCollectors()
        lastRequestsLoadJob?.cancel()
        lastRequestsLoadJob = null
        super.onCleared()
    }
}
