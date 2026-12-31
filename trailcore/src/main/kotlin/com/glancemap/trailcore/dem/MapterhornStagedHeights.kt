package com.glancemap.trailcore.dem

import java.io.File
import kotlin.math.floor

/** The Mapterhorn tile of [zoom] that shows a point. */
fun mapterhornTileAt(
    latitude: Double,
    longitude: Double,
    zoom: Int,
): MapterhornTileId {
    val worldPixels = MAPTERHORN_TILE_SIZE shl zoom
    return MapterhornTileId(
        zoom,
        mapterhornPixelX(longitude, worldPixels).toInt() / MAPTERHORN_TILE_SIZE,
        mapterhornPixelY(latitude, worldPixels).toInt() / MAPTERHORN_TILE_SIZE,
    )
}

/**
 * The height at a point while its elevation file is still being built, read from the one downloaded tile that shows
 * it. The latest tile stays in memory (1 MB) until [clear]. [decode] is that of [MapterhornHgtStaging.convert].
 */
class MapterhornStagedHeights(
    private val decode: (File) -> FloatArray?,
) {
    private var latestFile: File? = null
    private var latest: FloatArray? = null

    /** Null when the tile for this point of [target] is not downloaded yet, or has no data here. */
    @Synchronized
    fun heightAt(
        target: File,
        zoom: Int,
        latitude: Double,
        longitude: Double,
    ): Int? {
        val file = MapterhornHgtStaging.tileFileFor(target, mapterhornTileAt(latitude, longitude, zoom))
        val heights = heightsOf(file) ?: return null
        val worldPixels = MAPTERHORN_TILE_SIZE shl zoom
        val x = mapterhornPixelX(longitude, worldPixels) % MAPTERHORN_TILE_SIZE
        val y = mapterhornPixelY(latitude, worldPixels) % MAPTERHORN_TILE_SIZE
        val left = floor(x).toInt()
        val top = floor(y).toInt() * MAPTERHORN_TILE_SIZE
        // On the last row or column the neighbour is in another tile; the nearest height is close enough there.
        val right = minOf(left + 1, MAPTERHORN_TILE_SIZE - 1)
        val bottom = minOf(top + MAPTERHORN_TILE_SIZE, (MAPTERHORN_TILE_SIZE - 1) * MAPTERHORN_TILE_SIZE)
        val corners =
            floatArrayOf(heights[top + left], heights[top + right], heights[bottom + left], heights[bottom + right])
        return bilinear(corners, x - floor(x), y - floor(y)).takeIf { it != HGT_VOID.toInt() }
    }

    @Synchronized
    fun clear() {
        latestFile = null
        latest = null
    }

    private fun heightsOf(file: File): FloatArray? {
        if (file != latestFile) {
            val heights = (if (file.isFile) decode(file) else null) ?: return null
            latest = heights
            latestFile = file
        }
        return latest
    }
}
