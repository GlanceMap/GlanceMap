package com.glancemap.glancemapcompanionapp.map.offline.bundle

import android.content.Context
import com.glancemap.glancemapcompanionapp.brouter.BRouterTileMath
import com.glancemap.glancemapcompanionapp.brouter.RoutingBBox
import com.glancemap.glancemapcompanionapp.map.storage.PhoneOfflineStorage
import com.glancemap.glancemapcompanionapp.map.terrain.phoneDemTileIdsForBounds
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.mapsforge.core.model.BoundingBox
import java.io.File

internal sealed interface PhoneMapDataUpdateState {
    data object Idle : PhoneMapDataUpdateState

    data class Checking(
        val checked: Int,
        val total: Int,
    ) : PhoneMapDataUpdateState

    data class Done(
        val result: PhoneMapDataUpdateResult,
    ) : PhoneMapDataUpdateState
}

/**
 * "Check for updates" in one map's data dialog. It only runs when asked, can be stopped, and never downloads:
 * the dialog turns its result into a download of the changed files.
 */
internal class PhoneMapDataUpdates(
    private val scope: CoroutineScope,
    private val checker: PhoneMapDataUpdateChecker,
    private val files: (BoundingBox, PhoneOfflineDemSource) -> List<PhoneMapDataUpdateFile>,
    private val stopRequests: () -> Unit = {},
    private val io: CoroutineDispatcher = Dispatchers.IO,
) {
    private val mutableState = MutableStateFlow<PhoneMapDataUpdateState>(PhoneMapDataUpdateState.Idle)
    val state: StateFlow<PhoneMapDataUpdateState> = mutableState.asStateFlow()
    private var job: Job? = null

    fun check(
        bounds: BoundingBox,
        source: PhoneOfflineDemSource,
    ) {
        job?.cancel()
        mutableState.value = PhoneMapDataUpdateState.Checking(0, 0)
        job =
            scope.launch {
                val result =
                    withContext(io) {
                        checker.check(files(bounds, source)) { checked, total ->
                            mutableState.value = PhoneMapDataUpdateState.Checking(checked, total)
                        }
                    }
                mutableState.value = PhoneMapDataUpdateState.Done(result)
            }
    }

    /** Stops a running check and forgets the result; requests already sent are disconnected. */
    fun cancel() {
        job?.let { running ->
            running.cancel()
            stopRequests()
        }
        job = null
        mutableState.value = PhoneMapDataUpdateState.Idle
    }

    companion object {
        fun create(
            context: Context,
            scope: CoroutineScope,
        ): PhoneMapDataUpdates {
            // Its own client, so stopping a check never disconnects a running download.
            val http = PhoneOfflineBundleHttpClient(context)
            val storage = PhoneOfflineStorage(context)
            val unavailable = PhoneOfflineUnavailableTiles.create(context)
            return PhoneMapDataUpdates(
                scope = scope,
                checker =
                    PhoneMapDataUpdateChecker(
                        http::fetchRemoteMetadataOrNull,
                        PhoneOfflineRemoteFileRecords.create(context),
                    ),
                files = { bounds, source ->
                    phoneMapDataUpdateFiles(
                        PhoneMapDataUpdateArea(bounds, source),
                        storage.elevationDirectory(),
                        storage.routingDirectory(),
                        unavailable,
                    )
                },
                stopRequests = http::cancelActiveConnections,
            )
        }
    }
}

internal data class PhoneMapDataUpdateArea(
    val bounds: BoundingBox,
    val source: PhoneOfflineDemSource,
)

/**
 * The files a check asks about: tiles and routing files on the phone, and those the servers did not have, which
 * the check asks about again. Files never downloaded are left to the normal download.
 */
internal fun phoneMapDataUpdateFiles(
    area: PhoneMapDataUpdateArea,
    elevationDirectory: File,
    routingDirectory: File,
    unavailable: PhoneOfflineUnavailableTiles,
): List<PhoneMapDataUpdateFile> {
    val source = area.source
    val unavailableDem = unavailable.dem(source)
    val unavailableRouting = unavailable.routing()
    val elevation =
        phoneDemTileIdsForBounds(area.bounds)
            .map { tileId ->
                PhoneMapDataUpdateFile(
                    kind = PhoneMapDataFileKind.ELEVATION,
                    id = tileId,
                    request = PhoneOfflineRemoteFileRequest(source.remoteUrl(tileId), source.remoteFileName(tileId)),
                    local = phoneOfflineDemFile(elevationDirectory, source, tileId),
                )
            }.filter { it.local.isFile || it.id in unavailableDem }
    val routing =
        BRouterTileMath
            .tileFileNamesForBbox(area.bounds.toRoutingBBox())
            .map { name ->
                PhoneMapDataUpdateFile(
                    kind = PhoneMapDataFileKind.ROUTING,
                    id = name,
                    request = PhoneOfflineRemoteFileRequest("$BROUTER_SEGMENTS_BASE_URL/$name", name),
                    local = File(routingDirectory, name),
                )
            }.filter { it.local.isFile || it.id in unavailableRouting }
    return elevation + routing
}

private fun BoundingBox.toRoutingBBox(): RoutingBBox = RoutingBBox(minLongitude, minLatitude, maxLongitude, maxLatitude)
