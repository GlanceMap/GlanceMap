package com.glancemap.glancemapcompanionapp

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
import com.glancemap.glancemapcompanionapp.activehike.CompanionLiveHikeSyncPreferences
import com.glancemap.glancemapcompanionapp.activehike.PhoneActiveHikeSnapshot
import com.glancemap.glancemapcompanionapp.activehike.PhoneEndedRecording
import com.glancemap.glancemapcompanionapp.diagnostics.CompanionDiagnosticsEmailComposer
import com.glancemap.glancemapcompanionapp.diagnostics.PhoneDebugCapture
import com.glancemap.glancemapcompanionapp.diagnostics.PhoneDebugCaptureSlot
import com.glancemap.glancemapcompanionapp.diagnostics.PhoneDebugCaptureState
import com.glancemap.glancemapcompanionapp.map.PhoneOfflineStorage
import com.glancemap.glancemapcompanionapp.refuges.GpxWaypointPoiImporter
import com.glancemap.glancemapcompanionapp.refuges.MapsforgeMapBoundsParser
import com.glancemap.glancemapcompanionapp.refuges.OsmOverpassPoiImporter
import com.glancemap.glancemapcompanionapp.refuges.PoiFileMerger
import com.glancemap.glancemapcompanionapp.refuges.RefugesGeoJsonPoiImporter
import com.glancemap.glancemapcompanionapp.refuges.RefugesImportRequest
import com.glancemap.glancemapcompanionapp.refuges.RefugesImportResult
import com.glancemap.glancemapcompanionapp.refuges.RefugesRegionPreset
import com.glancemap.glancemapcompanionapp.refuges.RefugesRegionPresetMode
import com.glancemap.glancemapcompanionapp.refuges.RefugesRegionPresetRepository
import com.glancemap.glancemapcompanionapp.refuges.defaultOsmPoiCategoryIds
import com.glancemap.glancemapcompanionapp.routing.BRouterTileDownloader
import com.glancemap.glancemapcompanionapp.routing.RoutingDownloadRequest
import com.glancemap.glancemapcompanionapp.transfer.WatchInstalledMapsRequester
import com.glancemap.glancemapcompanionapp.transfer.service.FileTransferService
import com.glancemap.glancemapcompanionapp.transfer.service.internal.FileItem
import com.glancemap.glancemapcompanionapp.transfer.service.internal.SelectionRequestState
import com.glancemap.glancemapcompanionapp.transfer.service.internal.prepareSelectionMetadata
import com.glancemap.glancemapcompanionapp.transfer.util.TransferUtils
import com.glancemap.shared.transfer.LiveHikeSyncSettingsCodec
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.lang.ref.WeakReference
import java.util.ArrayList

enum class PoiImportSource {
    REFUGES,
    OSM,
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
    companion object {
        private const val MAX_GEOJSON_IMPORT_BYTES = 12L * 1024L * 1024L // 12MB
        private const val MAX_GPX_WAYPOINT_IMPORT_BYTES = 12L * 1024L * 1024L // 12MB
        private const val REFUGES_DIRECT_STAGE_START_PERCENT = 0
        private const val REFUGES_DIRECT_STAGE_END_PERCENT = 85
        private const val REFUGES_ENRICH_STAGE_START_PERCENT = 0
        private const val REFUGES_ENRICH_STAGE_END_PERCENT = 55
        private const val OSM_DIRECT_STAGE_START_PERCENT = 0
        private const val OSM_DIRECT_STAGE_END_PERCENT = 85
        private const val OSM_ENRICH_STAGE_START_PERCENT = 60
        private const val OSM_ENRICH_STAGE_END_PERCENT = 75
    }

    private var serviceRef: WeakReference<FileTransferService>? = null
    var isBound = false
        private set
    private var isBinding = false
    private var acceptsServiceConnection = false

    private data class SelectedFilesPublication(
        val items: List<FileItem>,
        val skippedCount: Int,
    )

    private data class PreparedFilesSelection(
        val publication: SelectedFilesPublication,
        val preparedUris: PreparedUriSelection,
    )

    private val selectionRequestState = SelectionRequestState<SelectedFilesPublication>()
    private var selectionPreparationJob: Job? = null

    private val _uiState = MutableStateFlow(FileTransferUiState())
    val uiState: StateFlow<FileTransferUiState> = _uiState.asStateFlow()

    private val _activeHikeSnapshot = MutableStateFlow<PhoneActiveHikeSnapshot?>(null)
    val activeHikeSnapshot: StateFlow<PhoneActiveHikeSnapshot?> = _activeHikeSnapshot.asStateFlow()
    private val _endedRecording = MutableStateFlow<PhoneEndedRecording?>(null)
    val endedRecording: StateFlow<PhoneEndedRecording?> = _endedRecording.asStateFlow()

    private val _liveHikeSyncEnabled = MutableStateFlow(LiveHikeSyncSettingsCodec.DEFAULT_ENABLED)
    val liveHikeSyncEnabled: StateFlow<Boolean> = _liveHikeSyncEnabled.asStateFlow()

    private val _isImportingRefuges = MutableStateFlow(false)
    val isImportingRefuges: StateFlow<Boolean> = _isImportingRefuges.asStateFlow()

    private val _poiImportProgress = MutableStateFlow(PoiImportProgressState())
    val poiImportProgress: StateFlow<PoiImportProgressState> = _poiImportProgress.asStateFlow()

    private val _lastRefugesRequest = MutableStateFlow<RefugesImportRequest?>(null)
    val lastRefugesRequest: StateFlow<RefugesImportRequest?> = _lastRefugesRequest.asStateFlow()

    private val _isDownloadingRouting = MutableStateFlow(false)
    val isDownloadingRouting: StateFlow<Boolean> = _isDownloadingRouting.asStateFlow()

    private val _routingDownloadProgress = MutableStateFlow(RoutingDownloadProgressState())
    val routingDownloadProgress: StateFlow<RoutingDownloadProgressState> =
        _routingDownloadProgress.asStateFlow()

    private val _lastRoutingRequest = MutableStateFlow<RoutingDownloadRequest?>(null)
    val lastRoutingRequest: StateFlow<RoutingDownloadRequest?> = _lastRoutingRequest.asStateFlow()

    private val _refugesRegionPresets =
        MutableStateFlow(RefugesRegionPresetRepository.defaultPresets())
    val refugesRegionPresets: StateFlow<List<RefugesRegionPreset>> = _refugesRegionPresets.asStateFlow()
    private val _useDetailedRefugesRegionPresets = MutableStateFlow(false)
    val useDetailedRefugesRegionPresets: StateFlow<Boolean> =
        _useDetailedRefugesRegionPresets.asStateFlow()

    private val _watchInstalledMaps = MutableStateFlow<List<WatchInstalledMap>>(emptyList())
    val watchInstalledMaps: StateFlow<List<WatchInstalledMap>> = _watchInstalledMaps.asStateFlow()

    private val _watchInstalledCoverageAreas = MutableStateFlow<List<WatchInstalledCoverageArea>>(emptyList())
    val watchInstalledCoverageAreas: StateFlow<List<WatchInstalledCoverageArea>> =
        _watchInstalledCoverageAreas.asStateFlow()

    private val _isLoadingWatchInstalledMaps = MutableStateFlow(false)
    val isLoadingWatchInstalledMaps: StateFlow<Boolean> = _isLoadingWatchInstalledMaps.asStateFlow()

    private val _watchInstalledMapsStatusMessage = MutableStateFlow<String?>(null)
    val watchInstalledMapsStatusMessage: StateFlow<String?> =
        _watchInstalledMapsStatusMessage.asStateFlow()

    private val _lastImportedPoiFile = MutableStateFlow<GeneratedPhoneFile?>(null)
    val lastImportedPoiFile: StateFlow<GeneratedPhoneFile?> = _lastImportedPoiFile.asStateFlow()

    private val _lastRoutingDownloadedFiles = MutableStateFlow<List<GeneratedPhoneFile>>(emptyList())
    val lastRoutingDownloadedFiles: StateFlow<List<GeneratedPhoneFile>> =
        _lastRoutingDownloadedFiles.asStateFlow()

    val debugCaptureState: StateFlow<PhoneDebugCaptureState> = PhoneDebugCapture.state

    private var refugesImporter: RefugesGeoJsonPoiImporter? = null
    private var osmOverpassImporter: OsmOverpassPoiImporter? = null
    private var gpxWaypointPoiImporter: GpxWaypointPoiImporter? = null
    private var poiFileMerger: PoiFileMerger? = null
    private var refugesRegionPresetRepository: RefugesRegionPresetRepository? = null
    private var brouterTileDownloader: BRouterTileDownloader? = null
    private var hasLoadedRefugesPresets = false
    private var loadedRefugesRegionPresetMode: RefugesRegionPresetMode? = null
    private var pendingWatchMapsRefresh = false
    private var hasLoadedLiveHikeSyncSetting = false

    private var stateCollectJob: Job? = null
    private var activeHikeSnapshotCollectJob: Job? = null
    private var lastRequestsLoadJob: Job? = null
    private var poiImportJob: Job? = null
    private var routingDownloadJob: Job? = null

    private val connection =
        object : ServiceConnection {
            @Suppress("LongMethod")
            override fun onServiceConnected(
                className: ComponentName,
                binder: IBinder,
            ) {
                isBinding = false
                if (!acceptsServiceConnection) return
                val localBinder = binder as? FileTransferService.LocalBinder
                if (localBinder == null) {
                    Log.e("FileTransferVM", "Unexpected binder type: ${binder::class.java.name}")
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
                            val selectedChanged = currentSelectedWatchId != previousSelectedWatchId
                            val reachabilityChanged =
                                currentSelectedWatchReachable != previousSelectedWatchReachable

                            if (selectedChanged || reachabilityChanged) {
                                _watchInstalledMapsStatusMessage.value = null
                            }
                            if (selectedChanged || (reachabilityChanged && !currentSelectedWatchReachable)) {
                                _watchInstalledMaps.value = emptyList()
                                _watchInstalledCoverageAreas.value = emptyList()
                            }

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
                val pendingSelection = selectionRequestState.takePending()
                if (pendingSelection != null &&
                    selectionRequestState.isCurrent(pendingSelection.requestId) &&
                    !boundService.uiState.value.isTransferring
                ) {
                    boundService.loadSelectedFiles(
                        items = pendingSelection.value.items,
                        skippedCount = pendingSelection.value.skippedCount,
                    )
                }
                if (pendingWatchMapsRefresh && _uiState.value.selectedWatch != null) {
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
            (_lastRefugesRequest.value != null && _lastRoutingRequest.value != null) ||
            lastRequestsLoadJob?.isActive == true
        ) {
            return
        }
        lastRequestsLoadJob =
            viewModelScope.launch(Dispatchers.IO) {
                try {
                    if (_lastRefugesRequest.value == null) {
                        _lastRefugesRequest.value = getRefugesImporter(context).getLastRequest()
                    }
                    if (_lastRoutingRequest.value == null) {
                        _lastRoutingRequest.value = getBRouterTileDownloader(context).getLastRequest()
                    }
                } catch (cancellation: CancellationException) {
                    throw cancellation
                } catch (error: Throwable) {
                    Log.w("FileTransferVM", "Unable to restore previous requests", error)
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
        _watchInstalledMaps.value = emptyList()
        _watchInstalledCoverageAreas.value = emptyList()
        _watchInstalledMapsStatusMessage.value = null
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
        if (isTransferInProgress()) {
            Toast
                .makeText(
                    context,
                    context.getString(R.string.phone_files_transfer_in_progress_please_wait_or_cancel),
                    Toast.LENGTH_SHORT,
                ).show()
            return
        }
        if (uris.isEmpty()) return

        val requestId = selectionRequestState.beginRequest()
        selectionPreparationJob?.cancel()
        val appContext = context.applicationContext
        selectionPreparationJob =
            viewModelScope.launch {
                prepareAndPublishSelectedFiles(appContext, uris, requestId)
            }
    }

    /** Selects GPX files confirmed in the open sheet and starts sending them once they are prepared. */
    fun sendOpenedGpx(
        context: Context,
        uris: List<Uri>,
        watch: WatchNode,
        extractWaypoints: Boolean,
    ) {
        if (uris.isEmpty() || isTransferInProgress()) return
        val requestId = selectionRequestState.beginRequest()
        selectionPreparationJob?.cancel()
        onWatchSelected(context, watch)
        val appContext = context.applicationContext
        selectionPreparationJob =
            viewModelScope.launch {
                prepareAndPublishSelectedFiles(appContext, uris, requestId, extractWaypoints) { prepared ->
                    if (prepared.isNotEmpty()) startTransfer(appContext, prepared, watch)
                }
            }
    }

    private suspend fun prepareAndPublishSelectedFiles(
        appContext: Context,
        uris: List<Uri>,
        requestId: Long,
        extractGpxWaypoints: Boolean = true,
        onPublished: (List<Uri>) -> Unit = {},
    ) {
        val result = runCatching { prepareFilesSelection(appContext, uris, extractGpxWaypoints) }
        val error = result.exceptionOrNull()
        if (error != null) {
            if (error is CancellationException) throw error
            if (selectionRequestState.isCurrent(requestId)) {
                val message =
                    error.localizedMessage?.takeIf { it.isNotBlank() }
                        ?: appContext.getString(R.string.phone_files_failed_to_read_selected_file_s)
                Toast.makeText(appContext, message, Toast.LENGTH_LONG).show()
            }
            return
        }
        val prepared = result.getOrThrow()

        val isTransferring = isTransferInProgress()
        if (!selectionRequestState.canPublish(requestId, isTransferring)) {
            if (selectionRequestState.isCurrent(requestId) && isTransferring) {
                Toast
                    .makeText(
                        appContext,
                        appContext.getString(R.string.phone_files_transfer_in_progress_please_wait_or_cancel),
                        Toast.LENGTH_SHORT,
                    ).show()
            }
            return
        }

        showSelectionConversionToasts(appContext, prepared.preparedUris)
        deliverSelectedFiles(requestId, prepared.publication)
        onPublished(prepared.publication.items.map(FileItem::uri))
    }

    private suspend fun prepareFilesSelection(
        appContext: Context,
        uris: List<Uri>,
        extractGpxWaypoints: Boolean,
    ): PreparedFilesSelection =
        withContext(Dispatchers.IO) {
            val preparedUris =
                prepareSelectedUrisForTransfer(
                    context = appContext,
                    uris = uris,
                    refugesImporter = getRefugesImporter(appContext),
                    gpxWaypointPoiImporter = getGpxWaypointPoiImporter(appContext),
                    maxGeoJsonImportBytes = MAX_GEOJSON_IMPORT_BYTES,
                    // No GPX text is read for waypoints the user chose to leave out.
                    maxGpxWaypointImportBytes = if (extractGpxWaypoints) MAX_GPX_WAYPOINT_IMPORT_BYTES else 0L,
                )
            val metadata =
                prepareSelectionMetadata(preparedUris.uris) { uri ->
                    TransferUtils.getTransferFileDetails(appContext, uri)
                }
            PreparedFilesSelection(
                publication =
                    SelectedFilesPublication(
                        items =
                            metadata.items.map { item ->
                                FileItem(
                                    uri = item.uri,
                                    displayName = item.displayName,
                                    size = item.size,
                                )
                            },
                        skippedCount = metadata.skippedCount,
                    ),
                preparedUris = preparedUris,
            )
        }

    private fun showSelectionConversionToasts(
        context: Context,
        preparedUris: PreparedUriSelection,
    ) {
        if (preparedUris.convertedGeoJsonCount > 0) {
            Toast
                .makeText(
                    context,
                    context.getString(
                        R.string.phone_files_converted_value_file_s_to_poi,
                        preparedUris.convertedGeoJsonCount,
                    ),
                    Toast.LENGTH_SHORT,
                ).show()
        }
        if (preparedUris.extractedPoiFromGpxCount > 0) {
            val message =
                if (preparedUris.extractedPoiFromMixedGpxCount > 0) {
                    context.getString(
                        R.string.phone_files_extracted_poi_from_value_gpx_file_s,
                        preparedUris.extractedPoiFromGpxCount,
                    ) +
                        context.getString(R.string.phone_files_route_kept_when_present)
                } else {
                    context.getString(
                        R.string.phone_files_converted_value_waypoint_gpx_file_s_to,
                        preparedUris.extractedPoiFromGpxCount,
                    )
                }
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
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
        if (_uiState.value.isTransferring) {
            Toast
                .makeText(
                    context,
                    context.getString(R.string.phone_files_transfer_in_progress_please_wait_or_cancel),
                    Toast.LENGTH_SHORT,
                ).show()
            return
        }
        if (uris.isEmpty()) return

        val requestId = selectionRequestState.beginRequest()
        selectionPreparationJob?.cancel()
        val appContext = context.applicationContext
        selectionPreparationJob =
            viewModelScope.launch {
                val result =
                    runCatching {
                        withContext(Dispatchers.IO) {
                            val metadata =
                                prepareSelectionMetadata(uris) { uri ->
                                    TransferUtils.getTransferFileDetails(appContext, uri)
                                }
                            SelectedFilesPublication(
                                items =
                                    metadata.items.map { item ->
                                        FileItem(
                                            uri = item.uri,
                                            displayName = item.displayName,
                                            size = item.size,
                                        )
                                    },
                                skippedCount = metadata.skippedCount,
                            )
                        }
                    }
                val error = result.exceptionOrNull()
                if (error != null) {
                    if (error is CancellationException) throw error
                    if (selectionRequestState.isCurrent(requestId)) {
                        Toast
                            .makeText(
                                appContext,
                                error.localizedMessage?.takeIf { it.isNotBlank() }
                                    ?: context.getString(R.string.phone_files_failed_to_read_selected_file_s),
                                Toast.LENGTH_LONG,
                            ).show()
                    }
                    return@launch
                }
                val publication = result.getOrThrow()
                if (!selectionRequestState.canPublish(requestId, isTransferInProgress())) return@launch
                deliverSelectedFiles(requestId, publication)
            }
    }

    private fun isTransferInProgress(): Boolean =
        serviceRef
            ?.get()
            ?.uiState
            ?.value
            ?.isTransferring ?: _uiState.value.isTransferring

    private fun deliverSelectedFiles(
        requestId: Long,
        publication: SelectedFilesPublication,
    ) {
        if (!selectionRequestState.isCurrent(requestId)) return
        val service = serviceRef?.get()
        if (isBound && service != null) {
            service.loadSelectedFiles(
                items = publication.items,
                skippedCount = publication.skippedCount,
            )
        } else {
            selectionRequestState.storePending(requestId, publication)
            Log.d("FileTransferVM", "Service not ready. Buffering prepared file selection.")
        }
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

        if (_lastRefugesRequest.value == null) {
            _lastRefugesRequest.value = getRefugesImporter(appContext).getLastRequest()
        }
        if (_lastRoutingRequest.value == null) {
            _lastRoutingRequest.value = getBRouterTileDownloader(appContext).getLastRequest()
        }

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
        val selectedWatch = _uiState.value.selectedWatch
        if (selectedWatch == null) {
            pendingWatchMapsRefresh = false
            _watchInstalledMaps.value = emptyList()
            _watchInstalledCoverageAreas.value = emptyList()
            _watchInstalledMapsStatusMessage.value = null
            return
        }
        if (!isSelectedWatchReachable(selectedWatch, _uiState.value.availableWatches)) {
            pendingWatchMapsRefresh = false
            _watchInstalledMaps.value = emptyList()
            _watchInstalledCoverageAreas.value = emptyList()
            val message = selectedWatchDisconnectedStatusMessage(context::getString)
            _watchInstalledMapsStatusMessage.value = message
            if (showToastIfUnavailable) {
                Toast.makeText(context.applicationContext, message, Toast.LENGTH_SHORT).show()
            }
            return
        }
        val service = serviceRef?.get()
        if (!isBound || service == null) {
            pendingWatchMapsRefresh = true
            if (showToastIfUnavailable) {
                Toast
                    .makeText(
                        context,
                        context.getString(R.string.phone_files_connect_to_watch_first),
                        Toast.LENGTH_SHORT,
                    ).show()
            }
            return
        }
        pendingWatchMapsRefresh = false
        if (_isLoadingWatchInstalledMaps.value) return

        viewModelScope.launch {
            _isLoadingWatchInstalledMaps.value = true
            _watchInstalledMapsStatusMessage.value = null
            try {
                when (
                    val result =
                        withContext(Dispatchers.IO) {
                            service.requestInstalledMaps(selectedWatch.id)
                        }
                ) {
                    is WatchInstalledMapsRequester.Result.Success -> {
                        _watchInstalledMaps.value =
                            result.maps
                                .filter { it.bbox.isNotBlank() }
                                .sortedBy { it.fileName.lowercase() }
                        _watchInstalledCoverageAreas.value =
                            result.coverageAreas
                                .filter { it.bbox.isNotBlank() }
                                .sortedWith(
                                    compareBy<WatchInstalledCoverageArea> { it.kind.name }
                                        .thenBy { it.fileName.lowercase() },
                                )
                    }

                    is WatchInstalledMapsRequester.Result.Timeout -> {
                        _watchInstalledMaps.value = emptyList()
                        _watchInstalledCoverageAreas.value = emptyList()
                        _watchInstalledMapsStatusMessage.value = selectedWatchTimeoutStatusMessage(context::getString)
                    }

                    is WatchInstalledMapsRequester.Result.Error -> {
                        _watchInstalledMaps.value = emptyList()
                        _watchInstalledCoverageAreas.value = emptyList()
                        val message = normalizeWatchMapsStatusMessage(context::getString, result.exception)
                        _watchInstalledMapsStatusMessage.value = message
                        Toast
                            .makeText(
                                context.applicationContext,
                                message,
                                Toast.LENGTH_SHORT,
                            ).show()
                    }
                }
            } catch (e: Exception) {
                _watchInstalledMaps.value = emptyList()
                _watchInstalledCoverageAreas.value = emptyList()
                val message = normalizeWatchMapsStatusMessage(context::getString, e)
                _watchInstalledMapsStatusMessage.value = message
                Toast
                    .makeText(
                        context.applicationContext,
                        message,
                        Toast.LENGTH_SHORT,
                    ).show()
            } finally {
                _isLoadingWatchInstalledMaps.value = false
            }
        }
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
        runRefugesImport(context, appendToSelection) { refugesImporter, reportProgress ->
            val appContext = context.applicationContext
            when (source) {
                PoiImportSource.REFUGES -> {
                    val refugesResult =
                        refugesImporter.importFromBbox(
                            bboxInput = bbox,
                            fileNameInput = fileName,
                            typePointIds = selectedRefugesTypeIds,
                            reportProgress = { percent, status ->
                                reportProgress(
                                    scaleStageProgress(
                                        percent = percent,
                                        start =
                                            if (enrichWithOsm) {
                                                REFUGES_ENRICH_STAGE_START_PERCENT
                                            } else {
                                                REFUGES_DIRECT_STAGE_START_PERCENT
                                            },
                                        end =
                                            if (enrichWithOsm) {
                                                REFUGES_ENRICH_STAGE_END_PERCENT
                                            } else {
                                                REFUGES_DIRECT_STAGE_END_PERCENT
                                            },
                                    ),
                                    status,
                                )
                            },
                        )
                    if (!enrichWithOsm) {
                        refugesResult
                    } else {
                        reportProgress(60, context.getString(R.string.phone_files_importing_osm_data_for_enrichment))
                        val osmTempFileName = buildOsmEnrichTempFileName(refugesResult.fileName)
                        val osmResult =
                            getOsmImporter(appContext).importFromBbox(
                                bboxInput = bbox,
                                fileNameInput = osmTempFileName,
                                selectedCategoryIds = selectedOsmCategoryIds,
                                reportProgress = { percent, status ->
                                    reportProgress(
                                        scaleStageProgress(
                                            percent = percent,
                                            start = OSM_ENRICH_STAGE_START_PERCENT,
                                            end = OSM_ENRICH_STAGE_END_PERCENT,
                                        ),
                                        status,
                                    )
                                },
                            )
                        reportProgress(80, context.getString(R.string.phone_files_merging_refuges_info_osm))
                        val merged =
                            getPoiFileMerger(appContext).mergeImportedFiles(
                                outputFileName = refugesResult.fileName,
                                sourceFileNamesInPriorityOrder =
                                    listOf(
                                        refugesResult.fileName,
                                        osmResult.fileName,
                                    ),
                                bboxQuery = refugesResult.bbox,
                            )
                        runCatching {
                            File(PhoneOfflineStorage(appContext).poiDirectory(), osmResult.fileName).delete()
                        }
                        reportProgress(90, context.getString(R.string.phone_files_finalizing_merged_poi))
                        merged
                    }
                }

                PoiImportSource.OSM -> {
                    reportProgress(
                        OSM_DIRECT_STAGE_START_PERCENT,
                        context.getString(R.string.phone_files_preparing_openstreetmap_import),
                    )
                    getOsmImporter(appContext)
                        .importFromBbox(
                            bboxInput = bbox,
                            fileNameInput = fileName,
                            selectedCategoryIds = selectedOsmCategoryIds,
                            reportProgress = { percent, status ->
                                reportProgress(
                                    scaleStageProgress(
                                        percent = percent,
                                        start = OSM_DIRECT_STAGE_START_PERCENT,
                                        end = OSM_DIRECT_STAGE_END_PERCENT,
                                    ),
                                    status,
                                )
                            },
                        ).also {
                            reportProgress(90, context.getString(R.string.phone_files_finalizing_osm_poi))
                        }
                }
            }
        }
    }

    fun refreshLastRefuges(
        context: Context,
        appendToSelection: Boolean = true,
    ) {
        val appContext = context.applicationContext
        val importer = getRefugesImporter(appContext)
        val lastRequest = importer.getLastRequest()
        if (lastRequest == null || lastRequest.bbox.isBlank()) {
            _lastRefugesRequest.value = null
            Toast
                .makeText(
                    appContext,
                    context.getString(R.string.phone_files_no_previous_refuges_import_found),
                    Toast.LENGTH_SHORT,
                ).show()
            return
        }
        _lastRefugesRequest.value = lastRequest
        runRefugesImport(context, appendToSelection) { importer, reportProgress ->
            importer.importLast(
                reportProgress = { percent, status ->
                    reportProgress(
                        scaleStageProgress(
                            percent = percent,
                            start = REFUGES_DIRECT_STAGE_START_PERCENT,
                            end = REFUGES_DIRECT_STAGE_END_PERCENT,
                        ),
                        status,
                    )
                },
            )
        }
    }

    fun importRefugesFromMapUri(
        context: Context,
        mapUri: Uri,
        fileName: String,
        selectedTypeIds: Set<Int> = RefugesGeoJsonPoiImporter.defaultPointTypeIds(),
        appendToSelection: Boolean = true,
    ) {
        runRefugesImport(context, appendToSelection) { importer, reportProgress ->
            reportProgress(20, context.getString(R.string.phone_files_reading_map_bounds))
            val bbox =
                MapsforgeMapBoundsParser.readBboxString(
                    context = context.applicationContext,
                    uri = mapUri,
                )
            reportProgress(35, context.getString(R.string.phone_files_importing_from_refuges_info))
            importer
                .importFromBbox(
                    bboxInput = bbox,
                    fileNameInput = fileName,
                    typePointIds = selectedTypeIds,
                ).also {
                    reportProgress(90, context.getString(R.string.phone_files_finalizing_poi))
                }
        }
    }

    fun importRefugesFromGeoJson(
        context: Context,
        uri: Uri,
        appendToSelection: Boolean = true,
    ) {
        runRefugesImport(context, appendToSelection) { importer, reportProgress ->
            val appContext = context.applicationContext
            reportProgress(20, context.getString(R.string.phone_files_reading_geojson_file))
            val geoJsonSize = queryUriSize(appContext, uri)
            if (geoJsonSize != null && geoJsonSize > MAX_GEOJSON_IMPORT_BYTES) {
                throw IllegalArgumentException(
                    context.getString(
                        R.string.phone_files_geojson_is_too_large_valuemb_please_use,
                        geoJsonSize / (1024 * 1024),
                    ),
                )
            }
            val text = readGeoJsonTextWithLimit(appContext, uri, MAX_GEOJSON_IMPORT_BYTES)
            val poiFileName = suggestPoiFileName(appContext, uri)
            reportProgress(60, context.getString(R.string.phone_files_converting_geojson_to_poi))
            importer
                .importFromGeoJsonText(
                    geoJsonText = text,
                    fileNameInput = poiFileName,
                ).also {
                    reportProgress(90, context.getString(R.string.phone_files_finalizing_poi))
                }
        }
    }

    private fun runRefugesImport(
        context: Context,
        appendToSelection: Boolean,
        request: suspend (
            RefugesGeoJsonPoiImporter,
            reportProgress: (percent: Int, status: String) -> Unit,
        ) -> RefugesImportResult,
    ) {
        if (_isImportingRefuges.value) {
            Toast
                .makeText(
                    context,
                    context.getString(R.string.phone_files_poi_import_already_running),
                    Toast.LENGTH_SHORT,
                ).show()
            return
        }
        if (_uiState.value.isTransferring || _uiState.value.isPaused) {
            Toast
                .makeText(
                    context,
                    context.getString(R.string.phone_files_transfer_in_progress_please_wait_or_cancel),
                    Toast.LENGTH_SHORT,
                ).show()
            return
        }

        val appContext = context.applicationContext
        poiImportJob =
            viewModelScope.launch {
                _isImportingRefuges.value = true
                _lastImportedPoiFile.value = null
                _poiImportProgress.value =
                    PoiImportProgressState(
                        isRunning = true,
                        progressPercent = 0,
                        status = context.getString(R.string.phone_files_starting_import),
                        completed = false,
                        success = false,
                        message = "",
                    )
                try {
                    val importer = getRefugesImporter(appContext)
                    val result =
                        withContext(Dispatchers.IO) {
                            request(importer) { percent, status ->
                                _poiImportProgress.value =
                                    _poiImportProgress.value.copy(
                                        progressPercent = percent.coerceIn(0, 100),
                                        status = status,
                                    )
                            }
                        }
                    _lastRefugesRequest.value = importer.getLastRequest()

                    _poiImportProgress.value =
                        _poiImportProgress.value.copy(
                            progressPercent = 95,
                            status = context.getString(R.string.phone_files_adding_imported_poi_to_selected_files),
                        )
                    val existing = if (appendToSelection) _uiState.value.selectedFileUris else emptyList()
                    val merged = (existing + result.poiUri).distinctBy { it.toString() }
                    loadFilesFromUris(appContext, merged)

                    val successMessage =
                        context.getString(
                            R.string.phone_files_poi_imported_value_points,
                            result.pointCount,
                        )
                    _lastImportedPoiFile.value =
                        GeneratedPhoneFile(
                            uri = result.poiUri,
                            fileName = result.fileName,
                        )
                    _poiImportProgress.value =
                        _poiImportProgress.value.copy(
                            isRunning = false,
                            progressPercent = 100,
                            status = context.getString(R.string.phone_files_import_complete),
                            completed = true,
                            success = true,
                            message = successMessage,
                        )
                    Toast
                        .makeText(
                            appContext,
                            successMessage,
                            Toast.LENGTH_LONG,
                        ).show()
                } catch (t: Throwable) {
                    if (t is CancellationException) {
                        val message = context.getString(R.string.phone_files_poi_import_cancelled)
                        _poiImportProgress.value =
                            _poiImportProgress.value.copy(
                                isRunning = false,
                                completed = true,
                                success = false,
                                status = "Cancelled.",
                                message = message,
                            )
                        Toast.makeText(appContext, message, Toast.LENGTH_SHORT).show()
                        return@launch
                    }
                    val message =
                        when (t) {
                            is OutOfMemoryError ->
                                context.getString(R.string.phone_files_import_area_is_too_large_for_this)
                            else ->
                                t.localizedMessage?.takeIf { it.isNotBlank() }
                                    ?: context.getString(R.string.phone_files_poi_import_failed)
                        }
                    _poiImportProgress.value =
                        _poiImportProgress.value.copy(
                            isRunning = false,
                            completed = true,
                            success = false,
                            message = message,
                        )
                    Toast.makeText(appContext, message, Toast.LENGTH_LONG).show()
                } finally {
                    _isImportingRefuges.value = false
                    poiImportJob = null
                }
            }
    }

    fun resetPoiImportProgress() {
        _poiImportProgress.value = PoiImportProgressState()
    }

    fun cancelPoiImport(context: Context) {
        val job = poiImportJob
        if (job?.isActive != true) return

        _poiImportProgress.value =
            _poiImportProgress.value.copy(
                status = context.getString(R.string.phone_files_cancelling_poi_import),
            )
        osmOverpassImporter?.cancelActiveImport()
        job.cancel(CancellationException("Cancelled by user"))
    }

    fun resetRoutingDownloadProgress() {
        _routingDownloadProgress.value = RoutingDownloadProgressState()
    }

    fun cancelRoutingDownload(context: Context) {
        val job = routingDownloadJob
        if (job?.isActive != true) return

        _routingDownloadProgress.value =
            _routingDownloadProgress.value.copy(
                status = context.getString(R.string.phone_files_cancelling_routing_download),
                detail = "",
            )
        brouterTileDownloader?.cancelActiveDownload()
        job.cancel(CancellationException("Cancelled by user"))
    }

    fun downloadRoutingByBbox(
        context: Context,
        bbox: String,
        appendToSelection: Boolean = true,
        forceRefresh: Boolean = false,
    ) {
        if (_isDownloadingRouting.value) {
            Toast
                .makeText(
                    context,
                    context.getString(R.string.phone_files_routing_download_already_running),
                    Toast.LENGTH_SHORT,
                ).show()
            return
        }
        if (_uiState.value.isTransferring || _uiState.value.isPaused) {
            Toast
                .makeText(
                    context,
                    context.getString(R.string.phone_files_transfer_in_progress_please_wait_or_cancel),
                    Toast.LENGTH_SHORT,
                ).show()
            return
        }

        val appContext = context.applicationContext
        routingDownloadJob =
            viewModelScope.launch {
                _isDownloadingRouting.value = true
                _lastRoutingDownloadedFiles.value = emptyList()
                _routingDownloadProgress.value =
                    RoutingDownloadProgressState(
                        isRunning = true,
                        progressPercent = 0,
                        status = context.getString(R.string.phone_files_preparing_routing_packs),
                        detail = "",
                    )
                try {
                    val downloader = getBRouterTileDownloader(appContext)
                    val result =
                        withContext(Dispatchers.IO) {
                            downloader.downloadForBbox(
                                bboxInput = bbox,
                                reportProgress = { percent, status, detail ->
                                    _routingDownloadProgress.value =
                                        _routingDownloadProgress.value.copy(
                                            progressPercent = percent.coerceIn(0, 100),
                                            status = status,
                                            detail = detail,
                                        )
                                },
                                forceRefresh = forceRefresh,
                                includeFileUris = true,
                            )
                        }

                    _lastRoutingRequest.value = downloader.getLastRequest()

                    _routingDownloadProgress.value =
                        _routingDownloadProgress.value.copy(
                            progressPercent = 95,
                            status =
                                if (forceRefresh) {
                                    context.getString(R.string.phone_files_refreshing_selected_routing_packs)
                                } else {
                                    context.getString(R.string.phone_files_adding_routing_packs_to_selected_files)
                                },
                            detail = "",
                        )

                    val existing = if (appendToSelection) _uiState.value.selectedFileUris else emptyList()
                    val merged = (existing + result.tileUris).distinctBy { it.toString() }
                    loadFilesFromUris(appContext, merged)

                    val message =
                        when {
                            result.availableTileNames.isEmpty() && result.unavailableTileNames.isNotEmpty() ->
                                context.getString(R.string.phone_files_no_requested_routing_packs_are_available) +
                                    context.getString(
                                        R.string.phone_files_value_unavailable,
                                        result.unavailableTileNames.size,
                                    )
                            forceRefresh && result.downloadedCount > 0 && result.unavailableTileNames.isNotEmpty() ->
                                context.getString(
                                    R.string.phone_files_routing_refreshed_value_pack_s_updated,
                                    result.downloadedCount,
                                ) +
                                    context.getString(
                                        R.string.phone_files_value_unavailable_2,
                                        result.unavailableTileNames.size,
                                    )
                            forceRefresh && result.downloadedCount > 0 ->
                                context.getString(
                                    R.string.phone_files_routing_refreshed_value_pack_s_updated_2,
                                    result.downloadedCount,
                                )
                            result.downloadedCount > 0 && result.unavailableTileNames.isNotEmpty() ->
                                context.getString(
                                    R.string.phone_files_routing_ready_value_downloaded,
                                    result.downloadedCount,
                                ) +
                                    context.getString(
                                        R.string.phone_files_value_unavailable_2,
                                        result.unavailableTileNames.size,
                                    )
                            result.downloadedCount > 0 && result.skippedCount > 0 ->
                                context.getString(
                                    R.string.phone_files_routing_ready_value_downloaded_value_already_present,
                                    result.downloadedCount,
                                    result.skippedCount,
                                )
                            result.unavailableTileNames.isNotEmpty() ->
                                context.getString(
                                    R.string.phone_files_routing_already_available_value_pack_s_already,
                                    result.skippedCount,
                                ) +
                                    context.getString(
                                        R.string.phone_files_value_unavailable_2,
                                        result.unavailableTileNames.size,
                                    )
                            result.downloadedCount > 0 ->
                                context.getString(
                                    R.string.phone_files_routing_ready_value_pack_s_downloaded,
                                    result.downloadedCount,
                                )
                            else ->
                                context.getString(
                                    R.string.phone_files_routing_already_available_value_pack_s_already_2,
                                    result.skippedCount,
                                )
                        }

                    _lastRoutingDownloadedFiles.value =
                        result.tileUris.zip(result.availableTileNames).map { (uri, name) ->
                            GeneratedPhoneFile(uri = uri, fileName = name)
                        }
                    _routingDownloadProgress.value =
                        _routingDownloadProgress.value.copy(
                            isRunning = false,
                            progressPercent = 100,
                            status = context.getString(R.string.phone_files_routing_packs_ready),
                            detail = "",
                            completed = true,
                            success = true,
                            message = message,
                        )
                    Toast.makeText(appContext, message, Toast.LENGTH_LONG).show()
                } catch (t: Throwable) {
                    if (t is CancellationException) {
                        val message = context.getString(R.string.phone_files_routing_download_cancelled)
                        _routingDownloadProgress.value =
                            _routingDownloadProgress.value.copy(
                                isRunning = false,
                                completed = true,
                                success = false,
                                status = "Cancelled.",
                                detail = "",
                                message = message,
                            )
                        Toast.makeText(appContext, message, Toast.LENGTH_SHORT).show()
                        return@launch
                    }
                    val message =
                        t.localizedMessage?.takeIf { it.isNotBlank() }
                            ?: context.getString(R.string.phone_files_routing_download_failed)
                    _routingDownloadProgress.value =
                        _routingDownloadProgress.value.copy(
                            isRunning = false,
                            completed = true,
                            success = false,
                            detail = "",
                            message = message,
                        )
                    Toast.makeText(appContext, message, Toast.LENGTH_LONG).show()
                } finally {
                    _isDownloadingRouting.value = false
                    routingDownloadJob = null
                }
            }
    }

    fun refreshLastRouting(
        context: Context,
        appendToSelection: Boolean = true,
    ) {
        val appContext = context.applicationContext
        val downloader = getBRouterTileDownloader(appContext)
        val lastRequest = downloader.getLastRequest()
        if (lastRequest == null || lastRequest.bbox.isBlank()) {
            _lastRoutingRequest.value = null
            Toast
                .makeText(
                    appContext,
                    context.getString(R.string.phone_files_no_previous_routing_download_found),
                    Toast.LENGTH_SHORT,
                ).show()
            return
        }
        _lastRoutingRequest.value = lastRequest
        downloadRoutingByBbox(
            context = context,
            bbox = lastRequest.bbox,
            appendToSelection = appendToSelection,
            forceRefresh = true,
        )
    }

    private fun getRefugesImporter(context: Context): RefugesGeoJsonPoiImporter = refugesImporter ?: RefugesGeoJsonPoiImporter(context).also { refugesImporter = it }

    private fun getBRouterTileDownloader(context: Context): BRouterTileDownloader =
        brouterTileDownloader ?: BRouterTileDownloader(context).also {
            brouterTileDownloader = it
        }

    private fun getOsmImporter(context: Context): OsmOverpassPoiImporter =
        osmOverpassImporter
            ?: OsmOverpassPoiImporter(context).also { osmOverpassImporter = it }

    private fun getGpxWaypointPoiImporter(context: Context): GpxWaypointPoiImporter =
        gpxWaypointPoiImporter
            ?: GpxWaypointPoiImporter(context).also { gpxWaypointPoiImporter = it }

    private fun scaleStageProgress(
        percent: Int,
        start: Int,
        end: Int,
    ): Int {
        val clampedPercent = percent.coerceIn(0, 100)
        val safeStart = start.coerceIn(0, 100)
        val safeEnd = end.coerceIn(safeStart, 100)
        val span = safeEnd - safeStart
        return (safeStart + ((clampedPercent * span) / 100)).coerceIn(safeStart, safeEnd)
    }

    private fun getPoiFileMerger(context: Context): PoiFileMerger = poiFileMerger ?: PoiFileMerger(context).also { poiFileMerger = it }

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
                }.getOrDefault(RefugesRegionPresetRepository.defaultPresets())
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
        selectionRequestState.invalidate()
        selectionPreparationJob?.cancel()
        selectionPreparationJob = null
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
