package com.glancemap.glancemapwearos.presentation.features.maps

import android.content.Context
import android.util.Log
import com.glancemap.glancemapwearos.core.maps.Dem3CoverageUtils
import com.glancemap.glancemapwearos.core.maps.DemSource
import com.glancemap.glancemapwearos.core.maps.GeoBounds
import com.glancemap.glancemapwearos.core.maps.geoBoundsOrNull
import com.glancemap.glancemapwearos.core.routing.RoutingCoverageUtils
import org.mapsforge.map.reader.MapFile
import java.io.File

// Builds a map file's list state: its bounds and how much terrain and routing data covers it.

private fun readMapBounds(file: File): GeoBounds? =
    runCatching {
        val map = MapFile(file)
        val bbox =
            try {
                map.boundingBox()
            } finally {
                runCatching { map.close() }
            }
        geoBoundsOrNull(
            minLat = bbox.minLatitude,
            maxLat = bbox.maxLatitude,
            minLon = bbox.minLongitude,
            maxLon = bbox.maxLongitude,
        )
    }.onFailure { error ->
        Log.w("MapViewModel", "Failed reading map bounds for ${file.absolutePath}", error)
    }.getOrNull()

internal fun buildMapFileState(
    context: Context,
    file: File,
    demSource: DemSource,
): MapFileState {
    // Download status must represent the selected quality only. Runtime consumers use
    // readFallbackOrder(), but treating Standard as "Detailed ready" here would turn the map
    // icon green and prevent the user from downloading the selected Detailed terrain.
    val coverage =
        Dem3CoverageUtils.coverageForMap(context, file, sources = listOf(demSource))
    val detailedCoverage =
        Dem3CoverageUtils.coverageForMap(context, file, sources = listOf(DemSource.MAPZEN_SKADI_1S))
    val standardCoverage =
        Dem3CoverageUtils.coverageForMap(context, file, sources = listOf(DemSource.MAPSFORGE_DEM3))
    val combinedCoverage =
        Dem3CoverageUtils.coverageForMap(context, file, sources = DemSource.LOAD_PRIORITY)
    val routingCoverage = RoutingCoverageUtils.coverageForMap(context, file)

    return MapFileState(
        name = file.name,
        path = file.absolutePath,
        bounds = readMapBounds(file),
        demCoverageKnown = coverage.isCoverageKnown,
        demRequiredTiles = coverage.requiredTiles,
        demAvailableTiles = coverage.availableTiles,
        demReady = coverage.isReady,
        demCombinedCoverageKnown = combinedCoverage.isCoverageKnown,
        demCombinedRequiredTiles = combinedCoverage.requiredTiles,
        demCombinedAvailableTiles = combinedCoverage.availableTiles,
        demDetailedAvailableTiles = detailedCoverage.availableTiles,
        demStandardAvailableTiles = standardCoverage.availableTiles,
        routingCoverageKnown = routingCoverage.isCoverageKnown,
        routingRequiredSegments = routingCoverage.requiredSegments,
        routingAvailableSegments = routingCoverage.availableSegments,
        routingReady = routingCoverage.isReady,
    )
}

private fun buildLightMapFileState(file: File): MapFileState =
    MapFileState(
        name = file.name,
        path = file.absolutePath,
    )

internal fun buildInitialMapFileState(
    file: File,
    previous: MapFileState?,
    preserveExistingCoverage: Boolean,
): MapFileState =
    if (preserveExistingCoverage && previous != null) {
        previous.copy(
            name = file.name,
            path = file.absolutePath,
        )
    } else {
        buildLightMapFileState(file)
    }
