package com.glancemap.glancemapcompanionapp.map.weather

import com.glancemap.trailcore.geo.GeoPoint
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.max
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

/** The finest weather models step about 2 km, so closer points would only repeat the same cell. */
private const val GRID_MIN_STEP_METERS = 2_500.0

/** Open-Meteo counts every point as one call, and allows 600 a minute. */
internal const val WEATHER_MAP_MAX_POINTS = 144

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

/** The area to forecast so that weather coming towards [bounds] shows too; null near a pole or the 180° meridian. */
internal fun weatherMapAreaAround(bounds: WeatherMapArea): WeatherMapArea? {
    val latitude = (bounds.south + bounds.north) / 2.0
    val longitude = (bounds.west + bounds.east) / 2.0
    val metersPerLongitude = metersPerLongitudeDegree(latitude)
    val latitudeHalf = halfSideMeters((bounds.north - bounds.south) * METERS_PER_DEGREE)
    val longitudeHalf = halfSideMeters((bounds.east - bounds.west) * metersPerLongitude)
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

private fun halfSideMeters(boundsMeters: Double): Double {
    val side = boundsMeters + 2 * AREA_MARGIN_METERS
    return max(side, AREA_MIN_SIDE_METERS) / 2.0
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
