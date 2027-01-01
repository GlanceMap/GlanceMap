package com.glancemap.trailcore.guidance

import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.geo.RouteProjectionConfig
import com.glancemap.trailcore.geo.haversineDistanceMeters
import com.glancemap.trailcore.geo.projectPointOntoRoute
import com.glancemap.trailcore.profile.TrailPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** Guidance prepares a route once and matches every GPS fix of the hike against it. */
class TrailRouteMatcherTest {
    @Test
    fun everyFixMatchesTheRouteAsASegmentBySegmentSearchDoes() {
        val random = Random(20261223)
        repeat(24) { routeIndex ->
            val route = route(random, pointCount = random.nextInt(2, 260), withGaps = routeIndex % 2 == 0)
            val points = if (routeIndex % 3 == 0) reverseTrailPoints(route) else route
            val session = buildTrailGuidanceSession("route", "Route", points, startReached = true)
            var previous: Double? = null
            repeat(80) { fixIndex ->
                val location = fixNear(random, points, fixIndex, fixCount = 80)

                val expected = referenceMatch(points, session.cumulativeDistancesMeters, location, previous)
                val actual = session.routeMatcher.project(location, previous)

                assertEquals("route $routeIndex fix $fixIndex", expected, actual)
                previous = actual?.distanceFromStartMeters?.takeIf { fixIndex % 9 != 0 }
            }
        }
    }

    @Test
    fun aSessionInUseGivesTheSameDirectionsAsAFreshOne() {
        val random = Random(7)
        val points = route(random, pointCount = 400, withGaps = true)
        val inUse = buildTrailGuidanceSession("route", "Route", points, startReached = true)
        var previous: Double? = null
        repeat(60) { fixIndex ->
            val location = fixNear(random, points, fixIndex, fixCount = 60)
            val fresh = buildTrailGuidanceSession("route", "Route", points, startReached = true)

            val state = computeTrailGuidanceState(inUse, location, previousDistanceFromStartMeters = previous)

            assertEquals(
                computeTrailGuidanceState(fresh, location, previousDistanceFromStartMeters = previous),
                state,
            )
            previous = state.distanceFromStartMeters
        }
    }

    @Test
    fun laterFixesDoNotReadTheWholeRouteAgain() {
        val points = CountingList(route(Random(3), pointCount = 2_000, withGaps = true))
        val session = buildTrailGuidanceSession("route", "Route", points, startReached = true)
        computeTrailGuidanceState(session, points[100].location)

        points.reads = 0
        repeat(10) { computeTrailGuidanceState(session, session.routeLocations[200 + it]) }

        assertTrue("ten fixes read ${points.reads} of 2,000 points", points.reads < 200)
    }

    @Test
    fun aRouteWithoutALineToFollowHasNoMatch() {
        val points = listOf(TrailPoint(GeoPoint(45.0, 6.0)), TrailPoint(GeoPoint(45.1, 6.0), startsNewSegment = true))

        assertNull(projectTrailLocationToRoute(points, location = GeoPoint(45.0, 6.0)))
    }

    /** The documented matching rule, written plainly: each line on its own, then the best of them. */
    private fun referenceMatch(
        points: List<TrailPoint>,
        cumulative: List<Double>,
        location: GeoPoint,
        previous: Double?,
    ): TrailGuidanceProjection? {
        val candidates =
            points.indices
                .filter { it == 0 || points[it].startsNewSegment }
                .plus(points.size)
                .zipWithNext()
                .filter { (start, end) -> end - start > 1 }
                .map { (start, end) ->
                    matchLine(points.subList(start, end), start, cumulative[start], location, previous)
                }
        val nearest = candidates.minByOrNull { it.distanceToRouteMeters } ?: return null
        val config = RouteProjectionConfig()
        val continuing =
            previous?.let { progress ->
                candidates
                    .filter {
                        it.distanceFromStartMeters >= progress - config.maximumBacktrackMeters &&
                            it.distanceFromStartMeters <= progress + config.maximumForwardJumpMeters
                    }.minByOrNull {
                        it.distanceToRouteMeters + abs(it.distanceFromStartMeters - progress) * config.progressPenalty
                    }
            }
        return continuing
            ?.takeIf { it.distanceToRouteMeters <= nearest.distanceToRouteMeters + config.relockAdvantageMeters }
            ?: nearest
    }

    private fun matchLine(
        line: List<TrailPoint>,
        firstIndex: Int,
        startDistance: Double,
        location: GeoPoint,
        previous: Double?,
    ): TrailGuidanceProjection {
        val locations = line.map(TrailPoint::location)
        val distances = locations.zipWithNext(::haversineDistanceMeters).runningFold(0.0, Double::plus)
        val match =
            checkNotNull(
                projectPointOntoRoute(
                    points = locations,
                    cumulativeDistancesMeters = distances,
                    point = location,
                    previousDistanceFromStartMeters =
                        previous?.minus(startDistance)?.takeIf { it in 0.0..distances.last() },
                ),
            )
        return TrailGuidanceProjection(
            segmentIndex = firstIndex + match.segmentIndex,
            t = match.segmentFraction,
            distanceFromStartMeters = startDistance + match.distanceFromStartMeters,
            distanceToRouteMeters = match.distanceToRouteMeters,
        )
    }

    private fun route(
        random: Random,
        pointCount: Int,
        withGaps: Boolean,
    ): List<TrailPoint> {
        var latitude = 45.0
        var longitude = 6.0
        var heading = 0.4
        return List(pointCount) { index ->
            val afterGap = withGaps && index > 0 && random.nextInt(30) == 0
            if (afterGap) latitude += random.nextDouble(-0.003, 0.003)
            val point = TrailPoint(GeoPoint(latitude, longitude), 1_000.0 + index % 50, startsNewSegment = afterGap)
            heading += if (random.nextInt(12) == 0) random.nextDouble(-2.5, 2.5) else random.nextDouble(-0.1, 0.1)
            val step = random.nextDouble(2.0, 20.0)
            latitude += step * cos(heading) / 111_320.0
            longitude += step * sin(heading) / 78_000.0
            point
        }
    }

    /** From start to finish, mostly on the route, sometimes far off it. */
    private fun fixNear(
        random: Random,
        points: List<TrailPoint>,
        fixIndex: Int,
        fixCount: Int,
    ): GeoPoint {
        val base = points[fixIndex * points.lastIndex / (fixCount - 1)].location
        val spread = if (fixIndex % 10 == 5) 0.004 else 0.0001
        return GeoPoint(
            base.latitude + random.nextDouble(-spread, spread),
            base.longitude + random.nextDouble(-spread, spread),
        )
    }

    private class CountingList<T>(
        private val items: List<T>,
    ) : AbstractList<T>() {
        var reads = 0
        override val size: Int get() = items.size

        override fun get(index: Int): T {
            reads++
            return items[index]
        }
    }
}
