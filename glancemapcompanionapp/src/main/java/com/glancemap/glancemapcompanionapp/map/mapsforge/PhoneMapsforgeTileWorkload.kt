package com.glancemap.glancemapcompanionapp.map.mapsforge

import android.content.Context
import org.mapsforge.map.layer.queue.Job
import org.mapsforge.map.layer.queue.JobQueue
import kotlin.math.ceil
import kotlin.math.hypot

/**
 * Mapsforge's default 1.2 overdraw enlarges the frame buffer by 20% per axis before squaring it to
 * the diagonal for rotation. A 720x1336 phone view then needs 16-25 tiles of 512 px per screen
 * (watch: 4-9). At 1.0 the square still covers the view diagonal, so rotation keeps full coverage,
 * and the same view needs 9-16 tiles. Less of the map beyond the screen edge is pre-rendered.
 */
internal const val PHONE_MAPSFORGE_OVERDRAW_FACTOR = 1.0

/**
 * Worst-case tile count for one screen: the square frame buffer spans the view diagonal times the
 * overdraw, and an unaligned span touches one more tile per axis. The diagonal does not change
 * with rotation. Returns 0 when the view or tile size is unknown.
 */
internal fun phoneMapsforgeTilesPerScreen(
    viewWidthPx: Int,
    viewHeightPx: Int,
    tileSizePx: Int,
    overdrawFactor: Double = PHONE_MAPSFORGE_OVERDRAW_FACTOR,
): Int {
    if (viewWidthPx <= 0 || viewHeightPx <= 0 || tileSizePx <= 0) return 0
    val frameBufferPx = hypot(viewWidthPx.toDouble(), viewHeightPx.toDouble()) * overdrawFactor
    val tilesPerSide = ceil(frameBufferPx / tileSizePx).toInt() + 1
    return tilesPerSide * tilesPerSide
}

/** The full-height map spans the display; preparation may run before the view is laid out. */
internal fun Context.displayTilesPerScreen(tileSizePx: Int): Int {
    val metrics = resources.displayMetrics
    return phoneMapsforgeTilesPerScreen(metrics.widthPixels, metrics.heightPixels, tileSizePx)
}

/** What a zoom change left in the tile queue: tiles of other zoom levels dropped, tiles of the new one kept. */
internal data class PhoneMapTileQueueTrim(
    val droppedJobs: Int,
    val keptJobs: Int,
)

/**
 * After a zoom, drops the waiting tiles of every other zoom level and keeps those of [zoomLevel]. Mapsforge
 * only lowers their priority, so its workers still rendered them once the screen was done; far-out tiles
 * left after zooming back in took seconds each and kept the workers from the tiles now on screen. Tiles
 * already being rendered cannot be stopped. The visible tiles are queued again by the next draw.
 *
 * Mapsforge's `remove` only clears assigned jobs, so every waiting job is taken with `get`, released, and the
 * kept ones are added back, which also makes Mapsforge reschedule them for the new position. The queue
 * monitor is held throughout, so no worker takes a job in between; `get` cannot wait on a non-empty queue
 * with no assignment limit.
 */
internal fun <T : Job> dropPhoneMapTileJobsOutsideZoom(
    queue: JobQueue<T>,
    zoomLevel: Byte,
): PhoneMapTileQueueTrim? =
    synchronized(queue) {
        if (queue.size() == 0) return@synchronized null
        val kept = mutableListOf<T>()
        var dropped = 0
        while (queue.size() > 0) {
            val job = queue.get(Int.MAX_VALUE) ?: break
            queue.remove(job)
            if (job.tile.zoomLevel == zoomLevel) kept += job else dropped += 1
        }
        kept.forEach(queue::add)
        PhoneMapTileQueueTrim(droppedJobs = dropped, keptJobs = kept.size)
    }
