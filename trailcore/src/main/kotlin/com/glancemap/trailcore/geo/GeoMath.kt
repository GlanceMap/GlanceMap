package com.glancemap.trailcore.geo

import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** A platform-neutral geographic coordinate used by shared trail calculations. */
data class GeoPoint(
    val latitude: Double,
    val longitude: Double,
) {
    init {
        require(latitude.isFinite() && latitude in -90.0..90.0) {
            "Latitude must be a finite value between -90 and 90 degrees."
        }
        require(longitude.isFinite() && longitude in -180.0..180.0) {
            "Longitude must be a finite value between -180 and 180 degrees."
        }
    }
}

data class RouteProjection(
    val segmentIndex: Int,
    val segmentFraction: Double,
    val distanceFromStartMeters: Double,
    val distanceToRouteMeters: Double,
)

data class RouteProjectionConfig(
    val maximumBacktrackMeters: Double = 45.0,
    val maximumForwardJumpMeters: Double = 300.0,
    val progressPenalty: Double = 0.015,
    val relockAdvantageMeters: Double = 35.0,
)

fun haversineDistanceMeters(
    from: GeoPoint,
    to: GeoPoint,
): Double {
    val earthRadiusMeters = 6_371_000.0
    val deltaLatitude = Math.toRadians(to.latitude - from.latitude)
    val deltaLongitude = Math.toRadians(to.longitude - from.longitude)
    val fromLatitude = Math.toRadians(from.latitude)
    val toLatitude = Math.toRadians(to.latitude)
    val haversine =
        sin(deltaLatitude / 2) * sin(deltaLatitude / 2) +
            cos(fromLatitude) * cos(toLatitude) *
            sin(deltaLongitude / 2) * sin(deltaLongitude / 2)
    return 2 * earthRadiusMeters * asin(min(1.0, sqrt(haversine)))
}

fun initialBearingDegrees(
    from: GeoPoint,
    to: GeoPoint,
): Double {
    val fromLatitude = Math.toRadians(from.latitude)
    val toLatitude = Math.toRadians(to.latitude)
    val deltaLongitude = Math.toRadians(to.longitude - from.longitude)
    val y = sin(deltaLongitude) * cos(toLatitude)
    val x =
        cos(fromLatitude) * sin(toLatitude) -
            sin(fromLatitude) * cos(toLatitude) * cos(deltaLongitude)
    return (Math.toDegrees(atan2(y, x)) + 360.0) % 360.0
}

fun buildCumulativeDistancesMeters(points: List<GeoPoint>): List<Double> {
    if (points.isEmpty()) return emptyList()

    val cumulative = MutableList(points.size) { 0.0 }
    var totalMeters = 0.0
    for (index in 0 until points.lastIndex) {
        totalMeters += haversineDistanceMeters(points[index], points[index + 1])
        cumulative[index + 1] = totalMeters
    }
    return cumulative
}

fun projectPointOntoRoute(
    points: List<GeoPoint>,
    cumulativeDistancesMeters: List<Double> = buildCumulativeDistancesMeters(points),
    point: GeoPoint,
    previousDistanceFromStartMeters: Double? = null,
    config: RouteProjectionConfig = RouteProjectionConfig(),
): RouteProjection? =
    if (points.size < 2 || cumulativeDistancesMeters.size != points.size) {
        null
    } else {
        scanRouteForProjection(points, point, previousDistanceFromStartMeters, config) {
            cumulativeDistancesMeters[it]
        }
    }

/** The same projection for a caller that keeps its distances between fixes as primitives. */
internal fun projectPointOntoRoute(
    points: List<GeoPoint>,
    cumulativeDistancesMeters: DoubleArray,
    point: GeoPoint,
    previousDistanceFromStartMeters: Double?,
): RouteProjection? =
    if (points.size < 2 || cumulativeDistancesMeters.size != points.size) {
        null
    } else {
        scanRouteForProjection(points, point, previousDistanceFromStartMeters, RouteProjectionConfig()) {
            cumulativeDistancesMeters[it]
        }
    }

/**
 * Runs once per GPS fix over the whole route, so it keeps only the two best candidates instead of
 * allocating one per segment. Ties go to the earliest segment.
 */
private inline fun scanRouteForProjection(
    points: List<GeoPoint>,
    point: GeoPoint,
    previousDistanceFromStartMeters: Double?,
    config: RouteProjectionConfig,
    distanceAt: (Int) -> Double,
): RouteProjection {
    val hasPrevious =
        previousDistanceFromStartMeters != null &&
            previousDistanceFromStartMeters.isFinite() &&
            previousDistanceFromStartMeters >= 0.0
    val previousDistance = if (hasPrevious) previousDistanceFromStartMeters ?: 0.0 else 0.0
    val windowStart = previousDistance - config.maximumBacktrackMeters
    val windowEnd = previousDistance + config.maximumForwardJumpMeters
    val nearest = BestRouteCandidate()
    val continuity = BestRouteCandidate()
    var startDistance = distanceAt(0)
    for (index in 0 until points.lastIndex) {
        val start = points[index]
        val end = points[index + 1]
        val metersPerLongitude = max(1.0, METERS_PER_LATITUDE * cos(Math.toRadians(start.latitude)))
        val segmentX = (end.longitude - start.longitude) * metersPerLongitude
        val segmentY = (end.latitude - start.latitude) * METERS_PER_LATITUDE
        val pointX = (point.longitude - start.longitude) * metersPerLongitude
        val pointY = (point.latitude - start.latitude) * METERS_PER_LATITUDE
        val fraction = segmentFraction(segmentX, segmentY, pointX, pointY)
        val deltaX = pointX - segmentX * fraction
        val deltaY = pointY - segmentY * fraction
        val distanceToRoute = sqrt(deltaX * deltaX + deltaY * deltaY)
        val endDistance = distanceAt(index + 1)
        val distanceFromStart = startDistance + (endDistance - startDistance) * fraction
        startDistance = endDistance

        nearest.offer(index, fraction, distanceFromStart, distanceToRoute, score = distanceToRoute)
        if (hasPrevious && distanceFromStart >= windowStart && distanceFromStart <= windowEnd) {
            val penalty = abs(distanceFromStart - previousDistance) * config.progressPenalty
            continuity.offer(index, fraction, distanceFromStart, distanceToRoute, score = distanceToRoute + penalty)
        }
    }
    val keepsProgress =
        continuity.found &&
            continuity.distanceToRouteMeters <= nearest.distanceToRouteMeters + config.relockAdvantageMeters
    return (if (keepsProgress) continuity else nearest).toProjection()
}

private class BestRouteCandidate {
    private var segmentIndex = -1
    private var segmentFraction = 0.0
    private var distanceFromStartMeters = 0.0
    private var score = 0.0
    var distanceToRouteMeters = 0.0
        private set

    val found: Boolean get() = segmentIndex >= 0

    fun offer(
        segmentIndex: Int,
        segmentFraction: Double,
        distanceFromStartMeters: Double,
        distanceToRouteMeters: Double,
        score: Double,
    ) {
        if (found && score >= this.score) return
        this.segmentIndex = segmentIndex
        this.segmentFraction = segmentFraction
        this.distanceFromStartMeters = distanceFromStartMeters
        this.distanceToRouteMeters = distanceToRouteMeters
        this.score = score
    }

    fun toProjection() =
        RouteProjection(
            segmentIndex = segmentIndex,
            segmentFraction = segmentFraction,
            distanceFromStartMeters = distanceFromStartMeters,
            distanceToRouteMeters = distanceToRouteMeters,
        )
}

private const val METERS_PER_LATITUDE = 111_320.0

private fun segmentFraction(
    segmentX: Double,
    segmentY: Double,
    pointX: Double,
    pointY: Double,
): Double {
    val segmentLengthSquared = segmentX * segmentX + segmentY * segmentY
    return if (segmentLengthSquared <= 0.0) {
        0.0
    } else {
        ((pointX * segmentX + pointY * segmentY) / segmentLengthSquared).coerceIn(0.0, 1.0)
    }
}
