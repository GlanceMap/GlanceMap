package com.glancemap.glancemapcompanionapp.library

import com.glancemap.glancemapcompanionapp.brouter.BRouterTileMath
import com.glancemap.glancemapcompanionapp.brouter.RoutingBBox
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMap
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
)

internal fun phoneLibraryMapFileStamp(file: File): String = "${file.length()}:${file.lastModified()}"

internal enum class PhoneLibraryMapDataStatus {
    READY,
    PARTIAL,
    MISSING,
    NOT_REQUIRED,
    UNKNOWN,
}

internal fun phoneLibraryMapDataStatus(
    required: Int?,
    available: Int,
): PhoneLibraryMapDataStatus =
    when {
        required == null -> PhoneLibraryMapDataStatus.UNKNOWN
        required == 0 -> PhoneLibraryMapDataStatus.NOT_REQUIRED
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

internal fun readLibraryMapBounds(map: PhoneOfflineMap): BoundingBox? =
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
    return PhoneLibraryMapCoverage(
        bounds,
        requiredElevation.size,
        requiredElevation.count(elevation::contains),
        requiredRouting.size,
        requiredRouting.count { it.uppercase(Locale.ROOT) in routing },
    )
}
