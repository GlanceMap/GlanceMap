package com.glancemap.glancemapcompanionapp.hike

import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.profile.TrailPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ActivityPlaybackTest {
    private fun point(
        lon: Double,
        time: Long?,
        segment: Boolean = false,
    ) = TrailPoint(GeoPoint(46.0, lon), startsNewSegment = segment, timestampMillis = time)

    @Test
    fun `interpolates between adjacent recorded samples`() {
        val playback = ActivityPlayback.create(listOf(point(1.0, 1000), point(2.0, 11000)))!!
        assertEquals(1.5, playback.positionAt(6000)!!.longitude, 0.00001)
    }

    @Test
    fun `interpolates across the antimeridian along the short path`() {
        val playback = ActivityPlayback.create(listOf(point(179.0, 1000), point(-179.0, 11000)))!!
        assertEquals(-180.0, playback.positionAt(6000)!!.longitude, 0.00001)
    }

    @Test
    fun `does not invent positions across segments or missing timestamps`() {
        val playback =
            ActivityPlayback.create(
                listOf(point(1.0, 1000), point(2.0, 2000, true), point(3.0, null), point(4.0, 4000)),
            )!!
        assertEquals(3000L, playback.durationMillis)
        assertNull(playback.positionAt(1500))
        assertNull(playback.positionAt(3000))
        assertEquals(2.0, playback.positionAt(2000)!!.longitude, 0.0)
    }

    @Test
    fun `rejects absent or nonmonotonic timestamps`() {
        assertNull(ActivityPlayback.create(listOf(point(1.0, null), point(2.0, null))))
        assertNull(ActivityPlayback.create(listOf(point(1.0, 2000), point(2.0, 1000))))
        assertNull(ActivityPlayback.create(listOf(point(1.0, 1000), point(2.0, 1000))))
    }

    @Test
    fun `does not interpolate across a long recording gap`() {
        val playback = ActivityPlayback.create(listOf(point(1.0, 1000), point(2.0, 400000)))!!
        assertNull(playback.positionAt(200000))
        assertEquals(2.0, playback.positionAt(400000)!!.longitude, 0.0)
    }
}
