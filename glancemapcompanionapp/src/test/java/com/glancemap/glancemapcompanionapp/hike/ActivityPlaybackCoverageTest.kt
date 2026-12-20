package com.glancemap.glancemapcompanionapp.hike

import com.glancemap.trailcore.geo.GeoPoint
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ActivityPlaybackCoverageTest {
    /** A straight track from [from] to [to], read by distance like the real timelines. */
    private fun track(
        from: GeoPoint,
        to: GeoPoint,
    ) = object : ActivityPlaybackTimeline {
        override val durationMillis = 60_000L
        override val start = null
        override val isEstimated = false
        override val totalDistanceMeters = 1_000.0

        override fun positionAt(elapsedMillis: Long) = null

        override fun locationAt(distanceMeters: Double): GeoPoint {
            val share = distanceMeters / totalDistanceMeters
            return GeoPoint(
                from.latitude + (to.latitude - from.latitude) * share,
                from.longitude + (to.longitude - from.longitude) * share,
            )
        }
    }

    private val alps = ActivityPlaybackMapArea(45.0, 5.5, 46.5, 7.5)

    @Test
    fun `a track inside the map is covered`() {
        assertTrue(track(GeoPoint(45.9, 6.8), GeoPoint(46.0, 6.9)).passesThrough(alps))
    }

    @Test
    fun `a track elsewhere is not covered`() {
        assertFalse(track(GeoPoint(47.5, -2.3), GeoPoint(47.6, -2.2)).passesThrough(alps))
    }

    @Test
    fun `a track that only ends on the map is still flown there`() {
        assertTrue(track(GeoPoint(44.5, 6.0), GeoPoint(45.2, 6.0)).passesThrough(alps))
    }
}
