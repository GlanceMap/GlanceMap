package com.glancemap.glancemapcompanionapp.map.weather

import com.glancemap.trailcore.geo.GeoPoint
import kotlin.math.min

/** One filled patch: its outline and the dry holes in it, each a closed ring without a repeated last point. */
internal class WeatherMapPolygon(
    val outline: List<GeoPoint>,
    val holes: List<List<GeoPoint>>,
)

/** Every patch of one kind of weather at least as strong as [level]. Stronger levels lie inside weaker ones. */
internal class WeatherMapShape(
    val kind: WeatherMapKind,
    val level: WeatherMapLevel,
    val polygons: List<WeatherMapPolygon>,
)

/** What the map draws for one frame. Equal by [key], so the map does not redraw an unchanged frame. */
internal class WeatherMapShapes(
    val key: String,
    /** Weaker levels first, so stronger ones are drawn on top. */
    val shapes: List<WeatherMapShape>,
    /** The forecast's own edge: beyond it the weather is unknown, not dry. */
    val area: WeatherMapArea,
) {
    override fun equals(other: Any?): Boolean = other is WeatherMapShapes && other.key == key

    override fun hashCode(): Int = key.hashCode()
}

/** Points added between two grid points, so outlines curve instead of following the grid's squares. */
private const val DETAIL = 4

/** The outlines of [frame]'s rain, snow and storms. Pure work, a few milliseconds: call it off the main thread. */
internal fun WeatherMapForecast.shapes(frame: Int): WeatherMapShapes {
    val fine = FineFrame(this, frame)
    val shapes =
        WeatherMapLevel.entries.flatMap { level ->
            WeatherMapKind.entries
                // A storm is one warning whatever its rain, so it has a single level.
                .filter { kind -> kind != WeatherMapKind.STORM || level == WeatherMapLevel.LIGHT }
                .map { kind -> WeatherMapShape(kind, level, fine.polygons(kind, level)) }
        }
    return WeatherMapShapes("$identity:$frame", shapes.filter { it.polygons.isNotEmpty() }, grid.area)
}

/** A frame with [DETAIL] times the points. Each has one kind, so rain and snow meet without overlapping. */
private class FineFrame(
    forecast: WeatherMapForecast,
    frame: Int,
) {
    private val grid = forecast.grid
    private val rows = (grid.rows - 1) * DETAIL + 1
    private val columns = (grid.columns - 1) * DETAIL + 1
    private val rates = DoubleArray(rows * columns) { forecast.rateAtCell(frame, it.fineRow(), it.fineColumn()) }
    private val kinds = Array(rows * columns) { forecast.kindAtCell(frame, it.fineRow(), it.fineColumn()) }

    private fun Int.fineRow(): Double = (this / columns).toDouble() / DETAIL

    private fun Int.fineColumn(): Double = (this % columns).toDouble() / DETAIL

    fun polygons(
        kind: WeatherMapKind,
        level: WeatherMapLevel,
    ): List<WeatherMapPolygon> {
        val limit = level.fromMillimetersPerHour
        if (rates.indices.none { kinds[it] == kind && rates[it] >= limit }) return emptyList()
        val rings =
            weatherMapContours(rows, columns, limit) { row, column ->
                val index = row * columns + column
                val rate = rates[index]
                // Mirrored below the limit where something else falls, so both outlines cross at the same place.
                if (kinds[index] == null || kinds[index] == kind) rate else min(rate, 2 * limit - rate)
            }
        return weatherMapPolygons(rings.map { it.smoothed().smoothed() }).map { polygon ->
            WeatherMapPolygon(polygon.outline.toGeoPoints(), polygon.holes.map { it.toGeoPoints() })
        }
    }

    private fun ContourRing.toGeoPoints(): List<GeoPoint> =
        points.map { point ->
            GeoPoint(
                latitude = grid.south + grid.latitudeStep * point.row / DETAIL,
                longitude = grid.west + grid.longitudeStep * point.column / DETAIL,
            )
        }
}
