package com.glancemap.trailcore.dem

import java.io.OutputStream
import kotlin.math.floor
import kotlin.math.roundToInt

const val HGT_VOID: Short = -32768

data class HgtConversionStats(
    val samples: Int,
    val voidSamples: Int,
    /** Samples with a height other than 0 m: none means sea only, or no data at all. */
    val landSamples: Int,
) {
    val hasLand: Boolean get() = landSamples > 0
}

/**
 * Writes one HGT tile (big-endian int16 samples, north row first, [HGT_VOID] where no data) by bilinear resampling
 * of Mapterhorn heights.
 *
 * It streams: only one row of Mapterhorn tiles (a band, 512 pixel rows) plus one carried pixel row is in memory at
 * a time, and each Mapterhorn tile is read once. [heights] returns a tile's 512 × 512 heights (NaN where it has no
 * data), or null when the tile does not exist; missing samples are left out of the interpolation, and a sample with
 * no data around it is void.
 */
class MapterhornHgtConverter(
    private val plan: MapterhornHgtPlan,
    private val heights: (MapterhornTileId) -> FloatArray?,
) {
    private val size = MAPTERHORN_TILE_SIZE
    private val firstTileX = plan.tileXRange.first
    private val bandWidth = (plan.tileXRange.last - firstTileX + 1) * size
    private var band: FloatArray? = null
    private var bandTileY = Int.MIN_VALUE
    private val carry = FloatArray(bandWidth)
    private var carryRow = Int.MIN_VALUE

    fun write(output: OutputStream): HgtConversionStats {
        val samples = plan.samplesPerSide
        val columns = columnSampling()
        val rowBytes = ByteArray(samples * 2)
        val corners = FloatArray(4)
        var voids = 0
        var land = 0
        for (row in 0 until samples) {
            val py = plan.rowPixels[row]
            val y0 = floor(py).toInt()
            val y1 = minOf(y0 + 1, (size shl plan.zoom) - 1)
            ensureRow(y0)
            ensureRow(y1)
            val (top, topOffset) = rowValues(y0)
            val (bottom, bottomOffset) = rowValues(y1)
            val fy = py - y0
            for (column in 0 until samples) {
                corners[0] = top[topOffset + columns.left[column]]
                corners[1] = top[topOffset + columns.right[column]]
                corners[2] = bottom[bottomOffset + columns.left[column]]
                corners[3] = bottom[bottomOffset + columns.right[column]]
                val value = bilinear(corners, columns.fraction[column], fy)
                if (value == HGT_VOID.toInt()) {
                    voids++
                } else if (value != 0) {
                    land++
                }
                rowBytes[column * 2] = (value shr 8).toByte()
                rowBytes[column * 2 + 1] = value.toByte()
            }
            output.write(rowBytes)
        }
        band = null
        return HgtConversionStats(samples * samples, voids, land)
    }

    private class ColumnSampling(
        val left: IntArray,
        val right: IntArray,
        val fraction: DoubleArray,
    )

    private fun columnSampling(): ColumnSampling {
        val count = plan.samplesPerSide
        val lastPixel = (size shl plan.zoom) - 1
        val origin = firstTileX * size
        val left = IntArray(count)
        val right = IntArray(count)
        val fraction = DoubleArray(count)
        for (column in 0 until count) {
            val px = plan.columnPixels[column]
            val x0 = floor(px).toInt()
            left[column] = x0 - origin
            right[column] = minOf(x0 + 1, lastPixel) - origin
            fraction[column] = px - x0
        }
        return ColumnSampling(left, right, fraction)
    }

    /** Loads the band holding [pixelRow], keeping the previous band's last row so a sample can straddle the two. */
    private fun ensureRow(pixelRow: Int) {
        val tileY = pixelRow / size
        if (tileY == bandTileY || pixelRow == carryRow) return
        check(tileY > bandTileY) { "HGT rows must run north to south" }
        band?.let { current ->
            System.arraycopy(current, (size - 1) * bandWidth, carry, 0, bandWidth)
            carryRow = bandTileY * size + size - 1
        }
        loadBand(tileY)
    }

    private fun loadBand(tileY: Int) {
        val target = band ?: FloatArray(bandWidth * size).also { band = it }
        target.fill(Float.NaN)
        for (tileX in plan.tileXRange) {
            val tile = heights(MapterhornTileId(plan.zoom, tileX, tileY)) ?: continue
            require(tile.size == size * size) { "Mapterhorn tile must be $size × $size" }
            val columnOffset = (tileX - firstTileX) * size
            for (row in 0 until size) {
                System.arraycopy(tile, row * size, target, row * bandWidth + columnOffset, size)
            }
        }
        bandTileY = tileY
    }

    private fun rowValues(pixelRow: Int): Pair<FloatArray, Int> =
        if (pixelRow / size == bandTileY) {
            checkNotNull(band) to (pixelRow % size) * bandWidth
        } else {
            check(pixelRow == carryRow) { "Pixel row $pixelRow is not loaded" }
            carry to 0
        }
}

/**
 * Weighted mean of the [corners] (top left, top right, bottom left, bottom right) that have data, rounded to whole
 * metres, or [HGT_VOID] when none has.
 */
internal fun bilinear(
    corners: FloatArray,
    fx: Double,
    fy: Double,
): Int {
    var sum = 0.0
    var weight = 0.0

    fun add(
        height: Float,
        w: Double,
    ) {
        if (!height.isNaN() && w > 0.0) {
            sum += height * w
            weight += w
        }
    }
    add(corners[0], (1.0 - fx) * (1.0 - fy))
    add(corners[1], fx * (1.0 - fy))
    add(corners[2], (1.0 - fx) * fy)
    add(corners[3], fx * fy)
    if (weight <= 0.0) return HGT_VOID.toInt()
    return (sum / weight).roundToInt().coerceIn(HGT_VOID + 1, Short.MAX_VALUE.toInt())
}
