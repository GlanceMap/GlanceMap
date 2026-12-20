package com.glancemap.glancemapcompanionapp.hike

import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.geo.haversineDistanceMeters
import com.glancemap.trailcore.profile.TrailPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class ActivityPlaybackTimelineTest {
    private val departure = Instant.parse("2026-12-16T08:00:00Z")

    private fun points(vararg times: Long?) =
        times.mapIndexed { index, time ->
            val place = GeoPoint(46.0, 11.0 + index * 0.01)
            TrailPoint(place, timestampMillis = time)
        }

    private fun timeline(
        model: PhoneHikeRouteModel,
        checkpoints: List<PhoneHikeCheckpoint> = emptyList(),
        departure: Instant? = null,
    ) = activityPlaybackTimeline(
        model,
        PhoneHikeTimeline(model, PhoneHikePlan(model.route.id, checkpoints = checkpoints)),
        departure,
    )

    @Test
    fun `recorded times are played when most of the track has them`() {
        val model = PhoneHikeRouteModel(hikeRoute(points(1_000, 61_000, null, 121_000)))
        val timeline = timeline(model, departure = departure)

        assertFalse(timeline.isEstimated)
        assertEquals(Instant.ofEpochMilli(1_000), timeline.start)
        assertEquals(120_000L, timeline.durationMillis)
        val position = requireNotNull(timeline.positionAt(30_000))
        assertEquals(11.005, position.location.longitude, 1e-9)
        assertEquals(model.totalDistanceMeters / 6, position.distanceMeters, 0.5)
        assertNull(timeline.positionAt(90_000))
    }

    @Test
    fun `a route without usable times plays the planned timeline`() {
        val untimed = points(null, null, null)
        val backwards = points(3_000, 2_000, 1_000)
        val onlyEnds = points(1_000, null, null, null, 9_000)
        listOf(untimed, backwards, onlyEnds).forEach { points ->
            val model = PhoneHikeRouteModel(hikeRoute(points))
            val timeline = timeline(model)

            assertTrue(timeline.isEstimated)
            assertEquals(model.totalSeconds * 1_000, timeline.durationMillis.toDouble(), 1.0)
            assertEquals(points.first().location, timeline.positionAt(0)?.location)
            assertEquals(points.last().location, timeline.positionAt(timeline.durationMillis + 1)?.location)
        }
    }

    @Test
    fun `an estimate has a clock time only with a departure`() {
        val model = PhoneHikeRouteModel(hikeRoute())

        assertNull(timeline(model).start)
        assertEquals(departure, timeline(model, departure = departure).start)
    }

    @Test
    fun `the sampled plan matches the exact one, also around stops`() {
        val checkpoints = listOf(checkpoint(0, .25, 10), checkpoint(1, .5, 20))
        listOf(false, true).forEach { reversed ->
            val model = PhoneHikeRouteModel(hikeRoute(), reversed)
            val exact = PhoneHikeTimeline(model, PhoneHikePlan(model.route.id, checkpoints = checkpoints))
            val sampled = timeline(model, checkpoints)

            (0..500).forEach { step ->
                val seconds = exact.totalSeconds * step / 500
                val expected = exact.atSeconds(seconds).distanceMeters
                val actual = requireNotNull(sampled.positionAt((seconds * 1_000).toLong()))
                assertEquals("at $seconds s", expected, actual.distanceMeters, 2.0)
            }
        }
    }

    @Test
    fun `a planned stop keeps the marker in place`() {
        val model = PhoneHikeRouteModel(hikeRoute())
        val checkpoint = checkpoint(0, .5, 15)
        val stop = requireNotNull(model.position(0, .5))
        val timeline = timeline(model, listOf(checkpoint))

        val during = requireNotNull(timeline.positionAt(((stop.elapsedSeconds + 450) * 1_000).toLong()))
        assertEquals(stop.distanceMeters, during.distanceMeters, 0.01)
    }

    @Test
    fun `a recording runs in its own direction when the plan is reversed`() {
        val model = PhoneHikeRouteModel(hikeRoute(points(1_000, 2_000, 3_000)), reversed = true)
        val timeline = timeline(model)

        val early = requireNotNull(timeline.positionAt(500))
        val late = requireNotNull(timeline.positionAt(1_500))
        assertTrue(early.distanceMeters < late.distanceMeters)
        listOf(early, late).forEach { position ->
            val onTrack = requireNotNull(timeline.locationAt(position.distanceMeters))
            assertEquals(0.0, haversineDistanceMeters(position.location, onTrack), 0.5)
        }
    }

    @Test
    fun `a recording is placed on the planned graph by the distance it reached, both ways`() {
        listOf(false, true).forEach { reversed ->
            val model = PhoneHikeRouteModel(hikeRoute(points(1_000, 61_000, 121_000, 181_000, 241_000)), reversed)
            val planned = PhoneHikeTimeline(model, PhoneHikePlan(model.route.id))
            val timeline = activityPlaybackTimeline(model, planned, null)
            val quarter = model.totalDistanceMeters / 4
            val modelMeters = if (reversed) model.totalDistanceMeters - quarter else quarter
            val expected = planned.secondsAt(requireNotNull(model.atDistance(modelMeters)))

            assertEquals(expected, timeline.plannedSecondsAt(60_000), 1.0)
            assertEquals(60_000.0, timeline.elapsedAtPlannedSeconds(expected).toDouble(), 1_000.0)
        }
    }

    @Test
    fun `across a recording gap the graph cursor waits where the gap is, and seeking there lands on its edge`() {
        val points =
            points(1_000, 61_000, 121_000, 181_000).mapIndexed { index, point ->
                point.copy(startsNewSegment = index == 2)
            }
        val model = PhoneHikeRouteModel(hikeRoute(points))
        val planned = PhoneHikeTimeline(model, PhoneHikePlan(model.route.id))
        val timeline = activityPlaybackTimeline(model, planned, null)
        val before = timeline.plannedSecondsAt(60_000)
        val after = timeline.plannedSecondsAt(120_000)

        // The plan joins the segments, so the gap has no length on its graph.
        assertNull(timeline.positionAt(90_000))
        assertEquals(before, timeline.plannedSecondsAt(90_000), 1.0)
        assertEquals(before, after, 1.0)
        assertNotNull(timeline.positionAt(timeline.elapsedAtPlannedSeconds(before)))
    }

    @Test
    fun `an estimate is on the graph at its own planned times`() {
        val model = PhoneHikeRouteModel(hikeRoute())
        val timeline = timeline(model)

        assertEquals(1_234.5, timeline.plannedSecondsAt(1_234_500), 1e-9)
        assertEquals(1_234_500L, timeline.elapsedAtPlannedSeconds(1_234.5))
    }
}
