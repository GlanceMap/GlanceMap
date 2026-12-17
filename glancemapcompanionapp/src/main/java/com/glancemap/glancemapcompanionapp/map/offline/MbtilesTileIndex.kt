package com.glancemap.glancemapcompanionapp.map.offline

import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.sinh

/** The few lookups that find a tile set's area. Each is one index seek, whatever the file's size. */
internal interface MbtilesTileIndex {
    fun highestZoom(): Int?

    fun columns(zoom: Int): LongRange?

    /** The first column with tiles at or after [column]. */
    fun columnFrom(
        zoom: Int,
        column: Long,
    ): Long?

    /** The rows used in one column, counted from the south as MBTiles does. */
    fun rows(
        zoom: Int,
        column: Long,
    ): LongRange?
}

/**
 * The area covered at the highest zoom, for files without `bounds`. Many files have a coarse world
 * map at low zooms, so the highest zoom says best where the map is. Rows are read in up to
 * [SAMPLED_COLUMNS] columns spread over the width, not in all of them.
 */
internal fun mbtilesTileBounds(index: MbtilesTileIndex): MbtilesBounds? {
    val zoom = index.highestZoom()?.takeIf { it in 0..30 }
    val columns = zoom?.let(index::columns)
    if (zoom == null || columns == null) return null
    val width = columns.last - columns.first
    val rows =
        (0 until SAMPLED_COLUMNS)
            .map { columns.first + width * it / (SAMPLED_COLUMNS - 1) }
            .distinct()
            .mapNotNull { index.columnFrom(zoom, it) }
            .distinct()
            .mapNotNull { index.rows(zoom, it) }
    return if (rows.isEmpty()) {
        null
    } else {
        mbtilesBounds(zoom, columns, rows.minOf { it.first }..rows.maxOf { it.last })
    }
}

internal fun mbtilesBounds(
    zoom: Int,
    columns: LongRange,
    rows: LongRange,
): MbtilesBounds? {
    val tiles = 1L shl zoom
    val valid = columns.first >= 0 && columns.last < tiles && rows.first >= 0 && rows.last < tiles
    return if (valid) {
        MbtilesBounds(
            west = columns.first * 360.0 / tiles - 180.0,
            south = mbtilesRowLatitude(rows.first, tiles),
            east = (columns.last + 1) * 360.0 / tiles - 180.0,
            north = mbtilesRowLatitude(rows.last + 1, tiles),
        )
    } else {
        null
    }
}

/** The latitude of a row's southern edge. */
private fun mbtilesRowLatitude(
    row: Long,
    tiles: Long,
): Double = Math.toDegrees(atan(sinh(PI * (2.0 * row / tiles - 1.0))))

private const val SAMPLED_COLUMNS = 16
