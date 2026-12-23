package com.glancemap.glancemapcompanionapp.refuges

import android.content.Context
import android.net.Uri
import android.widget.Toast
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.transfer.FileTransferUiState
import com.glancemap.glancemapcompanionapp.transfer.GeneratedPhoneFile
import com.glancemap.glancemapcompanionapp.transfer.PoiImportProgressState
import com.glancemap.glancemapcompanionapp.transfer.generatedFileJobBlockedMessageRes
import com.glancemap.glancemapcompanionapp.transfer.mergedSelection
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Runs one Refuges.info / OpenStreetMap POI import at a time for `FileTransferViewModel` and publishes its
 * progress. The imported POI file is added to the transfer selection through [selectFiles]; an import is refused
 * while [transferState] reports a running or paused transfer.
 */
internal class PoiImportController(
    private val scope: CoroutineScope,
    private val transferState: () -> FileTransferUiState,
    private val selectFiles: (Context, List<Uri>) -> Unit,
) {
    val importers = PoiImporters()

    private val _isImporting = MutableStateFlow(false)
    val isImporting: StateFlow<Boolean> = _isImporting.asStateFlow()

    private val _progress = MutableStateFlow(PoiImportProgressState())
    val progress: StateFlow<PoiImportProgressState> = _progress.asStateFlow()

    private val _lastRequest = MutableStateFlow<RefugesImportRequest?>(null)
    val lastRequest: StateFlow<RefugesImportRequest?> = _lastRequest.asStateFlow()

    private val _lastImportedFile = MutableStateFlow<GeneratedPhoneFile?>(null)
    val lastImportedFile: StateFlow<GeneratedPhoneFile?> = _lastImportedFile.asStateFlow()

    private var importJob: Job? = null

    /** Restores the last Refuges request from preferences when none is known yet. */
    fun restoreLastRequest(context: Context) {
        if (_lastRequest.value == null) {
            _lastRequest.value = importers.refuges(context).getLastRequest()
        }
    }

    fun importPoiByBbox(
        context: Context,
        request: PoiBboxImportRequest,
        appendToSelection: Boolean,
    ) {
        runImport(context, appendToSelection, request.selectForSending) { _, reportProgress ->
            importPoiFromBbox(context, request, importers, reportProgress)
        }
    }

    fun refreshLast(
        context: Context,
        appendToSelection: Boolean,
    ) {
        val appContext = context.applicationContext
        val lastRequest = importers.refuges(appContext).getLastRequest()
        if (lastRequest == null || lastRequest.bbox.isBlank()) {
            _lastRequest.value = null
            Toast
                .makeText(
                    appContext,
                    context.getString(R.string.phone_files_no_previous_refuges_import_found),
                    Toast.LENGTH_SHORT,
                ).show()
            return
        }
        _lastRequest.value = lastRequest
        runImport(context, appendToSelection, request = ::importLastRefuges)
    }

    fun importFromMapUri(
        context: Context,
        mapUri: Uri,
        fileName: String,
        selectedTypeIds: Set<Int>,
        appendToSelection: Boolean,
    ) {
        runImport(context, appendToSelection) { importer, reportProgress ->
            importer.importFromMapBounds(context, mapUri, fileName, selectedTypeIds, reportProgress)
        }
    }

    fun importFromGeoJson(
        context: Context,
        uri: Uri,
        appendToSelection: Boolean,
    ) {
        runImport(context, appendToSelection) { importer, reportProgress ->
            importRefugesFromGeoJsonUri(context, importer, uri, reportProgress)
        }
    }

    fun resetProgress() {
        _progress.value = PoiImportProgressState()
    }

    fun cancel(context: Context) {
        val job = importJob
        if (job?.isActive != true) return

        _progress.value =
            _progress.value.copy(
                status = context.getString(R.string.phone_files_cancelling_poi_import),
            )
        importers.cancelActiveOsmImport()
        job.cancel(CancellationException("Cancelled by user"))
    }

    @Suppress("TooGenericExceptionCaught") // An import failure of any kind, out of memory included, is reported.
    private fun runImport(
        context: Context,
        appendToSelection: Boolean,
        selectForSending: Boolean = true,
        request: suspend (RefugesGeoJsonPoiImporter, PoiImportProgress) -> RefugesImportResult,
    ) {
        val blockedMessageRes =
            generatedFileJobBlockedMessageRes(
                isAlreadyRunning = _isImporting.value,
                transferState = transferState(),
                alreadyRunningMessageRes = R.string.phone_files_poi_import_already_running,
            )
        if (blockedMessageRes != null) {
            showToast(context, context.getString(blockedMessageRes), Toast.LENGTH_SHORT)
            return
        }

        val appContext = context.applicationContext
        importJob =
            scope.launch {
                _isImporting.value = true
                _lastImportedFile.value = null
                _progress.value =
                    PoiImportProgressState(
                        isRunning = true,
                        progressPercent = 0,
                        status = context.getString(R.string.phone_files_starting_import),
                    )
                try {
                    val importer = importers.refuges(appContext)
                    val result =
                        withContext(Dispatchers.IO) {
                            request(importer) { percent, status ->
                                _progress.value =
                                    _progress.value.copy(
                                        progressPercent = percent.coerceIn(0, 100),
                                        status = status,
                                    )
                            }
                        }
                    _lastRequest.value = importer.getLastRequest()
                    publishImported(context, result, appendToSelection, selectForSending)
                } catch (ignored: CancellationException) {
                    publishFailure(
                        context = context,
                        message = context.getString(R.string.phone_files_poi_import_cancelled),
                        cancelled = true,
                    )
                } catch (t: Throwable) {
                    val message =
                        when (t) {
                            is OutOfMemoryError ->
                                context.getString(R.string.phone_files_import_area_is_too_large_for_this)
                            else ->
                                t.localizedMessage?.takeIf { it.isNotBlank() }
                                    ?: context.getString(R.string.phone_files_poi_import_failed)
                        }
                    publishFailure(context = context, message = message, cancelled = false)
                } finally {
                    _isImporting.value = false
                    importJob = null
                }
            }
    }

    private fun publishImported(
        context: Context,
        result: RefugesImportResult,
        appendToSelection: Boolean,
        selectForSending: Boolean,
    ) {
        if (selectForSending) {
            _progress.value =
                _progress.value.copy(
                    progressPercent = 95,
                    status = context.getString(R.string.phone_files_adding_imported_poi_to_selected_files),
                )
            val existing = if (appendToSelection) transferState().selectedFileUris else emptyList()
            selectFiles(context.applicationContext, mergedSelection(existing, listOf(result.poiUri)))
        }
        val successMessage =
            context.getString(
                R.string.phone_files_poi_imported_value_points,
                result.pointCount,
            )
        _lastImportedFile.value =
            GeneratedPhoneFile(
                uri = result.poiUri,
                fileName = result.fileName,
            )
        _progress.value =
            _progress.value.copy(
                isRunning = false,
                progressPercent = 100,
                status = context.getString(R.string.phone_files_import_complete),
                completed = true,
                success = true,
                message = successMessage,
            )
        showToast(context.applicationContext, successMessage, Toast.LENGTH_LONG)
    }

    /** A cancelled import also shows "Cancelled." as its status and a short toast; a failure keeps its status. */
    private fun publishFailure(
        context: Context,
        message: String,
        cancelled: Boolean,
    ) {
        val current = _progress.value
        _progress.value =
            current.copy(
                isRunning = false,
                completed = true,
                success = false,
                status = if (cancelled) "Cancelled." else current.status,
                message = message,
            )
        showToast(
            context.applicationContext,
            message,
            if (cancelled) Toast.LENGTH_SHORT else Toast.LENGTH_LONG,
        )
    }
}

private fun showToast(
    context: Context,
    message: String,
    duration: Int,
) {
    Toast.makeText(context, message, duration).show()
}
