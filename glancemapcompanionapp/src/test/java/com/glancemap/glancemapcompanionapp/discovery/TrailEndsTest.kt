package com.glancemap.glancemapcompanionapp.discovery

import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.profile.TrailPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Where a trail starts, and whether it is a loop, from the search alone and from its details. */
class TrailEndsTest {
    private val query = TrailDiscoveryQuery(GeoPoint(47.2, 11.5), radiusMeters = 5000)
    private val areas = waymarkedAreas(query)
    private val start = GeoPoint(47.20, 11.50)

    @Test
    fun aLoopEndsNearItsStartComparedWithItsLength() {
        assertTrue(isTrailLoop(start, start, 5_000.0))
        assertTrue(isTrailLoop(start, north(150.0), 5_000.0))
        assertFalse(isTrailLoop(start, north(210.0), 50_000.0))
        // A short way up to a summit, not a round walk.
        assertFalse(isTrailLoop(start, north(120.0), 130.0))
    }

    @Test
    fun aWholeLineInsideTheSearchedAreaTellsEverything() {
        val round = listOf(listOf(start, GeoPoint(47.21, 11.51), GeoPoint(47.21, 11.49), start))
        assertEquals(TrailEnds(start, start, isLoop = true), round.endsWithin(areas))
        val finish = GeoPoint(47.22, 11.52)
        assertEquals(TrailEnds(start, finish, isLoop = false), listOf(listOf(start, finish)).endsWithin(areas))
    }

    @Test
    fun aLineCutAtTheEdgeHasNoEndThere() {
        val edge = MercatorPoint(mercatorX(11.5), areas.single().north).toGeoPoint()
        assertEquals(TrailEnds(start, null, isLoop = null), listOf(listOf(start, edge)).endsWithin(areas))
        assertNull(listOf(listOf(edge, start)).endsWithin(areas))
    }

    @Test
    fun aTrailInPiecesOrWithoutALineTellsNothing() {
        val pieces = listOf(listOf(start, north(500.0)), listOf(north(900.0), start))
        assertNull(pieces.endsWithin(areas))
        assertNull(emptyList<List<GeoPoint>>().endsWithin(areas))
    }

    @Test
    fun theWholeTrailKnowsItsEndsButNotItsShapeWhenAPartIsMissing() {
        val line = listOf(start, GeoPoint(47.21, 11.51), start).map { TrailPoint(it) }
        val whole = testTrail("a").copy(geometry = line, geometryComplete = true)
        assertEquals(TrailEnds(start, start, isLoop = true), whole.ends)
        assertEquals(TrailEnds(start, start, isLoop = null), whole.copy(hasGaps = true).ends)
        assertNull(whole.copy(transport = setOf(TrailTransport.CABLE_CAR)).isLoop)
        assertNull(testTrail("a").ends)
    }

    @Test
    fun whatTheDetailsSayGoesBeforeTheSearch() {
        val nearby = NearbyTrail(testTrail("a"), ends = TrailEnds(start, start, isLoop = true))
        assertEquals(true, nearby.endsWith(null)?.isLoop)
        // A cable car on the way: the line meets its start, but part of it is not walked.
        val read = TrailSummary(ends = TrailEnds(start, start, isLoop = null))
        assertNull(nearby.endsWith(read)?.isLoop)
        assertEquals(true, nearby.endsWith(TrailSummary(tooLong = true))?.isLoop)
    }

    private fun north(meters: Double) = GeoPoint(start.latitude + meters / 111_195.0, start.longitude)
}

class SimplifiedLineTest {
    @Test
    fun aDrawnLineKeepsItsEndsAndItsTurns() {
        val straight = (0..100).map { GeoPoint(47.0 + it * 0.0001, 11.0) }
        val turned = straight + (1..100).map { GeoPoint(47.01, 11.0 + it * 0.0001) }
        assertEquals(listOf(straight.first(), straight.last()), straight.simplified(10.0))
        assertEquals(listOf(turned.first(), GeoPoint(47.01, 11.0), turned.last()), turned.simplified(10.0))
        // A round walk starts and ends at the same point, so its chord is that point.
        val round = listOf(GeoPoint(47.0, 11.0), GeoPoint(47.01, 11.0), GeoPoint(47.01, 11.01), GeoPoint(47.0, 11.0))
        assertEquals(round, round.simplified(10.0))
    }
}
