package com.glancemap.glancemapcompanionapp.transfer

import android.content.Context
import android.net.Uri
import android.util.Log
import android.widget.Toast
import com.glancemap.glancemapcompanionapp.FileTransferUiState
import com.glancemap.glancemapcompanionapp.PreparedUriSelection
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.prepareSelectedUrisForTransfer
import com.glancemap.glancemapcompanionapp.refuges.GpxWaypointPoiImporter
import com.glancemap.glancemapcompanionapp.refuges.MAX_GEOJSON_IMPORT_BYTES
import com.glancemap.glancemapcompanionapp.refuges.RefugesGeoJsonPoiImporter
import com.glancemap.glancemapcompanionapp.transfer.service.FileTransferService
import com.glancemap.glancemapcompanionapp.transfer.service.internal.FileItem
import com.glancemap.glancemapcompanionapp.transfer.service.internal.SelectionRequestState
import com.glancemap.glancemapcompanionapp.transfer.service.internal.prepareSelectionMetadata
import com.glancemap.glancemapcompanionapp.transfer.util.TransferUtils
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val MAX_GPX_WAYPOINT_IMPORT_BYTES = 12L * 1024L * 1024L // 12MB

private data class SelectedFilesPublication(
    val items: List<FileItem>,
    val skippedCount: Int,
)

private data class PreparedFilesSelection(
    val publication: SelectedFilesPublication,
    val preparedUris: PreparedUriSelection,
)

/**
 * Prepares picked files for `FileTransferViewModel` (GeoJSON and waypoint GPX conversion, names, sizes) and hands
 * the latest selection to the transfer service. Only the newest request is published; one prepared before the
 * service binds is kept and applied by [applyPendingSelection].
 *
 * @param service the transfer service while the view model holds a reference to it, bound or not
 * @param isBound whether the view model is currently bound to [service]
 * @param transferState the view model's last copy of the service state, used while no service is known
 */
internal class TransferSelectionController(
    private val scope: CoroutineScope,
    private val service: () -> FileTransferService?,
    private val isBound: () -> Boolean,
    private val transferState: () -> FileTransferUiState,
    private val refugesImporter: (Context) -> RefugesGeoJsonPoiImporter,
) {
    private val selectionRequestState = SelectionRequestState<SelectedFilesPublication>()
    private var selectionPreparationJob: Job? = null
    private var gpxWaypointPoiImporter: GpxWaypointPoiImporter? = null

    fun isTransferInProgress(): Boolean =
        service()
            ?.uiState
            ?.value
            ?.isTransferring ?: transferState().isTransferring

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
        prepareAndPublish(context, uris)
    }

    /**
     * Starts preparing [uris] as the newest selection, replacing any preparation still running. [beforeLaunch] runs
     * after the older preparation is cancelled and before the new one starts; [onPublished] gets the selected URIs
     * once they reached the service or were buffered for it.
     */
    fun prepareAndPublish(
        context: Context,
        uris: List<Uri>,
        extractGpxWaypoints: Boolean = true,
        beforeLaunch: () -> Unit = {},
        onPublished: (List<Uri>) -> Unit = {},
    ) {
        val requestId = selectionRequestState.beginRequest()
        selectionPreparationJob?.cancel()
        beforeLaunch()
        val appContext = context.applicationContext
        selectionPreparationJob =
            scope.launch {
                prepareAndPublishSelectedFiles(appContext, uris, requestId, extractGpxWaypoints, onPublished)
            }
    }

    private suspend fun prepareAndPublishSelectedFiles(
        appContext: Context,
        uris: List<Uri>,
        requestId: Long,
        extractGpxWaypoints: Boolean,
        onPublished: (List<Uri>) -> Unit,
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
                    refugesImporter = refugesImporter(appContext),
                    gpxWaypointPoiImporter = gpxWaypointPoiImporter(appContext),
                    maxGeoJsonImportBytes = MAX_GEOJSON_IMPORT_BYTES,
                    // No GPX text is read for waypoints the user chose to leave out.
                    maxGpxWaypointImportBytes = if (extractGpxWaypoints) MAX_GPX_WAYPOINT_IMPORT_BYTES else 0L,
                )
            PreparedFilesSelection(
                publication = selectedFilesPublication(appContext, preparedUris.uris),
                preparedUris = preparedUris,
            )
        }

    /** Selects existing files as they are, without importing or transforming them; see `selectFilesForTransfer`. */
    fun selectWithoutImport(
        context: Context,
        uris: List<Uri>,
    ) {
        if (transferState().isTransferring) {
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
            scope.launch {
                val result =
                    runCatching {
                        withContext(Dispatchers.IO) { selectedFilesPublication(appContext, uris) }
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

    private fun deliverSelectedFiles(
        requestId: Long,
        publication: SelectedFilesPublication,
    ) {
        if (!selectionRequestState.isCurrent(requestId)) return
        val service = service()
        if (isBound() && service != null) {
            service.loadSelectedFiles(
                items = publication.items,
                skippedCount = publication.skippedCount,
            )
        } else {
            selectionRequestState.storePending(requestId, publication)
            Log.d("FileTransferVM", "Service not ready. Buffering prepared file selection.")
        }
    }

    /** Applies the latest prepared selection after delayed binding, unless the service is already transferring. */
    fun applyPendingSelection(boundService: FileTransferService) {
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
    }

    /** Forgets every selection request and stops the one being prepared. */
    fun invalidate() {
        selectionRequestState.invalidate()
        selectionPreparationJob?.cancel()
        selectionPreparationJob = null
    }

    private fun gpxWaypointPoiImporter(context: Context): GpxWaypointPoiImporter =
        gpxWaypointPoiImporter
            ?: GpxWaypointPoiImporter(context).also { gpxWaypointPoiImporter = it }
}

private suspend fun selectedFilesPublication(
    appContext: Context,
    uris: List<Uri>,
): SelectedFilesPublication {
    val metadata =
        prepareSelectionMetadata(uris) { uri ->
            TransferUtils.getTransferFileDetails(appContext, uri)
        }
    return SelectedFilesPublication(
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
