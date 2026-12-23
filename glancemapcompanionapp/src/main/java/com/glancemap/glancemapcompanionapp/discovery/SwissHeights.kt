package com.glancemap.glancemapcompanionapp.discovery

import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.geo.haversineDistanceMeters
import com.google.gson.JsonParser
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.roundToLong

/** A place in the Swiss grid LV95, in metres. */
internal data class SwissPoint(
    val east: Double,
    val north: Double,
)

/** swisstopo's approximate formulas, good to about a metre, which is far finer than the terrain model's use here. */
internal fun GeoPoint.toSwissGrid(): SwissPoint {
    val y = (latitude * 3600 - 169028.66) / 10000
    val x = (longitude * 3600 - 26782.5) / 10000
    val east = 2600072.37 + 211455.93 * x - 10938.51 * x * y - 0.36 * x * y * y - 44.54 * x * x * x
    val north = 1200147.07 + 308807.95 * y + 3745.25 * x * x + 76.63 * y * y - 194.56 * x * x * y + 119.79 * y * y * y
    return SwissPoint((east * 10).roundToLong() / 10.0, (north * 10).roundToLong() / 10.0)
}

/** Points about every 20 m along a line, farther apart on a long one, and the heights in between once they are read. */
internal class SwissHeightSamples(
    line: List<GeoPoint>,
) {
    private val along = line.zipWithNext(::haversineDistanceMeters).runningFold(0.0, Double::plus)
    private val steps = ceil(along.last() / SAMPLE_METERS).toInt().coerceIn(1, MAX_SAMPLES - 1)
    private val stepMeters = along.last() / steps

    val points: List<SwissPoint> =
        buildList {
            var at = 0
            repeat(steps) { step ->
                val meters = step * stepMeters
                while (at < line.size - 2 && along[at + 1] < meters) at++
                val length = along[at + 1] - along[at]
                val share = if (length > 0.0) ((meters - along[at]) / length).coerceIn(0.0, 1.0) else 0.0
                add(line[at].towards(line[at + 1], share).toSwissGrid())
            }
            add(line.last().toSwissGrid())
        }

    /** The height at each point of the line. An answer that does not follow [points] is refused, never stretched. */
    fun heights(json: String): List<Double> {
        val answers = JsonParser.parseString(json).asJsonArray.map { it.asJsonObject }
        var next = 0
        val sampled =
            points.map { point ->
                while (next < answers.size) {
                    val east = answers[next].get("easting").asDouble
                    val north = answers[next].get("northing").asDouble
                    if (hypot(east - point.east, north - point.north) <= SAME_POINT_METERS) break
                    next++
                }
                val level = answers.getOrNull(next)?.getAsJsonObject("alts")?.get("COMB")
                level?.takeIf { it.isJsonPrimitive }?.asDouble ?: throw IOException("Incomplete heights")
            }
        return along.map { meters ->
            val place = if (stepMeters > 0.0) meters / stepMeters else 0.0
            val from = place.toInt().coerceAtMost(sampled.size - 2)
            sampled[from] + (sampled[from + 1] - sampled[from]) * (place - from).coerceAtMost(1.0)
        }
    }

    private companion object {
        const val SAMPLE_METERS = 20.0
        const val MAX_SAMPLES = 600
        const val SAME_POINT_METERS = 1.0
    }
}

/** Heights of the federal terrain model, only for the points sent: the service would otherwise add its own. */
internal fun swissHeightsRequest(points: List<SwissPoint>): Request {
    val coordinates = points.joinToString(",") { "[${it.east},${it.north}]" }
    val url =
        "https://api3.geo.admin.ch/rest/services/profile.json"
            .toHttpUrl()
            .newBuilder()
            .addQueryParameter("sr", "2056")
            .addQueryParameter("nb_points", "2")
            .addQueryParameter("distinct_points", "true")
            .build()
    val body = """{"type":"LineString","coordinates":[$coordinates]}"""
    return Request
        .Builder()
        .url(url)
        .post(body.toRequestBody("application/json".toMediaType()))
        .build()
}
