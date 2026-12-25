package com.glancemap.glancemapwearos.presentation.features.maps

import org.mapsforge.core.graphics.TileBitmap
import org.mapsforge.core.model.Tile
import org.mapsforge.map.datastore.MapReadResult
import org.mapsforge.map.layer.cache.TileCache
import org.mapsforge.map.layer.queue.Job
import org.mapsforge.map.reader.MapFile
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * Saves only tiles whose shading is complete. Mapsforge also saves a tile whose shading failed or was
 * interrupted, and an unshaded square would then come back from storage for good.
 *
 * An incomplete tile is asked for again once its shading may be tried again, when the map is next drawn.
 */
internal class WearHillshadeTileCache(
    private val cache: TileCache,
    private val failures: WearHillshadeFailures,
) : TileCache by cache {
    private val failuresAtStart = ThreadLocal<Int>()
    private val incomplete = ConcurrentHashMap.newKeySet<String>()

    @Volatile
    private var isStopped = false

    /** Mapsforge draws a tile and hands it to [put] on one thread. */
    fun onTileStarted(tile: Tile) = failuresAtStart.set(failures.count(tile))

    /** Called before Mapsforge interrupts the tiles being drawn, which it still hands to [put]. */
    fun stopSaving() {
        isStopped = true
    }

    override fun containsKey(key: Job): Boolean {
        val isWaiting = key.key in incomplete && failures.isWaiting(key.tile)
        return isWaiting || cache.containsKey(key)
    }

    override fun put(
        key: Job,
        bitmap: TileBitmap,
    ) {
        val before = failuresAtStart.get()
        failuresAtStart.remove()
        if (isStopped) return
        if (before != null && failures.count(key.tile) != before) {
            incomplete += key.key
        } else {
            incomplete -= key.key
            cache.put(key, bitmap)
        }
    }
}

/** Mapsforge reads the map once for each tile it draws, before the shading. */
internal class WearHillshadeMapFile(
    file: File,
    private val onTileStarted: (Tile) -> Unit,
) : MapFile(file) {
    override fun readMapData(tile: Tile): MapReadResult? {
        onTileStarted(tile)
        return super.readMapData(tile)
    }
}
