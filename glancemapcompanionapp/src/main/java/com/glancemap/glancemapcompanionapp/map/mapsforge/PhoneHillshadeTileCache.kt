package com.glancemap.glancemapcompanionapp.map.mapsforge

import org.mapsforge.core.graphics.TileBitmap
import org.mapsforge.core.model.Tile
import org.mapsforge.map.datastore.MapReadResult
import org.mapsforge.map.layer.cache.TileCache
import org.mapsforge.map.layer.queue.Job
import org.mapsforge.map.reader.MapFile
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlin.concurrent.thread

private const val PHONE_HILLSHADE_BUCKETS = "phone-hillshade-"

/**
 * Saved shading tiles, by version: raise it when tiles on disk must be drawn again. Version 3 leaves
 * behind tiles that were saved without their shading.
 */
internal const val PHONE_HILLSHADE_BUCKET_PREFIX = "${PHONE_HILLSHADE_BUCKETS}3-"

/** Tiles of an earlier version are never read again. */
internal fun deleteOutdatedPhoneHillshadeTiles(cacheRoot: File?) {
    thread(isDaemon = true, name = "phone-hillshade-cleanup", priority = Thread.MIN_PRIORITY) {
        outdatedPhoneHillshadeBuckets(cacheRoot).forEach { it.deleteRecursively() }
    }
}

internal fun outdatedPhoneHillshadeBuckets(cacheRoot: File?): List<File> =
    cacheRoot
        ?.listFiles { file ->
            file.isDirectory &&
                file.name.startsWith(PHONE_HILLSHADE_BUCKETS) &&
                !file.name.startsWith(PHONE_HILLSHADE_BUCKET_PREFIX)
        }.orEmpty()
        .toList()

/**
 * Saves only tiles whose shading is complete. Mapsforge also saves a tile whose shading failed or was
 * interrupted, and an unshaded square would then come back from storage for good.
 *
 * An incomplete tile is asked for again after [PHONE_HILLSHADE_RETRY_NANOS], when the map is next drawn.
 */
internal class PhoneHillshadeTileCache(
    private val cache: TileCache,
    private val failures: PhoneHillshadeFailures,
    private val nowNanos: () -> Long = System::nanoTime,
    private val isStopped: () -> Boolean,
) : TileCache by cache {
    private val failuresAtStart = ThreadLocal<Int>()
    private val retryAt = ConcurrentHashMap<String, Long>()

    /** Mapsforge draws a tile and hands it to [put] on one thread. */
    fun onTileStarted(tile: Tile) = failuresAtStart.set(failures.count(tile))

    override fun containsKey(key: Job): Boolean = cache.containsKey(key) || isWaiting(key)

    private fun isWaiting(key: Job): Boolean = retryAt[key.key]?.let { it - nowNanos() > 0L } ?: false

    override fun put(
        key: Job,
        bitmap: TileBitmap,
    ) {
        val before = failuresAtStart.get()
        failuresAtStart.remove()
        if (isStopped() || (before != null && failures.count(key.tile) != before)) {
            retryAt[key.key] = nowNanos() + PHONE_HILLSHADE_RETRY_NANOS
        } else {
            retryAt.remove(key.key)
            cache.put(key, bitmap)
        }
    }
}

/** Mapsforge reads the map once for each tile it draws, before the shading. */
internal class PhoneHillshadeMapFile(
    file: File,
    private val onTileStarted: (Tile) -> Unit,
) : MapFile(file) {
    override fun readMapData(tile: Tile): MapReadResult? {
        onTileStarted(tile)
        return super.readMapData(tile)
    }
}
