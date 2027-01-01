package com.glancemap.glancemapcompanionapp.map.gpx

import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.geo.haversineDistanceMeters
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class PhoneMapGpxTrackHitTest {
    private val start = GeoPoint(45.0, 6.0)
    private val end = GeoPoint(45.0, 6.01)

    private fun overlay(
        id: String,
        vararg segments: PhoneMapRouteSegment,
    ) = PhoneMapGpxOverlay(id, id, segments.toList())

    @Test
    fun aTapWithinTheToleranceHitsTheTrackAndOneBeyondItDoesNot() {
        val track = overlay("a", PhoneMapRouteSegment(listOf(start, end)))
        // 0.0001° of latitude is about 11 m.
        val tap = GeoPoint(45.0001, 6.005)

        val hit = phoneMapGpxTrackHit(listOf(track), tap) { 20.0 }

        assertNotNull(hit)
        assertEquals(11.1, requireNotNull(hit).distanceToTapMeters, 0.2)
        assertNull(phoneMapGpxTrackHit(listOf(track), tap) { 10.0 })
    }

    @Test
    fun overlappingTracksGoToTheNearestLineThenToTheOneDrawnOnTop() {
        val lower = overlay("lower", PhoneMapRouteSegment(listOf(start, end)))
        val upper = overlay("upper", PhoneMapRouteSegment(listOf(GeoPoint(45.0002, 6.0), GeoPoint(45.0002, 6.01))))
        val same = overlay("same", PhoneMapRouteSegment(listOf(start, end)))

        assertEquals("upper", phoneMapGpxTrackHit(listOf(lower, upper), GeoPoint(45.00015, 6.005)) { 30.0 }?.overlayId)
        assertEquals("lower", phoneMapGpxTrackHit(listOf(lower, upper), GeoPoint(45.00005, 6.005)) { 30.0 }?.overlayId)
        assertEquals("same", phoneMapGpxTrackHit(listOf(lower, same), GeoPoint(45.0001, 6.005)) { 30.0 }?.overlayId)
    }

    @Test
    fun theTappedPointCarriesItsDistanceFromTheStartAndItsInterpolatedElevation() {
        val track = overlay("a", PhoneMapRouteSegment(listOf(start, end), listOf(100.0, 200.0)))

        val hit = requireNotNull(phoneMapGpxTrackHit(listOf(track), GeoPoint(45.0001, 6.005)) { 20.0 })

        assertEquals(haversineDistanceMeters(start, GeoPoint(45.0, 6.005)), hit.distanceFromStartMeters, 1.0)
        assertEquals(150.0, requireNotNull(hit.elevationMeters), 0.5)
        assertEquals(6.005, hit.point.longitude, 1e-6)
        assertEquals(45.0, hit.point.latitude, 1e-9)
    }

    @Test
    fun aTrackWithoutElevationGivesNone() {
        val track = overlay("a", PhoneMapRouteSegment(listOf(start, end)))

        assertNull(phoneMapGpxTrackHit(listOf(track), GeoPoint(45.0, 6.005)) { 20.0 }?.elevationMeters)
    }

    @Test
    fun gapsAreNotTappableAndTheJumpBetweenSegmentsIsNotWalked() {
        val first = PhoneMapRouteSegment(listOf(start, GeoPoint(45.0, 6.001)))
        val gap = PhoneMapRouteSegment(listOf(GeoPoint(45.0, 6.001), GeoPoint(45.001, 6.002)), isGap = true)
        val second = PhoneMapRouteSegment(listOf(GeoPoint(45.001, 6.002), GeoPoint(45.001, 6.004)))
        val track = overlay("a", first, gap, second)

        assertNull(phoneMapGpxTrackHit(listOf(track), GeoPoint(45.0005, 6.0015)) { 20.0 })
        val hit = requireNotNull(phoneMapGpxTrackHit(listOf(track), GeoPoint(45.001, 6.003)) { 20.0 })
        val expected =
            haversineDistanceMeters(start, GeoPoint(45.0, 6.001)) +
                haversineDistanceMeters(GeoPoint(45.001, 6.002), GeoPoint(45.001, 6.003))
        assertEquals(expected, hit.distanceFromStartMeters, 1.0)
    }

    @Test
    fun aProfileGivesTheElevationAtADistanceWhereItHasOne() {
        val profile = listOf(0.0 to 100.0, 100.0 to 200.0, 200.0 to null)

        assertEquals(150.0, requireNotNull(phoneMapProfileElevationAt(profile, 50.0)), 1e-9)
        assertEquals(200.0, requireNotNull(phoneMapProfileElevationAt(profile, 150.0)), 1e-9)
        assertEquals(100.0, requireNotNull(phoneMapProfileElevationAt(profile, -5.0)), 1e-9)
        assertNull(phoneMapProfileElevationAt(profile, 300.0))
        assertNull(phoneMapProfileElevationAt(emptyList(), 10.0))
    }
}
