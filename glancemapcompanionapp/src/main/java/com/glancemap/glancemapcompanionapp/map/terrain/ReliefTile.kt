package com.glancemap.glancemapcompanionapp.map.terrain

import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.roundToInt
import kotlin.math.sinh
import kotlin.math.tan

/** One Web Mercator tile, as MapLibre numbers them: x grows east, y grows south. */
internal data class ReliefTile(
    val zoom: Int,
    val x: Int,
    val y: Int,
) {
    private val count: Double
        get() = (1 shl zoom).toDouble()

    /** Longitude at [fraction] of the tile's width from its west edge. */
    fun longitude(fraction: Double): Double = (x + fraction) / count * 360.0 - 180.0

    /** Latitude at [fraction] of the tile's height from its north edge. */
    fun latitude(fraction: Double): Double = Math.toDegrees(atan(sinh(PI * (1.0 - 2.0 * (y + fraction) / count))))

    val widthDegrees: Double
        get() = 360.0 / count

    /** The `z/x/y` used in file paths and cache keys. */
    val path: String
        get() = "$zoom/$x/$y"
}

/** The tile at [zoom] that holds the point, clamped to the Mercator square. */
internal fun reliefTileAt(
    zoom: Int,
    latitude: Double,
    longitude: Double,
): ReliefTile {
    val count = 1 shl zoom
    val x = floor((longitude + 180.0) / 360.0 * count).toInt().coerceIn(0, count - 1)
    val latitudeRadians = Math.toRadians(latitude.coerceIn(-MERCATOR_LATITUDE_LIMIT, MERCATOR_LATITUDE_LIMIT))
    val y = floor((1.0 - ln(tan(latitudeRadians) + 1.0 / cos(latitudeRadians)) / PI) / 2.0 * count)
    return ReliefTile(zoom, x, y.toInt().coerceIn(0, count - 1))
}

/** An area in degrees; [west] may be greater than [east] only across the antimeridian, which is not split. */
internal data class ReliefArea(
    val south: Double,
    val west: Double,
    val north: Double,
    val east: Double,
)

/** Tiles at [zoom] that cover [area], plus [margin] tiles on every side, nearest the centre first. */
internal fun reliefTilesCovering(
    area: ReliefArea,
    zoom: Int,
    margin: Int = 0,
): List<ReliefTile> {
    val northWest = reliefTileAt(zoom, area.north, area.west)
    val southEast = reliefTileAt(zoom, area.south, area.east)
    val last = (1 shl zoom) - 1
    val xs = (northWest.x - margin).coerceAtLeast(0)..(southEast.x + margin).coerceAtMost(last)
    val ys = (northWest.y - margin).coerceAtLeast(0)..(southEast.y + margin).coerceAtMost(last)
    val centreX = (northWest.x + southEast.x) / 2.0
    val centreY = (northWest.y + southEast.y) / 2.0
    return xs
        .flatMap { x -> ys.map { y -> ReliefTile(zoom, x, y) } }
        .sortedBy { tile -> (tile.x - centreX) * (tile.x - centreX) + (tile.y - centreY) * (tile.y - centreY) }
}

/**
 * The zoom of the 256-pixel DEM tiles MapLibre asks for at [cameraZoom]: it rounds the camera zoom plus one,
 * then keeps it within the source's levels. Null below [minZoom], where the source draws nothing.
 */
internal fun hillshadeTileZoom(
    cameraZoom: Double,
    minZoom: Int,
    maxZoom: Int,
): Int? = (cameraZoom + 1.0).roundToInt().coerceAtMost(maxZoom).takeIf { it >= minZoom }

private const val MERCATOR_LATITUDE_LIMIT = 85.05112878
