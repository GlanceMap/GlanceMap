package com.glancemap.glancemapcompanionapp.map.offline.bundle

import com.glancemap.trailcore.oam.OamDownloadArea
import org.mapsforge.core.model.BoundingBox
import java.io.File
import java.util.Locale

internal const val BROUTER_SEGMENTS_BASE_URL = "https://brouter.de/brouter/segments4"

internal data class PhoneOfflineRemoteFileRequest(
    val url: String,
    val fileName: String,
)

internal fun buildPhoneOfflineRemoteFileRequestsForBundle(
    area: OamDownloadArea,
    bundle: PhoneInstalledBundle,
): List<PhoneOfflineRemoteFileRequest> =
    buildList {
        if (bundle.mapFileName.isNotBlank() && area.mapZipUrl.isNotBlank()) {
            add(PhoneOfflineRemoteFileRequest(area.mapZipUrl, phoneOfflineRemoteFileName(area.mapZipUrl)))
        }
        // An OpenStreetMap POI file has no server copy to compare; its refresh follows its age instead.
        if (bundle.poiFileName.isNotBlank() && area.poiZipUrl.isNotBlank() && !bundle.poiSource.isOsm) {
            add(PhoneOfflineRemoteFileRequest(area.poiZipUrl, phoneOfflineRemoteFileName(area.poiZipUrl)))
        }
        bundle.routingFileNames.forEach { fileName ->
            val safeName = File(fileName).name
            add(PhoneOfflineRemoteFileRequest("$BROUTER_SEGMENTS_BASE_URL/$safeName", safeName))
        }
        // Elevation files are built from Mapterhorn and have no server copy: see phoneOfflineOutdatedDemFileNames.
    }

/**
 * Elevation files of [bundle] downloaded before the switch to Mapterhorn (they carry no source marker), which
 * "Check for updates" offers to rebuild. Files built by the current converter count as up to date.
 */
internal fun phoneOfflineOutdatedDemFileNames(
    bundle: PhoneInstalledBundle,
    elevationRoot: File,
): List<String> =
    bundle.downloadedDemTileIds
        .filter { tileId ->
            val file = phoneOfflineDemFile(elevationRoot, bundle.demSource, tileId)
            file.isFile && !isCurrentPhoneMapterhornDem(file)
        }.map { bundle.demSource.remoteFileName(it) }

/** Maps local health findings (invalid or missing local names) to the remote file names that repair them. */
internal fun phoneOfflineBundleRepairRemoteFileNames(
    area: OamDownloadArea,
    bundle: PhoneInstalledBundle,
    localFileNames: List<String>,
): List<String> =
    localFileNames
        .map { fileName ->
            when {
                fileName == "map" || fileName.startsWith("map/") ->
                    phoneOfflineRemoteFileName(area.mapZipUrl)
                (fileName == "poi" || fileName.startsWith("poi/")) && bundle.poiSource.isOsm ->
                    File(bundle.poiFileName).name
                fileName == "poi" || fileName.startsWith("poi/") ->
                    phoneOfflineRemoteFileName(area.poiZipUrl)
                fileName == "refuges.info" ->
                    bundle.refugesInfoFileName?.let { File(it).name } ?: fileName
                fileName.uppercase(Locale.ROOT) in bundle.demTileIds.map { it.uppercase(Locale.ROOT) } ->
                    bundle.demSource.remoteFileName(fileName)
                else -> File(fileName).name
            }
        }.distinct()

internal fun phoneOfflineBundleUpdateStatus(
    repairFileNames: List<String>,
    changedFileNames: List<String>,
    unknownFileNames: List<String>,
    requestCount: Int,
    checkedFileCount: Int,
): PhoneOfflineBundleUpdateStatus =
    when {
        repairFileNames.isNotEmpty() -> PhoneOfflineBundleUpdateStatus.REPAIR_NEEDED
        changedFileNames.isNotEmpty() -> PhoneOfflineBundleUpdateStatus.UPDATE_AVAILABLE
        requestCount == 0 -> PhoneOfflineBundleUpdateStatus.UP_TO_DATE
        unknownFileNames.isNotEmpty() || checkedFileCount == 0 -> PhoneOfflineBundleUpdateStatus.UNKNOWN
        else -> PhoneOfflineBundleUpdateStatus.UP_TO_DATE
    }

/** Metadata recorded for a routing or DEM tile the remote source reported as unavailable. */
internal fun phoneOfflineUnavailableRemoteFileMetadata(
    url: String,
    fileName: String,
    httpStatusCode: Int,
): PhoneOfflineRemoteFileMetadata =
    PhoneOfflineRemoteFileMetadata(
        url = url,
        fileName = fileName,
        entityTag = null,
        lastModifiedMillis = null,
        contentLengthBytes = null,
        httpStatusCode = httpStatusCode,
    )

/** Routing tiles previously known to be unavailable that are still expected and still missing locally. */
internal fun phoneOfflineKnownUnavailableRoutingFileNames(
    existing: PhoneInstalledBundle?,
    recovery: PhoneOfflineBundleRecovery?,
    expected: List<String>,
    available: List<String>,
): List<String> =
    (existing?.unavailableRoutingFileNames.orEmpty() + recovery?.unavailableRoutingFileNames.orEmpty())
        .map { File(it).name }
        .filter { it in expected }
        .filterNot(available::contains)
        .distinct()

/**
 * DEM tiles previously known to be unavailable from [source] that are still expected and still
 * missing locally. Unavailability recorded for another DEM source is ignored.
 */
internal fun phoneOfflineKnownUnavailableDemTileIds(
    existing: PhoneInstalledBundle?,
    recovery: PhoneOfflineBundleRecovery?,
    source: PhoneOfflineDemSource,
    expected: List<String>,
    available: List<String>,
): List<String> =
    (
        existing
            ?.unavailableDemTileIds
            .orEmpty()
            .takeIf { existing?.demSource == source }
            .orEmpty() +
            recovery
                ?.unavailableDemTileIds
                .orEmpty()
                .takeIf { recovery?.demSource == source }
                .orEmpty()
    ).map { it.uppercase(Locale.ROOT) }
        .filter { it in expected }
        .filterNot(available::contains)
        .distinct()

internal fun BoundingBox.asPhoneBbox(): String =
    listOf(minLongitude, minLatitude, maxLongitude, maxLatitude)
        .joinToString(",") { value -> "%.5f".format(Locale.US, value) }
