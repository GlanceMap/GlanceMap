package com.glancemap.glancemapcompanionapp.map.terrain

import kotlin.math.ceil
import kotlin.math.floor

/** Lowest tile zoom with contour lines; MapLibre's geometry tiles are 512 pixels, so this is the camera zoom. */
internal const val CONTOUR_MIN_ZOOM = 12

/** Contours are traced up to this tile zoom and enlarged beyond it: finer tiles would only add DEM noise. */
internal const val CONTOUR_MAX_ZOOM = 15

/** Elevation labels only from this zoom, on index lines. */
internal const val CONTOUR_LABEL_MIN_ZOOM = 14

/** Metres between contour lines at [zoom]: 50 m at 12–13, 20 m at 14, 10 m from 15. Null below 12. */
internal fun contourIntervalMeters(zoom: Int): Int? =
    when {
        zoom < CONTOUR_MIN_ZOOM -> null
        zoom <= 13 -> 50
        zoom == 14 -> 20
        else -> 10
    }

/** Index lines every 100 m, or every fifth line when the interval is too wide for that (250 m at 50 m). */
internal fun contourIndexIntervalMeters(interval: Int): Int = if (interval * 5 <= 100) 100 else interval * 5

internal fun isIndexContour(
    elevation: Int,
    interval: Int,
): Boolean = elevation % contourIndexIntervalMeters(interval) == 0

/** Every multiple of [interval] from [minimum] up to and including [maximum]. */
internal fun contourLevels(
    minimum: Float,
    maximum: Float,
    interval: Int,
): List<Int> {
    if (minimum.isNaN() || maximum.isNaN() || maximum < minimum) return emptyList()
    val first = ceil(minimum / interval).toInt()
    val last = floor(maximum / interval).toInt()
    return (first..last).map { it * interval }
}

/** What one contour tile depends on: the tile, its interval and which DEM files it was traced from. */
internal data class ContourTileKey(
    val tile: ReliefTile,
    val interval: Int,
    val dataKey: String,
)

/** A traced line in longitude, latitude pairs. */
internal class ContourTileLine(
    val elevation: Int,
    val index: Boolean,
    val coordinates: DoubleArray,
)

/**
 * Samples per side of a tile's grid: about one per DEM sample, so Standard and Detailed data each keep their own
 * detail, at least [MIN_GRID] for smooth lines on small tiles and at most [MAX_GRID] to bound the work.
 */
internal fun contourGridSize(
    tile: ReliefTile,
    samplesPerDegree: Int,
): Int = (ceil(tile.widthDegrees * samplesPerDegree).toInt() + 1).coerceIn(MIN_GRID, MAX_GRID)

/**
 * Traces the contours of [tile] from [elevations]. The grid is spaced evenly in Mercator, with its outer rows on
 * the tile's edges, so neighbouring tiles sample the same points there and their lines meet. Empty without data.
 */
internal fun contourTileLines(
    tile: ReliefTile,
    interval: Int,
    elevations: ReliefElevations,
): List<ContourTileLine> {
    val resolution = contourTileResolution(tile, elevations) ?: return emptyList()
    val size = contourGridSize(tile, resolution)
    val latitudes = DoubleArray(size) { tile.latitude(it / (size - 1.0)) }
    val longitudes = DoubleArray(size) { tile.longitude(it / (size - 1.0)) }
    val values = FloatArray(size * size)
    var minimum = Float.POSITIVE_INFINITY
    var maximum = Float.NEGATIVE_INFINITY
    for (row in 0 until size) {
        for (column in 0 until size) {
            val value = elevations.elevationAt(latitudes[row], longitudes[column])
            values[row * size + column] = value
            if (!value.isNaN()) {
                minimum = minOf(minimum, value)
                maximum = maxOf(maximum, value)
            }
        }
    }
    val levels = if (minimum <= maximum) contourLevels(minimum, maximum, interval) else emptyList()
    return traceContours(ContourGrid(size, size, values), levels).map { line ->
        val smooth = smoothContour(line)
        val coordinates =
            DoubleArray(smooth.points.size + if (smooth.closed) 2 else 0) { index ->
                val point = index % smooth.points.size
                gridCoordinate(smooth.points[point], point % 2 == 0, size, tile)
            }
        ContourTileLine(line.elevation, isIndexContour(line.elevation, interval), coordinates)
    }
}

/** The finest DEM under the tile's centre or corners, so a tile at a data edge is still traced. */
private fun contourTileResolution(
    tile: ReliefTile,
    elevations: ReliefElevations,
): Int? =
    listOf(0.5 to 0.5, 0.0 to 0.0, 1.0 to 0.0, 0.0 to 1.0, 1.0 to 1.0)
        .mapNotNull { (x, y) -> elevations.samplesPerDegree(tile.latitude(y), tile.longitude(x)) }
        .maxOrNull()

private fun gridCoordinate(
    value: Float,
    isLongitude: Boolean,
    size: Int,
    tile: ReliefTile,
): Double {
    val fraction = value / (size - 1.0)
    return if (isLongitude) tile.longitude(fraction) else tile.latitude(fraction)
}

/**
 * Traced tiles, least recently used dropped first, bounded by their total number of points rather than by
 * tile count, since a steep alpine tile can hold a hundred times more line than a flat one. Thread-safe.
 */
internal class ContourTileCache(
    private val maxPoints: Int = DEFAULT_CACHE_POINTS,
) {
    private val entries = LinkedHashMap<ContourTileKey, List<ContourTileLine>>(16, 0.75f, true)
    private var points = 0

    @Synchronized
    fun get(key: ContourTileKey): List<ContourTileLine>? = entries[key]

    @Synchronized
    fun put(
        key: ContourTileKey,
        lines: List<ContourTileLine>,
    ) {
        entries.remove(key)?.let { points -= it.pointCount() }
        entries[key] = lines
        points += lines.pointCount()
        // The new tile is the most recent, so it is reached last and always kept.
        val iterator = entries.entries.iterator()
        while (points > maxPoints && entries.size > 1 && iterator.hasNext()) {
            val eldest = iterator.next()
            points -= eldest.value.pointCount()
            iterator.remove()
        }
    }

    @get:Synchronized
    val size: Int
        get() = entries.size

    @Synchronized
    fun clear() {
        entries.clear()
        points = 0
    }
}

private fun List<ContourTileLine>.pointCount(): Int = sumOf { it.coordinates.size / 2 } + size

private const val MIN_GRID = 33
private const val MAX_GRID = 257

/** About ten megabytes of coordinates. */
private const val DEFAULT_CACHE_POINTS = 600_000
