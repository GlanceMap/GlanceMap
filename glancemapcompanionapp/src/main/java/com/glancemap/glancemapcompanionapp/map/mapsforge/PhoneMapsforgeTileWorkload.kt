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

/**
 * Port of the watch's zoom queue refresh. Re-adding a job that is already queued does not make
 * Mapsforge reschedule, so after a zoom, tiles of the previous level can keep their priority over
 * the tiles now on screen. Requeueing one waiting job under the queue monitor forces a reschedule;
 * MAX_VALUE avoids waiting behind jobs already assigned to workers.
 */
internal fun <T : Job> refreshPhoneMapTileJobPriorities(queue: JobQueue<T>): Boolean =
    synchronized(queue) {
        if (queue.size() == 0) return@synchronized false
        val waitingJob = queue.get(Int.MAX_VALUE) ?: return@synchronized false
        queue.remove(waitingJob)
        queue.add(waitingJob)
        true
    }
