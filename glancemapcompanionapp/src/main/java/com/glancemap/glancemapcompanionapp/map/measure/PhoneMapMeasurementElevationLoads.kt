package com.glancemap.glancemapcompanionapp.map.measure

import com.glancemap.glancemapcompanionapp.map.terrain.PhoneOnlineDemTileId
import com.glancemap.glancemapcompanionapp.map.terrain.PhoneOnlineElevationRepository
import com.glancemap.glancemapcompanionapp.map.terrain.phoneOnlineDemPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * The online DEM downloads for the measured end points that have no offline height. Each tile's download runs in
 * [scope], not in the reading that asked for it, so moving an end point within its tile lets the download finish
 * into the tile cache instead of starting again. A tile no end point needs any more is cancelled.
 */
internal class PhoneMapMeasurementElevationLoads(
    private val scope: CoroutineScope,
    private val online: PhoneOnlineElevationRepository,
) {
    private val loads = mutableMapOf<PhoneOnlineDemTileId, Job>()

    /** Keeps downloading the tiles under [points] and cancels the others. */
    fun keep(points: List<PhoneMapCoordinate>) {
        val tiles = points.mapNotNull { phoneOnlineDemPoint(it)?.tile }.toSet()
        (loads.keys - tiles).forEach { tile -> loads.remove(tile)?.cancel() }
        tiles.forEach { tile ->
            if (loads[tile]?.isActive != true) loads[tile] = scope.launch { online.preload(listOf(tile)) }
        }
    }

    /** The online height at [point], sharing the tile download [keep] started. */
    suspend fun elevationAt(point: PhoneMapCoordinate): Double? = online.elevationAt(point)
}
