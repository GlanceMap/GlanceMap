package com.glancemap.glancemapcompanionapp.routing

import android.content.Context
import android.net.Uri
import android.widget.Toast
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.transfer.FileTransferUiState
import com.glancemap.glancemapcompanionapp.transfer.GeneratedPhoneFile
import com.glancemap.glancemapcompanionapp.transfer.RoutingDownloadProgressState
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
 * Runs one BRouter routing-pack download at a time for `FileTransferViewModel` and publishes its progress. The
 * downloaded packs are added to the transfer selection through [selectFiles]; a download is refused while
 * [transferState] reports a running or paused transfer.
 */
internal class RoutingDownloadController(
    private val scope: CoroutineScope,
    private val transferState: () -> FileTransferUiState,
    private val selectFiles: (Context, List<Uri>) -> Unit,
) {
    private val _isDownloading = MutableStateFlow(false)
    val isDownloading: StateFlow<Boolean> = _isDownloading.asStateFlow()

    private val _progress = MutableStateFlow(RoutingDownloadProgressState())
    val progress: StateFlow<RoutingDownloadProgressState> = _progress.asStateFlow()

    private val _lastRequest = MutableStateFlow<RoutingDownloadRequest?>(null)
    val lastRequest: StateFlow<RoutingDownloadRequest?> = _lastRequest.asStateFlow()

    private val _lastDownloadedFiles = MutableStateFlow<List<GeneratedPhoneFile>>(emptyList())
    val lastDownloadedFiles: StateFlow<List<GeneratedPhoneFile>> = _lastDownloadedFiles.asStateFlow()

    private var downloader: BRouterTileDownloader? = null
    private var downloadJob: Job? = null

    private fun downloader(context: Context): BRouterTileDownloader =
        downloader
            ?: BRouterTileDownloader(context).also { downloader = it }

    /** Restores the last routing request from preferences when none is known yet. */
    fun restoreLastRequest(context: Context) {
        if (_lastRequest.value == null) {
            _lastRequest.value = downloader(context).getLastRequest()
        }
    }

    fun resetProgress() {
        _progress.value = RoutingDownloadProgressState()
    }

    fun cancel(context: Context) {
        val job = downloadJob
        if (job?.isActive != true) return

        _progress.value =
            _progress.value.copy(
                status = context.getString(R.string.phone_files_cancelling_routing_download),
                detail = "",
            )
        downloader?.cancelActiveDownload()
        job.cancel(CancellationException("Cancelled by user"))
    }

    @Suppress("TooGenericExceptionCaught") // A download failure of any kind is reported to the user.
    fun downloadByBbox(
        context: Context,
        bbox: String,
        appendToSelection: Boolean,
        forceRefresh: Boolean,
    ) {
        val blockedMessageRes =
            generatedFileJobBlockedMessageRes(
                isAlreadyRunning = _isDownloading.value,
                transferState = transferState(),
                alreadyRunningMessageRes = R.string.phone_files_routing_download_already_running,
            )
        if (blockedMessageRes != null) {
            Toast.makeText(context, context.getString(blockedMessageRes), Toast.LENGTH_SHORT).show()
            return
        }

        val appContext = context.applicationContext
        downloadJob =
            scope.launch {
                _isDownloading.value = true
                _lastDownloadedFiles.value = emptyList()
                _progress.value =
                    RoutingDownloadProgressState(
                        isRunning = true,
                        progressPercent = 0,
                        status = context.getString(R.string.phone_files_preparing_routing_packs),
                    )
                try {
                    val downloader = downloader(appContext)
                    val result =
                        withContext(Dispatchers.IO) {
                            downloader.downloadForBbox(
                                bboxInput = bbox,
                                reportProgress = { percent, status, detail ->
                                    _progress.value =
                                        _progress.value.copy(
                                            progressPercent = percent.coerceIn(0, 100),
                                            status = status,
                                            detail = detail,
                                        )
                                },
                                forceRefresh = forceRefresh,
                                includeFileUris = true,
                            )
                        }

                    _lastRequest.value = downloader.getLastRequest()
                    publishDownloaded(context, result, appendToSelection, forceRefresh)
                } catch (ignored: CancellationException) {
                    publishFailure(
                        context = context,
                        message = context.getString(R.string.phone_files_routing_download_cancelled),
                        cancelled = true,
                    )
                } catch (t: Throwable) {
                    val message =
                        t.localizedMessage?.takeIf { it.isNotBlank() }
                            ?: context.getString(R.string.phone_files_routing_download_failed)
                    publishFailure(context = context, message = message, cancelled = false)
                } finally {
                    _isDownloading.value = false
                    downloadJob = null
                }
            }
    }

    fun refreshLast(
        context: Context,
        appendToSelection: Boolean,
    ) {
        val appContext = context.applicationContext
        val lastRequest = downloader(appContext).getLastRequest()
        if (lastRequest == null || lastRequest.bbox.isBlank()) {
            _lastRequest.value = null
            Toast
                .makeText(
                    appContext,
                    context.getString(R.string.phone_files_no_previous_routing_download_found),
                    Toast.LENGTH_SHORT,
                ).show()
            return
        }
        _lastRequest.value = lastRequest
        downloadByBbox(
            context = context,
            bbox = lastRequest.bbox,
            appendToSelection = appendToSelection,
            forceRefresh = true,
        )
    }

    private fun publishDownloaded(
        context: Context,
        result: RoutingTileDownloadResult,
        appendToSelection: Boolean,
        forceRefresh: Boolean,
    ) {
        val appContext = context.applicationContext
        _progress.value =
            _progress.value.copy(
                progressPercent = 95,
                status =
                    if (forceRefresh) {
                        context.getString(R.string.phone_files_refreshing_selected_routing_packs)
                    } else {
                        context.getString(R.string.phone_files_adding_routing_packs_to_selected_files)
                    },
                detail = "",
            )

        val existing = if (appendToSelection) transferState().selectedFileUris else emptyList()
        selectFiles(appContext, mergedSelection(existing, result.tileUris))

        val message =
            routingDownloadResultMessage(result, forceRefresh).joinToString(separator = "") { part ->
                when (part.args.size) {
                    0 -> context.getString(part.resId)
                    1 -> context.getString(part.resId, part.args[0])
                    else -> context.getString(part.resId, part.args[0], part.args[1])
                }
            }

        _lastDownloadedFiles.value =
            result.tileUris.zip(result.availableTileNames).map { (uri, name) ->
                GeneratedPhoneFile(uri = uri, fileName = name)
            }
        _progress.value =
            _progress.value.copy(
                isRunning = false,
                progressPercent = 100,
                status = context.getString(R.string.phone_files_routing_packs_ready),
                detail = "",
                completed = true,
                success = true,
                message = message,
            )
        Toast.makeText(appContext, message, Toast.LENGTH_LONG).show()
    }

    /** A cancelled download also shows "Cancelled." as its status and a short toast; a failure keeps its status. */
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
                detail = "",
                message = message,
            )
        Toast
            .makeText(
                context.applicationContext,
                message,
                if (cancelled) Toast.LENGTH_SHORT else Toast.LENGTH_LONG,
            ).show()
    }
}
