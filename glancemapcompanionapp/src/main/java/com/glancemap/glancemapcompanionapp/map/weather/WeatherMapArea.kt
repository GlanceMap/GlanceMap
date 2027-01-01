package com.glancemap.glancemapcompanionapp.map.weather

import androidx.compose.ui.unit.IntSize
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapCameraSnapshot
import com.glancemap.trailcore.geo.GeoPoint
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/** A rectangle of the map in degrees. Areas crossing the 180° meridian are not supported. */
internal data class WeatherMapArea(
    val south: Double,
    val west: Double,
    val north: Double,
    val east: Double,
) {
    fun contains(point: GeoPoint): Boolean = point.latitude in south..north && point.longitude in west..east

    /** South-west first, then counter-clockwise. */
    val corners: List<GeoPoint>
        get() = listOf(GeoPoint(south, west), GeoPoint(south, east), GeoPoint(north, east), GeoPoint(north, west))

    fun contains(other: WeatherMapArea): Boolean {
        val latitudes = other.south >= south && other.north <= north
        return latitudes && other.west >= west && other.east <= east
    }
}

/** How much ground the map shows, along the compass directions whichever way it is turned. */
internal data class WeatherMapSpan(
    val northSouthMeters: Double,
    val eastWestMeters: Double,
) {
    val longestMeters: Double get() = max(northSouthMeters, eastWestMeters)
}

/** The places a forecast is asked for: [rows] by [columns] points, from the south-west corner. */
internal data class WeatherMapGrid(
    val south: Double,
    val west: Double,
    val latitudeStep: Double,
    val longitudeStep: Double,
    val rows: Int,
    val columns: Int,
) {
    init {
        require(rows >= 2 && columns >= 2)
        require(latitudeStep > 0.0 && longitudeStep > 0.0)
    }

    val size: Int get() = rows * columns

    val area: WeatherMapArea
        get() =
            WeatherMapArea(
                south = south,
                west = west,
                north = south + latitudeStep * (rows - 1),
                east = west + longitudeStep * (columns - 1),
            )

    fun latitudeAt(index: Int): Double = south + latitudeStep * (index / columns)

    fun longitudeAt(index: Int): Double = west + longitudeStep * (index % columns)
}

/** Weather comes from outside the route, so the forecast reaches this far around it. */
private const val AREA_MARGIN_METERS = 8_000.0

/** A short walk still gets an area wide enough to see a shower coming. */
private const val AREA_MIN_SIDE_METERS = 24_000.0

/** Without a walk the area follows the map's zoom up to here: with points further apart, showers fall between them. */
private const val AREA_MAX_VIEW_SIDE_METERS = 100_000.0

/** An area down to this part of the wanted size will do, so a small zoom or a turned phone asks for nothing. */
private const val AREA_ENOUGH = 0.75

/** The finest weather models step 1 to 2 km, so closer points would mostly repeat the same cell. */
private const val GRID_MIN_STEP_METERS = 1_500.0

/** Open-Meteo counts every point as one call, or two with a chosen model, and allows 600 a minute. */
internal const val WEATHER_MAP_MAX_POINTS = 256

private const val METERS_PER_DEGREE = 111_320.0
private const val MAX_LATITUDE = 84.0
private const val MAX_LONGITUDE = 180.0
private const val STEP_GROWTH = 1.04

/** The smallest rectangle around [points]; null when there are none. */
internal fun weatherMapBounds(points: Collection<GeoPoint>): WeatherMapArea? {
    if (points.isEmpty()) return null
    return WeatherMapArea(
        south = points.minOf(GeoPoint::latitude),
        west = points.minOf(GeoPoint::longitude),
        north = points.maxOf(GeoPoint::latitude),
        east = points.maxOf(GeoPoint::longitude),
    )
}

/** The ground in a window of [window] pixels; null while the map does not know its scale. */
internal fun weatherMapSpan(
    window: IntSize,
    camera: PhoneMapCameraSnapshot,
): WeatherMapSpan? {
    val metersPerPixel = camera.groundResolutionMetersPerPixel ?: return null
    val bearing = Math.toRadians(camera.bearingDegrees.toDouble())
    val along = abs(cos(bearing)) * metersPerPixel
    val across = abs(sin(bearing)) * metersPerPixel
    return WeatherMapSpan(
        northSouthMeters = window.height * along + window.width * across,
        eastWestMeters = window.width * along + window.height * across,
    )
}

/**
 * The area to forecast; null near a pole or the 180° meridian. Around a walk's [bounds] it is wide enough that weather
 * coming towards them shows too. Around a place it is as large as the [view] of the map, within limits.
 */
internal fun weatherMapAreaAround(
    bounds: WeatherMapArea,
    view: WeatherMapSpan? = null,
): WeatherMapArea? {
    val latitude = (bounds.south + bounds.north) / 2.0
    val longitude = (bounds.west + bounds.east) / 2.0
    val metersPerLongitude = metersPerLongitudeDegree(latitude)
    val latitudeHalf = halfSideMeters((bounds.north - bounds.south) * METERS_PER_DEGREE, view?.northSouthMeters)
    val longitudeHalf = halfSideMeters((bounds.east - bounds.west) * metersPerLongitude, view?.eastWestMeters)
    val area =
        WeatherMapArea(
            south = latitude - latitudeHalf / METERS_PER_DEGREE,
            west = longitude - longitudeHalf / metersPerLongitude,
            north = latitude + latitudeHalf / METERS_PER_DEGREE,
            east = longitude + longitudeHalf / metersPerLongitude,
        )
    val supported =
        area.south >= -MAX_LATITUDE &&
            area.north <= MAX_LATITUDE &&
            area.west >= -MAX_LONGITUDE &&
            area.east <= MAX_LONGITUDE &&
            bounds.east - bounds.west < MAX_LONGITUDE
    return area.takeIf { supported }
}

private fun halfSideMeters(
    boundsMeters: Double,
    viewMeters: Double?,
): Double {
    val side = viewMeters?.coerceAtMost(AREA_MAX_VIEW_SIDE_METERS) ?: (boundsMeters + 2 * AREA_MARGIN_METERS)
    return max(side, AREA_MIN_SIDE_METERS) / 2.0
}

/** Whether this area is about as large as a new one for [view] would be. Only the longest sides count. */
internal fun WeatherMapArea.isLargeEnoughFor(view: WeatherMapSpan): Boolean {
    val height = (north - south) * METERS_PER_DEGREE
    val width = (east - west) * metersPerLongitudeDegree((south + north) / 2.0)
    val wanted = view.longestMeters.coerceIn(AREA_MIN_SIDE_METERS, AREA_MAX_VIEW_SIDE_METERS)
    return max(height, width) >= wanted * AREA_ENOUGH
}

/** Evenly spaced points over [area], at most [WEATHER_MAP_MAX_POINTS] and never closer than a forecast cell. */
internal fun weatherMapGridOver(area: WeatherMapArea): WeatherMapGrid {
    val metersPerLongitude = metersPerLongitudeDegree((area.south + area.north) / 2.0)
    val height = (area.north - area.south) * METERS_PER_DEGREE
    val width = (area.east - area.west) * metersPerLongitude
    var step = max(GRID_MIN_STEP_METERS, sqrt(height * width / WEATHER_MAP_MAX_POINTS))
    var rows = gridPoints(height, step)
    var columns = gridPoints(width, step)
    while (rows * columns > WEATHER_MAP_MAX_POINTS) {
        step *= STEP_GROWTH
        rows = gridPoints(height, step)
        columns = gridPoints(width, step)
    }
    return WeatherMapGrid(
        south = area.south,
        west = area.west,
        latitudeStep = (area.north - area.south) / (rows - 1),
        longitudeStep = (area.east - area.west) / (columns - 1),
        rows = rows,
        columns = columns,
    )
}

private fun gridPoints(
    sideMeters: Double,
    stepMeters: Double,
): Int = max(2, ceil(sideMeters / stepMeters).toInt() + 1)

private fun metersPerLongitudeDegree(latitude: Double): Double = METERS_PER_DEGREE * cos(Math.toRadians(latitude))
