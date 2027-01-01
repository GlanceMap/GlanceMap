package com.glancemap.glancemapcompanionapp.map.routetools

import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.geo.buildCumulativeDistancesMeters
import com.glancemap.trailcore.geo.initialBearingDegrees
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot

/**
 * Where the recording is cut into legs: indices of [points], first and last included. A via is placed at every
 * turn sharper than [PhoneSnapTrailsThresholds.TURN_ANGLE_DEGREES] (at its sharpest point), otherwise every 150 to
 * 250 m, at the sharpest bend of that window or nearest 200 m. Turns keep each leg inside the corridor walked, so
 * a switchback is not cut short by a path that joins its two arms.
 */
internal fun phoneSnapViaIndices(points: List<GeoPoint>): List<Int> {
    if (points.size < 2) return points.indices.toList()
    val cumulative = buildCumulativeDistancesMeters(points)
    val turns = phoneSnapTurnAngles(points, cumulative)
    val vias = mutableListOf(0)
    var last = 0
    while (true) {
        val next =
            nextTurnVia(last, cumulative, turns)
                ?: if (cumulative.last() - cumulative[last] <= PhoneSnapTrailsThresholds.VIA_MAX_SPACING_METERS) {
                    null
                } else {
                    nextSpacedVia(last, cumulative, turns)
                }
        if (next == null) break
        vias += next
        last = next
    }
    if (vias.last() != points.lastIndex) vias += points.lastIndex
    return vias
}

/** How sharply the recording turns at each point, 0 to 180°, over [PhoneSnapTrailsThresholds.TURN_PROBE_METERS]. */
internal fun phoneSnapTurnAngles(
    points: List<GeoPoint>,
    cumulative: List<Double> = buildCumulativeDistancesMeters(points),
): DoubleArray {
    val probe = PhoneSnapTrailsThresholds.TURN_PROBE_METERS
    val angles = DoubleArray(points.size)
    var back = 0
    var ahead = 0
    for (index in points.indices) {
        while (back + 1 < index && cumulative[index] - cumulative[back + 1] >= probe) back++
        if (ahead < index) ahead = index
        while (ahead < points.lastIndex && cumulative[ahead] - cumulative[index] < probe) ahead++
        val hasBefore = cumulative[index] - cumulative[back] >= probe
        val hasAfter = cumulative[ahead] - cumulative[index] >= probe
        if (hasBefore && hasAfter) {
            val before = initialBearingDegrees(points[back], points[index])
            val after = initialBearingDegrees(points[index], points[ahead])
            val difference = abs(after - before) % FULL_TURN_DEGREES
            angles[index] = if (difference > HALF_TURN_DEGREES) FULL_TURN_DEGREES - difference else difference
        }
    }
    return angles
}

/** The sharpest point of the first turn within reach of [last], or null if there is none. */
private fun nextTurnVia(
    last: Int,
    cumulative: List<Double>,
    turns: DoubleArray,
): Int? {
    val start = cumulative[last]
    val end = cumulative.last()
    val reach = start + PhoneSnapTrailsThresholds.VIA_MAX_SPACING_METERS

    fun usable(index: Int) =
        cumulative[index] - start >= PhoneSnapTrailsThresholds.TURN_MIN_SPACING_METERS &&
            end - cumulative[index] >= PhoneSnapTrailsThresholds.TURN_MIN_SPACING_METERS &&
            cumulative[index] <= reach
    var index =
        (last + 1 until cumulative.size).firstOrNull { candidate ->
            usable(candidate) && turns[candidate] >= PhoneSnapTrailsThresholds.TURN_ANGLE_DEGREES
        } ?: return null
    while (index + 1 < cumulative.size && usable(index + 1) && turns[index + 1] > turns[index]) index++
    return index
}

/** A via 150 to 250 m on: the sharpest bend there, else nearest 200 m; the next point after a long GPS gap. */
private fun nextSpacedVia(
    last: Int,
    cumulative: List<Double>,
    turns: DoubleArray,
): Int {
    val start = cumulative[last]
    val window =
        (last + 1 until cumulative.size).filter { index ->
            cumulative[index] - start in
                PhoneSnapTrailsThresholds.VIA_MIN_SPACING_METERS..PhoneSnapTrailsThresholds.VIA_MAX_SPACING_METERS
        }
    val bend = window.maxByOrNull { turns[it] }
    return when {
        bend == null -> last + 1
        turns[bend] >= PhoneSnapTrailsThresholds.BEND_ANGLE_DEGREES -> bend
        else -> window.minBy { abs(cumulative[it] - start - PhoneSnapTrailsThresholds.VIA_TARGET_SPACING_METERS) }
    }
}

/**
 * The farthest any part of [from] lies from the line [to], in metres. [from] is sampled every
 * [PhoneSnapTrailsThresholds.COMPARE_STEP_METERS] along its length, not only at its points.
 */
internal fun phoneSnapMaxDeviationMeters(
    from: List<GeoPoint>,
    to: List<GeoPoint>,
): Double {
    if (from.isEmpty() || to.isEmpty()) return Double.POSITIVE_INFINITY
    val plane = PhoneSnapPlane(from.first())
    val line = to.map(plane::project)
    return densified(from.map(plane::project)).maxOf { point -> distanceToLine(point, line) }
}

/** The length of [points] as a line, in metres. */
internal fun phoneSnapLengthMeters(points: List<GeoPoint>): Double {
    val cumulative = buildCumulativeDistancesMeters(points)
    return cumulative.lastOrNull() ?: 0.0
}

/** The point of [candidates] nearest [target]; for filling a routed point's missing elevation. */
internal fun <T> nearestPhoneSnapPoint(
    target: GeoPoint,
    candidates: List<T>,
    location: (T) -> GeoPoint,
): T? {
    val plane = PhoneSnapPlane(target)
    val origin = plane.project(target)
    return candidates.minByOrNull { candidate ->
        val point = plane.project(location(candidate))
        hypot(point.x - origin.x, point.y - origin.y)
    }
}

private data class PlanePoint(
    val x: Double,
    val y: Double,
) {
    fun toward(
        other: PlanePoint,
        fraction: Double,
    ) = PlanePoint(x + (other.x - x) * fraction, y + (other.y - y) * fraction)
}

/** A flat projection in metres around one point: exact enough for the few hundred metres of one leg. */
private class PhoneSnapPlane(
    reference: GeoPoint,
) {
    private val metersPerDegreeLongitude = METERS_PER_DEGREE * cos(Math.toRadians(reference.latitude))

    fun project(point: GeoPoint): PlanePoint {
        val x = point.longitude * metersPerDegreeLongitude
        return PlanePoint(x, point.latitude * METERS_PER_DEGREE)
    }
}

private fun densified(line: List<PlanePoint>): List<PlanePoint> =
    buildList {
        add(line.first())
        for ((start, end) in line.zipWithNext()) {
            val length = hypot(end.x - start.x, end.y - start.y)
            val steps = (length / PhoneSnapTrailsThresholds.COMPARE_STEP_METERS).toInt()
            for (step in 1..steps) {
                val fraction = step * PhoneSnapTrailsThresholds.COMPARE_STEP_METERS / length
                if (fraction < 1.0) add(start.toward(end, fraction))
            }
            add(end)
        }
    }

private fun distanceToLine(
    point: PlanePoint,
    line: List<PlanePoint>,
): Double {
    if (line.size == 1) return hypot(point.x - line[0].x, point.y - line[0].y)
    return line.zipWithNext().minOf { (start, end) -> distanceToSegment(point, start, end) }
}

private fun distanceToSegment(
    point: PlanePoint,
    start: PlanePoint,
    end: PlanePoint,
): Double {
    val dx = end.x - start.x
    val dy = end.y - start.y
    val lengthSquared = dx * dx + dy * dy
    val along = (point.x - start.x) * dx + (point.y - start.y) * dy
    val fraction = if (lengthSquared == 0.0) 0.0 else (along / lengthSquared).coerceIn(0.0, 1.0)
    return hypot(point.x - (start.x + dx * fraction), point.y - (start.y + dy * fraction))
}

/** Matches trailcore's haversine Earth radius (6,371 km). */
private const val METERS_PER_DEGREE = 6_371_000.0 * Math.PI / 180.0
private const val FULL_TURN_DEGREES = 360.0
private const val HALF_TURN_DEGREES = 180.0
