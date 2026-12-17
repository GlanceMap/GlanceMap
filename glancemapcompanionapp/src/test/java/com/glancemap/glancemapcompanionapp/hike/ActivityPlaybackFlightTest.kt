package com.glancemap.glancemapcompanionapp.hike

import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.geo.haversineDistanceMeters
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import kotlin.math.abs

private const val FRAME = 1.0 / 60

class ActivityPlaybackFlightTest {
    private class Track(
        val points: List<GeoPoint>,
    ) : ActivityPlaybackTimeline {
        private val distances =
            points.zipWithNext(::haversineDistanceMeters).runningFold(0.0, Double::plus)
        override val durationMillis = 1_000L
        override val start: Instant? = null
        override val isEstimated = true
        override val totalDistanceMeters = distances.last()

        override fun positionAt(elapsedMillis: Long) = null

        override fun locationAt(distanceMeters: Double): GeoPoint {
            val next = distances.indexOfFirst { it >= distanceMeters }.let { if (it < 0) points.lastIndex else it }
            if (next == 0) return points.first()
            val part = (distanceMeters - distances[next - 1]) / (distances[next] - distances[next - 1])
            val (a, b) = points[next - 1] to points[next]
            val t = part.coerceIn(0.0, 1.0)
            return GeoPoint(
                a.latitude + (b.latitude - a.latitude) * t,
                a.longitude + (b.longitude - a.longitude) * t,
            )
        }
    }

    /** Legs of about 150 m going east and west while the track climbs north 40 m at each turn. */
    private val switchbacks =
        Track((0..40).map { GeoPoint(46.0 + it * 0.00036, if (it % 2 == 0) 7.0 else 7.00195) })

    private fun turn(
        a: Double,
        b: Double,
    ) = abs((a - b + 540) % 360 - 180)

    @Test
    fun `a longer or faster flight looks from further back and further ahead`() {
        val short = activityPlaybackFlight(5_000.0, 120)
        val long = activityPlaybackFlight(30_000.0, 30)

        assertEquals(1_500.0, short.rangeMeters, 0.0)
        assertEquals(500.0, short.lookAheadMeters, 0.0)
        assertEquals(6_000.0, long.rangeMeters, 0.0)
        assertEquals(3_000.0, long.lookAheadMeters, 0.0)
        assertTrue(activityPlaybackFlight(300.0, 30).lookAheadMeters <= 150.0)
    }

    @Test
    fun `a straight track is looked along up to its last point`() {
        val east = Track(listOf(GeoPoint(46.0, 7.0), GeoPoint(46.0, 7.05)))

        listOf(0.0, 2_000.0, east.totalDistanceMeters).forEach { distance ->
            assertEquals(90.0, requireNotNull(activityPlaybackHeading(east, distance, 500.0)), 0.5)
        }
    }

    @Test
    fun `the camera keeps looking up a switchback climb`() {
        val flight = activityPlaybackFlight(switchbacks.totalDistanceMeters, 60)
        val rig = ActivityPlaybackRig(switchbacks.points.first(), 0.0, flight.rangeMeters)
        var distance = 0.0
        var previous = 0.0
        while (distance < switchbacks.totalDistanceMeters) {
            val target = activityPlaybackHeading(switchbacks, distance, flight.lookAheadMeters)
            val pose = rig.update(switchbacks.locationAt(distance), target, flight, FRAME)
            assertTrue("heading ${pose.headingDegrees} at $distance", turn(pose.headingDegrees, 0.0) < 60.0)
            assertTrue(turn(pose.headingDegrees, previous) <= 45.0 * FRAME + 1e-6)
            previous = pose.headingDegrees
            distance += flight.speedMetersPerSecond * FRAME
        }
    }

    @Test
    fun `no direction is invented where the track doubles back`() {
        val outAndBack = Track(listOf(GeoPoint(46.0, 7.0), GeoPoint(46.0, 7.01), GeoPoint(46.0, 7.0)))
        val headings =
            (0..200).map { activityPlaybackHeading(outAndBack, outAndBack.totalDistanceMeters * it / 200, 500.0) }

        assertTrue(headings.any { it == null })
        assertEquals(90.0, requireNotNull(headings.first()), 0.5)
        assertEquals(270.0, requireNotNull(headings.last()), 0.5)
    }

    @Test
    fun `the camera stays on a moving marker and glides to a jump`() {
        val flight = activityPlaybackFlight(10_000.0, 60)
        val start = GeoPoint(46.0, 7.0)
        val rig = ActivityPlaybackRig(start, 90.0, flight.rangeMeters)
        rig.update(start, 90.0, flight, FRAME)
        val stepped = GeoPoint(46.0, 7.00003)
        assertEquals(stepped.longitude, rig.update(stepped, 90.0, flight, FRAME).center.longitude, 1e-9)

        val far = GeoPoint(46.02, 7.0)
        val first = rig.update(far, 90.0, flight, FRAME)
        assertTrue(haversineDistanceMeters(first.center, far) > 1_500.0)
        assertTrue(!first.isSettled)
        val settled = generateSequence { rig.update(far, 90.0, flight, FRAME) }.take(300).last()
        assertEquals(far, settled.center)
        assertTrue(settled.isSettled)
    }

    @Test
    fun `a pinched zoom is kept until the flyover length changes`() {
        val minute = activityPlaybackFlight(30_000.0, 60)
        val rig = ActivityPlaybackRig(GeoPoint(46.0, 7.0), 0.0, 900.0)
        rig.chooseRange(900.0, minute)
        val place = GeoPoint(46.0, 7.0)

        assertEquals(900.0, rig.update(place, 0.0, minute, FRAME).rangeMeters, 1e-9)
        val half = activityPlaybackFlight(30_000.0, 30)
        val later = generateSequence { rig.update(place, 0.0, half, FRAME) }.take(600).last()
        assertEquals(half.rangeMeters, later.rangeMeters, half.rangeMeters * 0.01)
    }

    @Test
    fun `an unclear direction holds the heading`() {
        val flight = activityPlaybackFlight(10_000.0, 60)
        val rig = ActivityPlaybackRig(GeoPoint(46.0, 7.0), 123.0, flight.rangeMeters)

        assertNull(activityPlaybackHeading(Track(listOf(GeoPoint(46.0, 7.0), GeoPoint(46.0, 7.0))), 0.0, 500.0))
        assertEquals(123.0, rig.update(GeoPoint(46.0, 7.0), null, flight, FRAME).headingDegrees, 1e-9)
    }
}
