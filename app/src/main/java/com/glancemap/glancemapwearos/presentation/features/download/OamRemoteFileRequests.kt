package com.glancemap.glancemapwearos.presentation.features.download

import com.glancemap.trailcore.dem.isCurrentMapterhornHgt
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
        // Elevation files are built from Mapterhorn and have no server copy: see outdatedDemFileNames.
    }

/**
 * Elevation files of [bundle] on the watch that were downloaded before the switch to Mapterhorn (no source marker in
 * the file), which "Check for updates" offers to rebuild. Files built by the current converter, on the watch or the
 * phone, count as up to date; tiles without a file are left to the normal download.
 */
internal fun outdatedDemFileNames(
    bundle: OamInstalledBundle,
    fileFor: (tileId: String) -> File,
): List<String> =
    bundle.demTileIds
        .map(fileFor)
        .filter { file -> file.isFile && !isCurrentMapterhornHgt(file) }
        .map { it.name }

/** The file at [url] is still being unpacked, so the version on the watch is the one [installed] recorded. */
internal fun Collection<OamRemoteFileMetadata>.withInstalledVersionOf(
    url: String,
    installed: OamInstalledBundle?,
): List<OamRemoteFileMetadata> = filterNot { it.url == url } + installed?.remoteFiles.orEmpty().filter { it.url == url }
