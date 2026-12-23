package com.glancemap.glancemapcompanionapp.library

import com.glancemap.glancemapcompanionapp.brouter.BRouterTileMath
import com.glancemap.glancemapcompanionapp.brouter.RoutingBBox
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMap
import com.glancemap.glancemapcompanionapp.map.offline.bundle.PhoneOfflineDemSource
import com.glancemap.glancemapcompanionapp.map.offline.readMbtilesCoverage
import com.glancemap.glancemapcompanionapp.map.storage.PhoneOfflineStorageLocation
import com.glancemap.glancemapcompanionapp.map.terrain.phoneDemTileIdsForBounds
import org.mapsforge.core.model.BoundingBox
import org.mapsforge.map.reader.MapFile
import java.io.File
import java.util.Locale

internal data class PhoneLibraryMapCoverage(
    val bounds: BoundingBox?,
    val requiredElevationTiles: Int? = null,
    val availableElevationTiles: Int = 0,
    val requiredRoutingFiles: Int? = null,
    val availableRoutingFiles: Int = 0,
    /** Size and modification time of the map file these values were computed from. */
    val fileStamp: String? = null,
    /** Elevation as each download source sees it: the downloader only looks in that source's own folder. */
    val elevationSources: Map<PhoneOfflineDemSource, PhoneLibraryElevationSourceCoverage> = emptyMap(),
    /** Routing files brouter.de does not have that are not on the phone either. */
    val unavailableRoutingFiles: Int = 0,
)

/** Elevation tiles of one map, counted for one download source. */
internal data class PhoneLibraryElevationSourceCoverage(
    /** Usable tiles in the source's own folder, where its downloads go. */
    val inSourceFolder: Int = 0,
    /** Tiles the source's server does not have and that are not in its folder. */
    val unavailable: Int = 0,
    /** Of those, tiles not usable from any other folder either. */
    val unavailableNowhereElse: Int = 0,
    /** Usable tiles found only outside the source's folder: another source or an import. */
    val elsewhereOnly: Int = 0,
)

/** Files the download servers are known not to have, per elevation source and for routing. */
internal data class PhoneLibraryUnavailableData(
    val dem: Map<PhoneOfflineDemSource, Set<String>> = emptyMap(),
    val routing: Set<String> = emptySet(),
)

internal fun phoneLibraryMapFileStamp(file: File): String = "${file.length()}:${file.lastModified()}"

internal enum class PhoneLibraryMapDataStatus {
    READY,
    PARTIAL,
    MISSING,
    NOT_REQUIRED,
    UNKNOWN,

    /** None of the files exists at the server. */
    UNAVAILABLE,
}

/** [unavailable] files are missing at the server too, so they never keep a map from being ready. */
internal fun phoneLibraryMapDataStatus(
    required: Int?,
    available: Int,
    unavailable: Int = 0,
): PhoneLibraryMapDataStatus =
    when {
        required == null -> PhoneLibraryMapDataStatus.UNKNOWN
        required == 0 -> PhoneLibraryMapDataStatus.NOT_REQUIRED
        available == 0 && unavailable >= required -> PhoneLibraryMapDataStatus.UNAVAILABLE
        available + unavailable >= required -> PhoneLibraryMapDataStatus.READY
        available == 0 -> PhoneLibraryMapDataStatus.MISSING
        available < required -> PhoneLibraryMapDataStatus.PARTIAL
        else -> PhoneLibraryMapDataStatus.READY
    }

internal fun libraryOfflineMapItems(
    maps: List<PhoneOfflineMap>,
    storedItems: List<PhoneLibraryItem>,
): List<PhoneLibraryItem.OfflineMap> {
    val storedMaps = storedItems.filterIsInstance<PhoneLibraryItem.OfflineMap>()
    val byRevision = storedMaps.associateBy { it.map.rendererIdentity }
    val byPath = storedMaps.associateBy { it.map.selectionIdentity }
    return maps.map { map ->
        // The renderer revision includes the file key, which shared (FUSE) storage may not keep stable between
        // scans. The same path with an unchanged size and modification time is still the same map.
        val previous =
            byRevision[map.rendererIdentity]
                ?: byPath[map.selectionIdentity]?.takeIf { stored ->
                    stored.coverage?.fileStamp?.let { it == phoneLibraryMapFileStamp(map.file) } == true
                }
        PhoneLibraryItem.OfflineMap(map, previous?.sizeBytes, previous?.coverage)
    }
}

/** The area to download elevation and routing for, or null when the map does not say it. */
internal fun readLibraryMapBounds(map: PhoneOfflineMap): BoundingBox? =
    if (map.isMbtiles) {
        readMbtilesCoverage(map.file)?.let { BoundingBox(it.south, it.west, it.north, it.east) }
    } else {
        readMapsforgeBounds(map)
    }

private fun readMapsforgeBounds(map: PhoneOfflineMap): BoundingBox? =
    runCatching {
        val reader = MapFile(map.file)
        try {
            reader.boundingBox()
        } finally {
            reader.close()
        }
    }.getOrNull()

internal fun phoneLibraryMapCoverage(
    bounds: BoundingBox?,
    data: List<PhoneLibraryItem.OfflineData>,
    unavailable: PhoneLibraryUnavailableData = PhoneLibraryUnavailableData(),
): PhoneLibraryMapCoverage {
    if (bounds == null) return PhoneLibraryMapCoverage(null)
    val usable = data.filter { it.isUsable && it.coverage != null }
    val elevation =
        usable
            .filter { it.section == PhoneLibraryOfflineSection.ELEVATION }
            .map { it.title.substringBefore('.').uppercase(Locale.ROOT) }
            .toSet()
    val routing =
        usable
            .filter { it.section == PhoneLibraryOfflineSection.ROUTING }
            .map { it.title.uppercase(Locale.ROOT) }
            .toSet()
    val requiredElevation = phoneDemTileIdsForBounds(bounds)
    val requiredRouting =
        BRouterTileMath.tileFileNamesForBbox(
            RoutingBBox(bounds.minLongitude, bounds.minLatitude, bounds.maxLongitude, bounds.maxLatitude),
        )
    val unavailableRouting = unavailable.routing.map { it.uppercase(Locale.ROOT) }.toSet()
    return PhoneLibraryMapCoverage(
        bounds,
        requiredElevation.size,
        requiredElevation.count(elevation::contains),
        requiredRouting.size,
        requiredRouting.count { it.uppercase(Locale.ROOT) in routing },
        elevationSources = phoneLibraryElevationSources(requiredElevation, usable, elevation, unavailable.dem),
        unavailableRoutingFiles =
            requiredRouting
                .map { it.uppercase(Locale.ROOT) }
                .count { it in unavailableRouting && it !in routing },
    )
}

/**
 * Whether any usable elevation tile covers part of the area in [bounds], counted as the map's elevation badge counts
 * them, or null when the area is unknown. Only files of that area go through [isUsable], which may unpack them.
 */
internal fun phoneLibraryMapHasElevation(
    bounds: BoundingBox?,
    elevationDirectory: File,
    routingDirectory: File,
    isUsable: (File) -> Boolean,
): Boolean? {
    if (bounds == null) return null
    val required = phoneDemTileIdsForBounds(bounds).toSet()
    val data =
        discoverPhoneLibraryOfflineData(
            elevationDirectory,
            routingDirectory,
            bundles = emptyList(),
            location = PhoneOfflineStorageLocation.INTERNAL,
        ) { file, section ->
            section == PhoneLibraryOfflineSection.ELEVATION &&
                file.name.substringBefore('.').uppercase(Locale.ROOT) in required &&
                isUsable(file)
        }
    return phoneLibraryMapCoverage(bounds, data).availableElevationTiles > 0
}

private fun phoneLibraryElevationSources(
    required: List<String>,
    usable: List<PhoneLibraryItem.OfflineData>,
    anywhere: Set<String>,
    unavailable: Map<PhoneOfflineDemSource, Set<String>>,
): Map<PhoneOfflineDemSource, PhoneLibraryElevationSourceCoverage> {
    val paths =
        usable
            .filter { it.section == PhoneLibraryOfflineSection.ELEVATION }
            .map { it.relativePath.lowercase(Locale.ROOT) }
            .toSet()
    return PhoneOfflineDemSource.entries.associateWith { source ->
        val missingAtServer = unavailable[source].orEmpty().map { it.uppercase(Locale.ROOT) }.toSet()
        val inFolder = required.filter { tileId -> phoneLibraryDemSourcePath(source, tileId) in paths }.toSet()
        val notInFolder = required.filterNot(inFolder::contains)
        PhoneLibraryElevationSourceCoverage(
            inSourceFolder = inFolder.size,
            unavailable = notInFolder.count(missingAtServer::contains),
            unavailableNowhereElse = notInFolder.count { it in missingAtServer && it !in anywhere },
            elsewhereOnly = notInFolder.count(anywhere::contains),
        )
    }
}

/** Where a source's download puts a tile, relative to the elevation folder, as the downloader names it. */
private fun phoneLibraryDemSourcePath(
    source: PhoneOfflineDemSource,
    tileId: String,
): String {
    val id = tileId.uppercase(Locale.ROOT)
    return "${source.id}/${id.take(3)}/${source.remoteFileName(id)}".lowercase(Locale.ROOT)
}
