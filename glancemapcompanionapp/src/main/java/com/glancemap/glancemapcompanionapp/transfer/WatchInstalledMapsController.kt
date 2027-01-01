package com.glancemap.glancemapcompanionapp.transfer

import android.content.Context
import android.widget.Toast
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.transfer.WatchInstalledMapsRequester
import com.glancemap.glancemapcompanionapp.transfer.service.FileTransferService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What to forget about the selected watch's maps after the selected watch or its reachability changed. */
internal data class WatchMapsReset(
    val clearStatusMessage: Boolean,
    val clearMaps: Boolean,
)

/**
 * A new selected watch forgets both its maps and the status message; the same watch becoming reachable only forgets
 * the message, and becoming unreachable forgets both.
 */
internal fun watchMapsResetFor(
    previousWatchId: String?,
    previousReachable: Boolean,
    currentWatchId: String?,
    currentReachable: Boolean,
): WatchMapsReset {
    val selectedChanged = currentWatchId != previousWatchId
    val reachabilityChanged = currentReachable != previousReachable
    return WatchMapsReset(
        clearStatusMessage = selectedChanged || reachabilityChanged,
        clearMaps = selectedChanged || (reachabilityChanged && !currentReachable),
    )
}

/** Maps with a bounding box, by file name ignoring case. */
internal fun sortedInstalledMaps(maps: List<WatchInstalledMap>): List<WatchInstalledMap> =
    maps
        .filter { it.bbox.isNotBlank() }
        .sortedBy { it.fileName.lowercase() }

/** Coverage areas with a bounding box, by kind and then file name ignoring case. */
internal fun sortedCoverageAreas(areas: List<WatchInstalledCoverageArea>): List<WatchInstalledCoverageArea> =
    areas
        .filter { it.bbox.isNotBlank() }
        .sortedWith(
            compareBy<WatchInstalledCoverageArea> { it.kind.name }
                .thenBy { it.fileName.lowercase() },
        )

/** Asks the wanted watch, and again when another one is wanted by the time it answers. Null when none is wanted. */
internal suspend fun <T> answerOfWantedWatch(
    wantedWatchId: () -> String?,
    request: suspend (String) -> T,
): T? {
    while (true) {
        val watchId = wantedWatchId() ?: return null
        val answer = request(watchId)
        if (watchId == wantedWatchId()) return answer
    }
}

/**
 * Lists the maps and coverage areas installed on the selected watch for `FileTransferViewModel`. A refresh asked for
 * before the transfer service is bound is remembered in [pendingRefresh] and run once it binds.
 */
internal class WatchInstalledMapsController(
    private val scope: CoroutineScope,
) {
    private val _maps = MutableStateFlow<List<WatchInstalledMap>>(emptyList())
    val maps: StateFlow<List<WatchInstalledMap>> = _maps.asStateFlow()

    private val _coverageAreas = MutableStateFlow<List<WatchInstalledCoverageArea>>(emptyList())
    val coverageAreas: StateFlow<List<WatchInstalledCoverageArea>> = _coverageAreas.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    var pendingRefresh = false
        private set

    /** The watch to show the maps of; it can change while another one is still answering. */
    private var requestedWatchId: String? = null

    fun clear() {
        _maps.value = emptyList()
        _coverageAreas.value = emptyList()
        _statusMessage.value = null
    }

    fun apply(reset: WatchMapsReset) {
        if (reset.clearStatusMessage) {
            _statusMessage.value = null
        }
        if (reset.clearMaps) {
            clearMaps()
        }
    }

    /**
     * Asks [service] (null while the transfer service is not bound) for the maps of [transferState]'s selected watch.
     */
    fun refresh(
        context: Context,
        transferState: FileTransferUiState,
        service: FileTransferService?,
        showToastIfUnavailable: Boolean,
    ) {
        val selectedWatch = transferState.selectedWatch
        requestedWatchId = null
        when {
            selectedWatch == null -> {
                pendingRefresh = false
                clear()
            }
            !isSelectedWatchReachable(selectedWatch, transferState.availableWatches) -> {
                pendingRefresh = false
                clearMaps()
                val message = selectedWatchDisconnectedStatusMessage(context::getString)
                _statusMessage.value = message
                if (showToastIfUnavailable) {
                    Toast.makeText(context.applicationContext, message, Toast.LENGTH_SHORT).show()
                }
            }
            service == null -> {
                pendingRefresh = true
                if (showToastIfUnavailable) {
                    Toast
                        .makeText(
                            context,
                            context.getString(R.string.phone_files_connect_to_watch_first),
                            Toast.LENGTH_SHORT,
                        ).show()
                }
            }
            else -> {
                pendingRefresh = false
                requestedWatchId = selectedWatch.id
                if (!_isLoading.value) {
                    scope.launch { load(context, service) }
                }
            }
        }
    }

    @Suppress("TooGenericExceptionCaught") // Any failure to list the watch maps is shown as a status message.
    private suspend fun load(
        context: Context,
        service: FileTransferService,
    ) {
        _isLoading.value = true
        _statusMessage.value = null
        try {
            val result =
                answerOfWantedWatch(wantedWatchId = { requestedWatchId }) { watchId ->
                    withContext(Dispatchers.IO) { service.requestInstalledMaps(watchId) }
                }
            result?.let { show(context, it) }
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (e: Exception) {
            showError(context, e)
        } finally {
            _isLoading.value = false
        }
    }

    private fun show(
        context: Context,
        result: WatchInstalledMapsRequester.Result,
    ) {
        when (result) {
            is WatchInstalledMapsRequester.Result.Success -> {
                _maps.value = sortedInstalledMaps(result.maps)
                _coverageAreas.value = sortedCoverageAreas(result.coverageAreas)
            }

            is WatchInstalledMapsRequester.Result.Timeout -> {
                clearMaps()
                _statusMessage.value = selectedWatchTimeoutStatusMessage(context::getString)
            }

            is WatchInstalledMapsRequester.Result.Error -> showError(context, result.exception)
        }
    }

    private fun showError(
        context: Context,
        error: Throwable,
    ) {
        clearMaps()
        val message = normalizeWatchMapsStatusMessage(context::getString, error)
        _statusMessage.value = message
        Toast
            .makeText(
                context.applicationContext,
                message,
                Toast.LENGTH_SHORT,
            ).show()
    }

    private fun clearMaps() {
        _maps.value = emptyList()
        _coverageAreas.value = emptyList()
    }
}
