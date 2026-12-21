package com.glancemap.glancemapcompanionapp.map.terrain

import com.glancemap.trailcore.dem.MAPTERHORN_FINE_ZOOM
import com.glancemap.trailcore.dem.MAPTERHORN_TILE_SIZE
import com.glancemap.trailcore.dem.MapterhornTileId
import kotlin.math.PI
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.tan

/**
 * Zoom-12 pixels per degree of longitude (2,097,152 / 360). Fine data reports this as its axis length, so callers
 * that size their sampling step from the HGT axis use Fine's own resolution.
 */
internal const val PHONE_FINE_DEM_AXIS = 5825

private const val FINE_MERCATOR_LIMIT = 85.05112878

/**
 * The height at a point from Mapterhorn zoom-12 tiles, bilinear between pixel centres across tile edges. [heights]
 * gives a tile's 512 × 512 heights (NaN where it has none), or null for a tile that is not stored; missing and NaN
 * pixels are left out of the weighting, and a point with none of its four pixels returns null.
 */
internal fun phoneFineElevationAt(
    latitude: Double,
    longitude: Double,
    heights: (MapterhornTileId) -> FloatArray?,
): Double? {
    if (!latitude.isFinite() || !longitude.isFinite() || latitude !in -FINE_MERCATOR_LIMIT..FINE_MERCATOR_LIMIT) {
        return null
    }
    val worldPixels = MAPTERHORN_TILE_SIZE shl MAPTERHORN_FINE_ZOOM
    val x = ((longitude + 180.0) / 360.0 * worldPixels - 0.5).coerceIn(0.0, worldPixels - 1.0)
    val radians = latitude * PI / 180.0
    val y = ((1.0 - ln(tan(PI / 4.0 + radians / 2.0)) / PI) / 2.0 * worldPixels - 0.5).coerceIn(0.0, worldPixels - 1.0)
    val left = floor(x).toInt()
    val top = floor(y).toInt()
    val fx = x - left
    val fy = y - top
    var lastTile: MapterhornTileId? = null
    var lastHeights: FloatArray? = null
    var sum = 0.0
    var weights = 0.0
    for (dy in 0..1) {
        for (dx in 0..1) {
            val weight = (if (dx == 0) 1.0 - fx else fx) * (if (dy == 0) 1.0 - fy else fy)
            if (weight <= 0.0) continue
            val px = minOf(left + dx, worldPixels - 1)
            val py = minOf(top + dy, worldPixels - 1)
            val tile = MapterhornTileId(MAPTERHORN_FINE_ZOOM, px / MAPTERHORN_TILE_SIZE, py / MAPTERHORN_TILE_SIZE)
            if (tile != lastTile) {
                lastTile = tile
                lastHeights = heights(tile)
            }
            val value =
                lastHeights?.get((py % MAPTERHORN_TILE_SIZE) * MAPTERHORN_TILE_SIZE + px % MAPTERHORN_TILE_SIZE)
                    ?: Float.NaN
            if (!value.isNaN()) {
                sum += value * weight
                weights += weight
            }
        }
    }
    return if (weights > 0.0) sum / weights else null
}
