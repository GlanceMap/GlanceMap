package com.glancemap.glancemapcompanionapp.map.offline

import android.content.Context
import com.glancemap.glancemapcompanionapp.map.offline.bundle.PhoneOfflineDemSource
import com.glancemap.glancemapcompanionapp.map.terrain.ContourTileCache
import com.glancemap.glancemapcompanionapp.map.terrain.PhoneElevationRepository
import java.io.File

/** Everything drawn from one set of DEM files; a new set (download, delete, other source) makes a new one. */
internal class MbtilesReliefSources(
    context: Context,
    dataKey: String,
    demSource: PhoneOfflineDemSource,
) {
    val counters = MbtilesReliefCounters()
    private val repository = PhoneElevationRepository(context)
    val contours = MbtilesContourProvider(repository, dataKey, ContourTileCache(), counters)
    val hillshade =
        MbtilesHillshadeTiles(
            directory = File(File(context.cacheDir, MBTILES_HILLSHADE_CACHE_DIRECTORY), dataKey),
            repository = repository,
            // About one DEM tile pixel per DEM sample: 3" data at zoom 11, 1" data at zoom 12; enlarged beyond.
            maxZoom = if (demSource == PhoneOfflineDemSource.DETAILED) 12 else 11,
        )
    val hillshadeLayers = MbtilesHillshadeLayers()
}
