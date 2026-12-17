package com.glancemap.glancemapcompanionapp.discovery

import com.glancemap.trailcore.geo.GeoPoint
import com.google.gson.JsonArray
import com.google.gson.JsonParser
import kotlin.math.PI
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.tan

internal fun mercatorX(longitude: Double) = MERCATOR_RADIUS * Math.toRadians(longitude)

internal fun mercatorY(latitude: Double) = MERCATOR_RADIUS * ln(tan(PI / 4 + Math.toRadians(latitude) / 2))

/**
 * How far each trail line passes from [center], by published trail ID, from the provider's simplified lines for the
 * searched area. The values are Web Mercator lengths: right for ordering nearby trails, not for display.
 */
internal fun waymarkedTrailDistances(
    json: String,
    center: GeoPoint,
): Map<String, Double> {
    val x = mercatorX(center.longitude)
    val y = mercatorY(center.latitude)
    return JsonParser
        .parseString(json)
        .asJsonObject
        .getAsJsonArray("features")
        .mapNotNull { value ->
            runCatching {
                val feature = value.asJsonObject
                val geometry = feature.getAsJsonObject("geometry")
                val coordinates = geometry.getAsJsonArray("coordinates")
                val lines =
                    if (geometry.trailText("type") == "LineString") {
                        listOf(coordinates)
                    } else {
                        coordinates.map { it.asJsonArray }
                    }
                waymarkedTrailId(feature.trailText("id")) to lines.minOf { distanceToLine(it, x, y) }
            }.getOrNull()
        }.toMap()
}

private fun distanceToLine(
    line: JsonArray,
    x: Double,
    y: Double,
): Double {
    val offsets =
        line.map { value ->
            val point = value.asJsonArray
            acrossDateLine(point[0].asDouble - x) to point[1].asDouble - y
        }
    return offsets.zipWithNext().minOf { (from, to) -> distanceFromOrigin(from, to) }
}

private fun acrossDateLine(offset: Double): Double =
    when {
        offset > MERCATOR_LIMIT -> offset - 2 * MERCATOR_LIMIT
        offset < -MERCATOR_LIMIT -> offset + 2 * MERCATOR_LIMIT
        else -> offset
    }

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
