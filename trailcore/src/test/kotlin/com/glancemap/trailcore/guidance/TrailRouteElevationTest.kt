package com.glancemap.trailcore.guidance

import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.profile.TrailPoint
import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.math.abs
import kotlin.random.Random

class TrailRouteElevationTest {
    @Test
    fun givesTheSameElevationAsReadingTheRouteFromTheStart() {
        val random = Random(7)
        repeat(200) {
            val session = randomSession(random)
            repeat(40) {
                val distance = random.nextDouble(-5.0, session.totalDistanceMeters + 5.0)
                assertEquals(readFromTheStart(session, distance), routeElevationAtDistance(session, distance))
            }
        }
    }

    private fun randomSession(random: Random): TrailGuidanceSession {
        val steps = List(random.nextInt(1, 30)) { if (random.nextInt(4) == 0) 0.0 else random.nextDouble(12.0) }
        val distances = steps.runningFold(0.0, Double::plus)
        return TrailGuidanceSession(
            trackId = "route",
            trackTitle = "Route",
            trackPoints =
                distances.map {
                    val elevation = if (random.nextInt(8) == 0) null else random.nextDouble(900.0)
                    TrailPoint(GeoPoint(45.0, 6.0), elevationMeters = elevation)
                },
            cumulativeDistancesMeters = distances,
            totalDistanceMeters = distances.last(),
            instructions = emptyList(),
        )
    }

    /** The plain search that the binary search replaced. */
    private fun readFromTheStart(
        session: TrailGuidanceSession,
        distanceMeters: Double,
    ): Double? {
        val distances = session.cumulativeDistancesMeters
        val elevations = session.trackPoints.map { it.elevationMeters }
        val target = distanceMeters.coerceIn(0.0, session.totalDistanceMeters)
        val near = distances.indexOfFirst { abs(it - target) <= 0.5 }
        val start = (0 until distances.lastIndex).firstOrNull { target in distances[it]..distances[it + 1] } ?: 0
        val from = elevations[start]
        val to = elevations.getOrNull(start + 1)
        return when {
            near >= 0 -> elevations[near]
            from == null || to == null -> null
            else -> from + (to - from) * ((target - distances[start]) / (distances[start + 1] - distances[start]))
        }
    }
}
