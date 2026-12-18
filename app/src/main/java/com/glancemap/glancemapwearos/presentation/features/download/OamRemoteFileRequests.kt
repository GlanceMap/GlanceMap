package com.glancemap.glancemapwearos.presentation.features.download

import java.io.File

private const val OAM_REMOTE_BROUTER_SEGMENTS_BASE_URL = "https://brouter.de/brouter/segments4"

/** One remote file of an OAM bundle: its download URL and the file name it is stored under. */
internal data class RemoteFileRequest(
    val url: String,
    val fileName: String,
)

internal fun buildRemoteFileRequestsForBundle(
    area: OamDownloadArea,
    bundle: OamInstalledBundle,
    demRemoteFileRequest: (String) -> RemoteFileRequest,
    shouldSkipKnownMissingDemTile: (String) -> Boolean = { false },
): List<RemoteFileRequest> =
    buildList {
        if (bundle.mapFileName != null) {
            add(
                RemoteFileRequest(
                    url = area.mapZipUrl,
                    fileName = oamRemoteFileName(area.mapZipUrl),
                ),
            )
        }
        if (bundle.poiFileName != null) {
            add(
                RemoteFileRequest(
                    url = area.poiZipUrl,
                    fileName = oamRemoteFileName(area.poiZipUrl),
                ),
            )
        }
        bundle.routingFileNames.forEach { fileName ->
            val safeName = File(fileName).name
            add(
                RemoteFileRequest(
                    url = "$OAM_REMOTE_BROUTER_SEGMENTS_BASE_URL/$safeName",
                    fileName = safeName,
                ),
            )
        }
        bundle.demTileIds
            .filterNot(shouldSkipKnownMissingDemTile)
            .forEach { tileId ->
                add(demRemoteFileRequest(tileId))
            }
    }
