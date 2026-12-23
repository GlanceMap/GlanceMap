package com.glancemap.trailcore.guidance

import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.geo.RouteProjectionConfig
import com.glancemap.trailcore.geo.haversineDistanceMeters
import com.glancemap.trailcore.geo.projectPointOntoRoute
import com.glancemap.trailcore.profile.TrailPoint
import kotlin.math.abs

/**
 * Matches locations to one route. The route is split into its continuous segments and measured
 * once, because guidance matches every GPS fix of a hike against the same route.
 */
internal class TrailRouteMatcher(
    trackPoints: List<TrailPoint>,
    cumulativeDistancesMeters: List<Double>,
) {
    val locations: List<GeoPoint> = trackPoints.map(TrailPoint::location)

    private val segments: List<ContinuousSegment> =
        if (trackPoints.size < 2 || cumulativeDistancesMeters.size != trackPoints.size) {
            emptyList()
        } else {
            continuousSegments(trackPoints, cumulativeDistancesMeters)
        }

    /** Never invents a line across a gap; keeps the match near the previous progress when it can. */
    fun project(
        location: GeoPoint,
        previousDistanceFromStartMeters: Double?,
    ): TrailGuidanceProjection? {
        val previous = previousDistanceFromStartMeters?.takeIf { it.isFinite() && it >= 0.0 }
        val candidates = segments.mapNotNull { it.project(location, previous) }
        val nearest = candidates.minByOrNull(TrailGuidanceProjection::distanceToRouteMeters)
        return if (nearest == null || previous == null) {
            nearest
        } else {
            candidates.continuing(previous, nearest) ?: nearest
        }
    }

    private fun List<TrailGuidanceProjection>.continuing(
        previous: Double,
        nearest: TrailGuidanceProjection,
    ): TrailGuidanceProjection? {
        val config = RouteProjectionConfig()
        return asSequence()
            .filter {
                it.distanceFromStartMeters >= previous - config.maximumBacktrackMeters &&
                    it.distanceFromStartMeters <= previous + config.maximumForwardJumpMeters
            }.minByOrNull { candidate ->
                candidate.distanceToRouteMeters +
                    abs(candidate.distanceFromStartMeters - previous) * config.progressPenalty
            }?.takeIf { it.distanceToRouteMeters <= nearest.distanceToRouteMeters + config.relockAdvantageMeters }
    }

    private fun continuousSegments(
        trackPoints: List<TrailPoint>,
        cumulativeDistancesMeters: List<Double>,
    ): List<ContinuousSegment> =
        buildList {
            var start = 0
            for (index in 1..trackPoints.size) {
                val endsSegment = index == trackPoints.size || trackPoints[index].startsNewSegment
                if (!endsSegment) continue
                // A lone point between two gaps has no line to match.
                if (index - start > 1) {
                    add(ContinuousSegment(start, locations.subList(start, index), cumulativeDistancesMeters[start]))
                }
                start = index
            }
        }
}

private class ContinuousSegment(
    private val firstPointIndex: Int,
    private val points: List<GeoPoint>,
    private val startDistanceMeters: Double,
) {
    private val distancesMeters =
        DoubleArray(points.size).also { distances ->
            for (index in 1 until points.size) {
                distances[index] = distances[index - 1] + haversineDistanceMeters(points[index - 1], points[index])
            }
        }

    fun project(
        location: GeoPoint,
        previousDistanceFromStartMeters: Double?,
    ): TrailGuidanceProjection? =
        projectPointOntoRoute(
            points = points,
            cumulativeDistancesMeters = distancesMeters,
            point = location,
            previousDistanceFromStartMeters =
                previousDistanceFromStartMeters
                    ?.minus(startDistanceMeters)
                    ?.takeIf { it >= 0.0 && it <= distancesMeters.last() },
        )?.let { projection ->
            TrailGuidanceProjection(
                segmentIndex = firstPointIndex + projection.segmentIndex,
                t = projection.segmentFraction,
                distanceFromStartMeters = startDistanceMeters + projection.distanceFromStartMeters,
                distanceToRouteMeters = projection.distanceToRouteMeters,
            )
        }
}
