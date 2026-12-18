package com.glancemap.glancemapwearos.presentation.features.maps

import android.content.Context
import com.glancemap.glancemapwearos.core.maps.Dem3CoverageUtils
import com.glancemap.glancemapwearos.core.maps.DemSignatureStore
import com.glancemap.glancemapwearos.core.maps.DemSource
import com.glancemap.glancemapwearos.core.maps.GeoBounds
import com.glancemap.glancemapwearos.core.routing.isRoutingSegmentFileName
import com.glancemap.glancemapwearos.core.routing.routingSegmentBounds
import com.glancemap.glancemapwearos.core.routing.routingSegmentPartFile
import com.glancemap.glancemapwearos.core.routing.routingSegmentsDir
import java.io.File
import java.util.Locale

// Map, routing-pack and DEM-tile file states, and listing or deleting routing packs and DEM tiles on disk.

data class MapFileState(
    val name: String,
    val path: String,
    val bounds: GeoBounds? = null,
    val demCoverageKnown: Boolean = false,
    val demRequiredTiles: Int = 0,
    val demAvailableTiles: Int = 0,
    val demReady: Boolean = false,
    val demCombinedCoverageKnown: Boolean = false,
    val demCombinedRequiredTiles: Int = 0,
    val demCombinedAvailableTiles: Int = 0,
    val demDetailedAvailableTiles: Int = 0,
    val demStandardAvailableTiles: Int = 0,
    val routingCoverageKnown: Boolean = false,
    val routingRequiredSegments: Int = 0,
    val routingAvailableSegments: Int = 0,
    val routingReady: Boolean = false,
)

data class RoutingPackFileState(
    val name: String,
    val path: String,
    val sizeBytes: Long,
    val modifiedAtMillis: Long,
    val bounds: GeoBounds? = null,
)

data class DemTileFileState(
    val name: String,
    val path: String,
    val sizeBytes: Long,
    val source: DemSource,
)

private fun isDemTileFileName(name: String): Boolean {
    val lower = name.lowercase(Locale.ROOT)
    return lower.endsWith(".hgt") ||
        lower.endsWith(".hgt.zip") ||
        lower.endsWith(".hgt.gz") ||
        lower.endsWith(".hgt.missing")
}

internal fun listRoutingPackFiles(context: Context): List<RoutingPackFileState> =
    routingSegmentsDir(context)
        .listFiles()
        ?.asSequence()
        ?.filter { it.isFile && isRoutingSegmentFileName(it.name) }
        ?.sortedBy { it.name.lowercase() }
        ?.map { file ->
            RoutingPackFileState(
                name = file.name,
                path = file.absolutePath,
                sizeBytes = file.length(),
                modifiedAtMillis = file.lastModified(),
                bounds = routingSegmentBounds(file.name),
            )
        }?.toList()
        .orEmpty()

internal fun listDemTileFiles(context: Context): List<DemTileFileState> =
    DemSource.entries
        .flatMap { source ->
            val root = Dem3CoverageUtils.demRootDir(context, source)
            root
                .walkTopDown()
                .maxDepth(3)
                .filter { it.isFile && isDemTileFileName(it.name) }
                .map { file ->
                    DemTileFileState(
                        name = file.name,
                        path = file.absolutePath,
                        sizeBytes = file.length(),
                        source = source,
                    )
                }.toList()
        }.sortedWith(
            compareBy<DemTileFileState> { it.source.ordinal }
                .thenBy { it.name.lowercase() },
        )

internal fun deleteRoutingPackFileOnDisk(
    context: Context,
    path: String,
) {
    val file = File(path)
    if (file.exists() && isRoutingSegmentFileName(file.name)) {
        file.delete()
        routingSegmentPartFile(context, file.name).delete()
    }
}

internal fun deleteAllRoutingPackFilesOnDisk(context: Context) {
    routingSegmentsDir(context)
        .listFiles()
        ?.filter { it.isFile && isRoutingSegmentFileName(it.name) }
        ?.forEach { file ->
            file.delete()
            routingSegmentPartFile(context, file.name).delete()
        }
}

internal fun deleteDemTileFileOnDisk(
    context: Context,
    path: String,
) {
    val file = File(path)
    if (file.exists() && isDemTileFileName(file.name)) {
        file.delete()
        File(file.parentFile, ".${file.name}.part").delete()
        DemSignatureStore.markDirty(context)
    }
}

internal fun deleteAllDemTileFilesOnDisk(
    context: Context,
    source: DemSource,
) {
    val root = Dem3CoverageUtils.demRootDir(context, source)
    root
        .walkTopDown()
        .maxDepth(3)
        .filter { it.isFile && (isDemTileFileName(it.name) || it.name.endsWith(".part")) }
        .forEach { it.delete() }
    DemSignatureStore.markDirty(context)
}
