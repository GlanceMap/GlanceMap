package com.glancemap.glancemapcompanionapp.map.routetools

import com.glancemap.glancemapcompanionapp.library.PhoneLibraryActivity
import com.glancemap.glancemapcompanionapp.routes.ParsedCompanionRoute
import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.geo.buildCumulativeDistancesMeters
import com.glancemap.trailcore.profile.TrailGuidanceHint
import com.glancemap.trailcore.profile.TrailGuidanceHintSource
import com.glancemap.trailcore.profile.TrailPoint
import com.glancemap.trailcore.routing.BRouterRoutePreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos

class PhoneSnapTrailsTest {
    private val origin = GeoPoint(46.0, 6.0)

    /** A point [east] and [north] metres from [origin]. */
    private fun at(
        east: Double,
        north: Double,
    ) = GeoPoint(
        latitude = origin.latitude + north / METERS_PER_DEGREE,
        longitude = origin.longitude + east / (METERS_PER_DEGREE * cos(Math.toRadians(origin.latitude))),
    )

    /** A straight line north, one point every [step] metres. */
    private fun straight(
        lengthMeters: Double,
        step: Double = 10.0,
        east: Double = 0.0,
    ): List<GeoPoint> = (0..(lengthMeters / step).toInt()).map { at(east, it * step) }

    private fun List<GeoPoint>.trail(elevation: Double? = null) = map { TrailPoint(it, elevation) }

    @Test
    fun straightRecordingGetsViasEvery150To250MetresAndKeepsBothEnds() {
        val points = straight(1_000.0)
        val vias = phoneSnapViaIndices(points)
        val cumulative = buildCumulativeDistancesMeters(points)

        assertEquals(0, vias.first())
        assertEquals(points.lastIndex, vias.last())
        vias.zipWithNext().dropLast(1).forEach { (from, to) ->
            val spacing = cumulative[to] - cumulative[from]
            assertTrue("spacing $spacing", spacing in 150.0..250.0)
        }
        assertTrue(cumulative.last() - cumulative[vias[vias.lastIndex - 1]] <= 250.0)
    }

    @Test
    fun shortRecordingIsOneLeg() {
        assertEquals(listOf(0, 10), phoneSnapViaIndices(straight(100.0)))
    }

    @Test
    fun switchbackGetsAViaAtItsApex() {
        // 100 m north, then back south 40 m to the east: a hairpin whose arms are close together.
        val up = straight(100.0)
        val down = (1..10).map { at(40.0 * it / 10.0, 100.0) } + (1..10).map { at(40.0, 100.0 - it * 10.0) }
        val points = up + down
        val vias = phoneSnapViaIndices(points)

        val apex = vias.drop(1).dropLast(1)
        assertTrue("vias $vias", apex.isNotEmpty())
        apex.forEach { index -> assertTrue("via at $index", points[index].latitude > at(0.0, 80.0).latitude) }
    }

    @Test
    fun turnAnglesAreNearZeroOnStraightAndLargeAtACorner() {
        val points = straight(100.0) + (1..10).map { at(it * 10.0, 100.0) }
        val angles = phoneSnapTurnAngles(points)

        assertTrue(angles[5] < 1.0)
        assertTrue(angles[10] > 80.0)
    }

    @Test
    fun routedLegOnTheRecordingIsSnapped() {
        val recorded = straight(200.0)
        val routed = straight(200.0, step = 25.0, east = 8.0)

        assertEquals(PhoneSnapLegOutcome.SNAPPED, phoneSnapLegOutcome(recorded, routed))
    }

    @Test
    fun routedLegLeavingTheCorridorIsKeptAsRecorded() {
        val recorded = straight(200.0)
        val routed = listOf(at(0.0, 0.0), at(50.0, 100.0), at(0.0, 200.0))

        assertEquals(PhoneSnapLegOutcome.TOO_FAR, phoneSnapLegOutcome(recorded, routed))
    }

    @Test
    fun shortcutAcrossASwitchbackIsKeptAsRecorded() {
        // The recording goes 100 m up and back; a routed line between the ends never reaches the apex.
        val recorded = straight(100.0) + (1..10).map { at(30.0, 100.0 - it * 10.0) }
        val routed = listOf(at(0.0, 0.0), at(30.0, 0.0))

        assertEquals(PhoneSnapLegOutcome.TOO_FAR, phoneSnapLegOutcome(recorded, routed))
    }

    @Test
    fun routedLegMuchLongerThanTheRecordingIsKeptAsRecorded() {
        val recorded = straight(200.0)
        // Stays within 30 m but zigzags to about 1.6 times the length.
        val routed = (0..20).map { at(if (it % 2 == 0) 0.0 else 30.0, it * 10.0) }

        assertEquals(PhoneSnapLegOutcome.TOO_LONG, phoneSnapLegOutcome(recorded, routed))
    }

    @Test
    fun legBRouterCouldNotRouteIsNotRouted() {
        assertEquals(PhoneSnapLegOutcome.NOT_ROUTED, phoneSnapLegOutcome(straight(200.0), null))
    }

    @Test
    fun joiningUsesSnappedLegsAndRecordedOnesAndDropsDuplicates() {
        val first = straight(200.0).trail(1_000.0)
        val second = (0..20).map { at(0.0, 200.0 + it * 10.0) }.trail(1_100.0)
        val snappedRoute =
            straight(200.0, step = 50.0, east = 5.0).mapIndexed { index, point ->
                TrailPoint(
                    point,
                    elevationMeters = if (index == 1) null else 900.0,
                    guidanceHint = TrailGuidanceHint("turn", "TL", TrailGuidanceHintSource.BROUTER),
                    hasTimestamp = true,
                )
            }
        val detour = listOf(at(0.0, 200.0), at(80.0, 300.0), at(0.0, 400.0)).trail()

        val result = phoneSnapResult(listOf(PhoneSnapLeg(first, snappedRoute), PhoneSnapLeg(second, detour)))

        assertEquals(listOf(PhoneSnapLegOutcome.SNAPPED, PhoneSnapLegOutcome.TOO_FAR), result.outcomes)
        // Five routed points, then every recorded point of the second leg (its start is 5 m from the routed end).
        assertEquals(5 + second.size, result.points.size)
        assertEquals(1_000.0, result.points[1].elevationMeters!!, 0.0)
        assertEquals(900.0, result.points[0].elevationMeters!!, 0.0)
        assertTrue(result.points.all { it.guidanceHint == null && !it.hasTimestamp && !it.startsNewSegment })
        assertEquals(1_100.0, result.points.last().elevationMeters!!, 0.0)
    }

    @Test
    fun joiningKeepsDistinctPointsOnly() {
        val leg = listOf(at(0.0, 0.0), at(0.0, 0.1), at(0.0, 100.0)).trail()
        val result = phoneSnapResult(listOf(PhoneSnapLeg(leg, null)))

        assertEquals(2, result.points.size)
        assertNull(result.points.first().elevationMeters)
    }

    @Test
    fun snappedPercentIsByDistanceAndNeverRoundsToAllOrNothing() {
        assertEquals(92, PhoneSnapResult(emptyList(), emptyList(), 920.0, 80.0).snappedPercent)
        assertEquals(99, PhoneSnapResult(emptyList(), emptyList(), 9_999.0, 1.0).snappedPercent)
        assertEquals(1, PhoneSnapResult(emptyList(), emptyList(), 1.0, 9_999.0).snappedPercent)
        assertEquals(100, PhoneSnapResult(emptyList(), emptyList(), 500.0, 0.0).snappedPercent)
        assertEquals(0, PhoneSnapResult(emptyList(), emptyList(), 0.0, 0.0).snappedPercent)
    }

    @Test
    fun snappedRouteIsNamedAfterTheRecording() {
        assertEquals("Morning hike (snapped)", phoneSnappedRouteTitle("Morning hike", "%1\$s (snapped)"))
        assertEquals("Col du Lac (snapped)", phoneSnappedRouteTitle(" Col du Lac.GPX ", "%1\$s (snapped)"))
        assertEquals("Tour (angepasst)", phoneSnappedRouteTitle("Tour", "%1\$s (angepasst)"))
    }

    @Test
    fun routingStyleFollowsTheActivity() {
        val hike = PhoneRouteOptions(preset = BRouterRoutePreset.PREFER_TRAILS)
        val bike = PhoneRouteOptions(preset = BRouterRoutePreset.BIKE_MTB)

        assertEquals(BRouterRoutePreset.PREFER_TRAILS, phoneSnapRouteOptions(hike, PhoneLibraryActivity.HIKE).preset)
        assertEquals(BRouterRoutePreset.BIKE_TOURING, phoneSnapRouteOptions(hike, PhoneLibraryActivity.BIKE).preset)
        assertEquals(BRouterRoutePreset.BIKE_MTB, phoneSnapRouteOptions(bike, PhoneLibraryActivity.BIKE).preset)
        assertEquals(BRouterRoutePreset.BALANCED_HIKE, phoneSnapRouteOptions(bike, PhoneLibraryActivity.HIKE).preset)
    }

    @Test
    fun onlyAFileWithTimesOrActivityStatisticsIsARecording() {
        val planned = straight(100.0).trail()
        val timed = planned.map { it.copy(hasTimestamp = true) }

        assertFalse(ParsedCompanionRoute(null, planned, emptyList()).isRecording())
        assertTrue(ParsedCompanionRoute(null, timed, emptyList()).isRecording())
    }

    private companion object {
        const val METERS_PER_DEGREE = 6_371_000.0 * Math.PI / 180.0
    }
}
