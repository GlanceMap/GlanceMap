package com.glancemap.glancemapcompanionapp.discovery

import com.glancemap.trailcore.geo.GeoPoint
import com.google.gson.JsonArray
import com.google.gson.JsonParser
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.tan

internal fun mercatorX(longitude: Double) = MERCATOR_RADIUS * Math.toRadians(longitude)

internal fun mercatorY(latitude: Double) = MERCATOR_RADIUS * ln(tan(PI / 4 + Math.toRadians(latitude) / 2))

/** A trail's simplified line within the searched area, in as many pieces as cross it. */
internal typealias TrailLines = List<List<GeoPoint>>

/** The provider's simplified lines by published trail ID. A malformed line only loses its own trail's line. */
internal fun parseWaymarkedLines(json: String): Map<String, TrailLines> =
    JsonParser
        .parseString(json)
        .asJsonObject
        .getAsJsonArray("features")
        .mapNotNull { value ->
            runCatching {
                val feature = value.asJsonObject
                val geometry = feature.getAsJsonObject("geometry")
                val coordinates = geometry.getAsJsonArray("coordinates")
                val single = geometry.trailText("type") == "LineString"
                val lines = if (single) listOf(coordinates) else coordinates.map { it.asJsonArray }
                waymarkedTrailId(feature.trailText("id")) to lines.map(::trailLine)
            }.getOrNull()
        }.toMap()

private fun trailLine(coordinates: JsonArray): List<GeoPoint> {
    require(coordinates.size() >= 2)
    return coordinates.map { value ->
        val point = value.asJsonArray
        MercatorPoint(point[0].asDouble, point[1].asDouble).toGeoPoint()
    }
}

/** How far the trail passes from [point]; null without a line. Right for the few kilometres a search covers. */
internal fun TrailLines.metersFrom(point: GeoPoint): Double? {
    val metersPerLongitude = METERS_PER_DEGREE * cos(Math.toRadians(point.latitude))
    return minOfOrNull { line ->
        val offsets =
            line.map {
                val longitude = (it.longitude - point.longitude + 540.0).mod(360.0) - 180.0
                longitude * metersPerLongitude to (it.latitude - point.latitude) * METERS_PER_DEGREE
            }
        offsets.zipWithNext().minOf { (from, to) -> distanceFromOrigin(from, to) }
    }
}

private const val METERS_PER_DEGREE = 111195.0

private fun distanceFromOrigin(
    from: Pair<Double, Double>,
    to: Pair<Double, Double>,
): Double {
    val dx = to.first - from.first
    val dy = to.second - from.second
    val lengthSquared = dx * dx + dy * dy
    val share =
        if (lengthSquared == 0.0) 0.0 else (-(from.first * dx + from.second * dy) / lengthSquared).coerceIn(0.0, 1.0)
    return hypot(from.first + share * dx, from.second + share * dy)
}

/** The lines with fewer points, none of them more than [errorMeters] away from where it was. */
internal fun List<GeoPoint>.simplified(errorMeters: Double): List<GeoPoint> {
    val kept = BooleanArray(size)
    kept[0] = true
    kept[lastIndex] = true
    val open = ArrayDeque(listOf(0 to lastIndex))
    while (open.isNotEmpty()) {
        val (from, to) = open.removeLast()
        val chord = listOf(listOf(this[from], this[to]))
        val farthest = (from + 1 until to).maxByOrNull { chord.metersFrom(this[it]) ?: 0.0 } ?: continue
        if ((chord.metersFrom(this[farthest]) ?: 0.0) > errorMeters) {
            kept[farthest] = true
            open += from to farthest
            open += farthest to to
        }
    }
    return filterIndexed { index, _ -> kept[index] }
}
