package com.glancemap.glancemapcompanionapp.map.terrain

import kotlin.math.floor

/** Pixels per side of the local DEM tiles MapLibre's hillshade reads. */
internal const val TERRARIUM_TILE_SIZE = 256

/**
 * One opaque ARGB pixel in Mapterhorn's and Mapzen's terrarium encoding: `(R * 256 + G + B / 256) - 32768`
 * metres, so 1/256 m steps from -32768 m.
 */
internal fun terrariumPixel(elevation: Float): Int {
    val shifted = (elevation + TERRARIUM_OFFSET).coerceIn(0f, TERRARIUM_MAX)
    val whole = floor(shifted).toInt()
    val red = whole shr 8
    val green = whole and 0xff
    val blue = ((shifted - whole) * 256f).toInt().coerceIn(0, 255)
    return (0xff shl 24) or (red shl 16) or (green shl 8) or blue
}

internal fun terrariumElevation(pixel: Int): Float {
    val red = pixel shr 16 and 0xff
    val green = pixel shr 8 and 0xff
    val blue = pixel and 0xff
    return red * 256f + green + blue / 256f - TERRARIUM_OFFSET
}

/**
 * Elevations for every pixel centre of [tile], row by row from the north, or null when no DEM covers any of
 * them. Voids and pixels beyond the data repeat the value west of them in their row (east for the row's start),
 * or else the nearest filled row, so the hillshade shows no cliff at a data edge.
 */
internal fun hillshadeTileElevations(
    tile: ReliefTile,
    elevations: ReliefElevations,
    size: Int = TERRARIUM_TILE_SIZE,
): FloatArray? {
    val longitudes = DoubleArray(size) { tile.longitude((it + 0.5) / size) }
    val values = FloatArray(size * size)
    var any = false
    for (row in 0 until size) {
        val latitude = tile.latitude((row + 0.5) / size)
        for (column in 0 until size) {
            val value = elevations.elevationAt(latitude, longitudes[column])
            values[row * size + column] = value
            any = any || !value.isNaN()
        }
    }
    if (!any) return null
    fillVoids(values, size)
    return values
}

/** Fills each row from its own values, then empty rows from the nearest filled row. */
internal fun fillVoids(
    values: FloatArray,
    size: Int,
) {
    val filledRows = BooleanArray(size) { row -> fillRow(values, row * size, size) }
    for (row in 0 until size) {
        if (filledRows[row]) continue
        val source = nearestFilledRow(filledRows, row)
        System.arraycopy(values, source * size, values, row * size, size)
    }
}

/** Returns false when the row has no value at all. */
private fun fillRow(
    values: FloatArray,
    start: Int,
    size: Int,
): Boolean {
    var last = Float.NaN
    for (index in start until start + size) {
        if (values[index].isNaN()) values[index] = last else last = values[index]
    }
    last = Float.NaN
    for (index in start + size - 1 downTo start) {
        if (values[index].isNaN()) values[index] = last else last = values[index]
    }
    return !values[start].isNaN()
}

private fun nearestFilledRow(
    filledRows: BooleanArray,
    row: Int,
): Int =
    (1 until filledRows.size)
        .asSequence()
        .flatMap { distance -> sequenceOf(row - distance, row + distance) }
        .first { candidate -> candidate in filledRows.indices && filledRows[candidate] }

private const val TERRARIUM_OFFSET = 32768f
private const val TERRARIUM_MAX = 65535.996f
