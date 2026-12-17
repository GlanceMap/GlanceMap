package com.glancemap.glancemapcompanionapp.discovery

import com.glancemap.trailcore.geo.haversineDistanceMeters
import com.glancemap.trailcore.profile.TrailPoint
import com.google.gson.JsonParser
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Heights per way ID. Unreadable heights only cost the climb, never the trail. */
internal fun parseWaymarkedElevations(json: String): Map<String, List<WaymarkedElevationSample>> =
    runCatching {
        JsonParser.parseString(json).asJsonObject.getAsJsonObject("segments").entrySet().associate { (wayId, way) ->
            wayId to
                way.asJsonObject
                    .getAsJsonArray("elevation")
                    .map { value ->
                        val sample = value.asJsonObject
                        WaymarkedElevationSample(
                            MercatorPoint(sample.get("x").asDouble, sample.get("y").asDouble),
                            sample.get("pos").asDouble.also { require(it >= 0.0) },
                            sample.get("ele").asDouble.also { require(it in -500.0..9000.0) },
                        )
                    }.sortedBy(WaymarkedElevationSample::meters)
        }
    }.getOrDefault(emptyMap())

/**
 * The height at each point of [line]. Samples follow the way as it was drawn while the line follows the walk, so
 * whichever direction places the samples on the line is used; this also settles loops, whose ends are the same place.
 */
internal fun elevationsAlong(
    line: List<MercatorPoint>,
    samples: List<WaymarkedElevationSample>,
): List<Double>? {
    val sampledMeters = samples.lastOrNull()?.meters ?: 0.0
    val lengths = line.zipWithNext { from, to -> hypot(to.x - from.x, to.y - from.y) }
    val lineLength = lengths.sum()
    if (sampledMeters <= 0.0 || lineLength <= 0.0) return null
    val fractions = lengths.runningFold(0.0, Double::plus).map { it / lineLength }.toDoubleArray()
    val xs = DoubleArray(line.size) { line[it].x }
    val ys = DoubleArray(line.size) { line[it].y }
    val drawn = samples.map { it.meters / sampledMeters to it }
    val reversed = drawn.asReversed().map { (fraction, sample) -> 1.0 - fraction to sample }

    fun distanceFromLine(placed: List<Pair<Double, WaymarkedElevationSample>>) =
        placed.sumOf { (at, sample) ->
            val (x, y) = sample.position
            hypot(interpolate(fractions, xs, at) - x, interpolate(fractions, ys, at) - y)
        }
    val walked = if (distanceFromLine(drawn) <= distanceFromLine(reversed)) drawn else reversed
    val positions = walked.map { it.first }.toDoubleArray()
    val heights = walked.map { it.second.elevationMeters }.toDoubleArray()
    return fractions.map { interpolate(positions, heights, it) }
}

private fun interpolate(
    positions: DoubleArray,
    values: DoubleArray,
    at: Double,
): Double {
    val found = positions.binarySearch(at)
    val next = if (found >= 0) found else -found - 1
    return when {
        found >= 0 || next == 0 -> values[next]
        next == positions.size -> values.last()
        else -> {
            val share = (at - positions[next - 1]) / (positions[next] - positions[next - 1])
            values[next - 1] + share * (values[next] - values[next - 1])
        }
    }
}

/**
 * The provider's heights come from a terrain grid that wobbles on slopes, and adding up every wobble overstates the
 * climb. Heights are averaged over a short stretch of trail, then ups and downs still smaller than the noise are
 * flattened, so climb, graph, GPX and time all agree. See docs/architecture/route-discovery.md for the comparison
 * with published figures.
 */
private const val ELEVATION_AVERAGE_RADIUS_METERS = 50.0
private const val ELEVATION_NOISE_METERS = 10.0

/** Every point must have an elevation. Segments are treated separately, since nothing is walked between them. */
internal fun withoutElevationNoise(points: List<TrailPoint>): List<TrailPoint> {
    val starts = points.indices.filter { it == 0 || points[it].startsNewSegment } + points.size
    return starts.zipWithNext().flatMap { (start, end) ->
        val segment = points.subList(start, end)
        val heights = flattenSmallWaves(averagedHeights(segment))
        segment.mapIndexed { index, point -> point.copy(elevationMeters = (heights[index] * 10).roundToInt() / 10.0) }
    }
}

/** The mean height around each point. The stretch shrinks towards both ends, which keep their own height. */
private fun averagedHeights(segment: List<TrailPoint>): DoubleArray {
    val heights = DoubleArray(segment.size) { segment[it].elevationMeters!! }
    val positions =
        segment
            .zipWithNext { from, to -> haversineDistanceMeters(from.location, to.location) }
            .runningFold(0.0, Double::plus)
            .toDoubleArray()
    val areas =
        positions.indices
            .drop(1)
            .runningFold(0.0) { area, index ->
                area + (positions[index] - positions[index - 1]) * (heights[index] + heights[index - 1]) / 2
            }.toDoubleArray()

    fun areaUpTo(at: Double): Double {
        val found = positions.binarySearch(at)
        val before = if (found >= 0) found else (-found - 2).coerceAtLeast(0)
        return areas[before] + (at - positions[before]) * (heights[before] + interpolate(positions, heights, at)) / 2
    }
    return DoubleArray(segment.size) { index ->
        val at = positions[index]
        val radius = minOf(ELEVATION_AVERAGE_RADIUS_METERS, at, positions.last() - at)
        if (radius <= 0.0) heights[index] else (areaUpTo(at + radius) - areaUpTo(at - radius)) / (2 * radius)
    }
}

/** Keeps every real top and bottom, and only ever goes up or only ever down between them. */
private fun flattenSmallWaves(heights: DoubleArray): DoubleArray {
    val result = heights.copyOf()
    turningPoints(heights).zipWithNext().forEach { (from, to) ->
        val rising = heights[to] >= heights[from]
        var level = heights[from]
        for (index in from..to) {
            level =
                if (rising) {
                    max(level, heights[index]).coerceAtMost(heights[to])
                } else {
                    min(level, heights[index]).coerceAtLeast(heights[to])
                }
            result[index] = level
        }
    }
    return result
}

private fun turningPoints(heights: DoubleArray): List<Int> {
    val turns = mutableListOf(0)
    var low = 0
    var high = 0
    var direction = 0
    for (index in heights.indices) {
        if (heights[index] < heights[low]) low = index
        if (heights[index] > heights[high]) high = index
        if (direction != 1 && heights[index] - heights[low] >= ELEVATION_NOISE_METERS) {
            turns += low
            direction = 1
            high = index
        } else if (direction != -1 && heights[high] - heights[index] >= ELEVATION_NOISE_METERS) {
            turns += high
            direction = -1
            low = index
        }
    }
    if (direction != 0) turns += if (direction == 1) high else low
    turns += heights.lastIndex
    return turns.distinct()
}
