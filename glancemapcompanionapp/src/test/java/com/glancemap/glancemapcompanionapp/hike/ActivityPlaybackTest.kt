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

    @Test
    fun `a repeated or backwards timestamp costs one point, not the activity`() {
        val playback =
            ActivityPlayback.create(
                listOf(point(1.0, 1000), point(1.5, 1000), point(2.0, 2000), point(9.0, 500), point(3.0, 3000)),
            )!!
        assertEquals(1000L, playback.startMillis)
        assertEquals(3000L, playback.endMillis)
        assertEquals(1.0, playback.positionAt(1000)!!.longitude, 0.0)
        assertEquals(2.5, playback.positionAt(2500)!!.longitude, 0.00001)
    }

    @Test
    fun `a timestamp jumping ahead does not swallow the points after it`() {
        val playback =
            ActivityPlayback.create(
                listOf(point(1.0, 1000), point(9.0, 900000), point(2.0, 2000), point(3.0, 3000)),
            )!!
        assertEquals(3000L, playback.endMillis)
        assertEquals(1.5, playback.positionAt(1500)!!.longitude, 0.00001)
    }

    @Test
    fun `a segment starting on a skipped point still breaks the marker`() {
        val playback =
            ActivityPlayback.create(
                listOf(point(1.0, 1000), point(2.0, 2000), point(5.0, 2000, segment = true), point(6.0, 3000)),
            )!!
        assertNull(playback.positionAt(2500))
        assertEquals(6.0, playback.positionAt(3000)!!.longitude, 0.0)
    }

    @Test
    fun `a mostly backwards timeline is not playable`() {
        val times = listOf(5000L, 4000L, 4500L, 3000L, 2000L, 1000L)
        assertNull(ActivityPlayback.create(times.mapIndexed { index, time -> point(index.toDouble(), time) }))
    }
}
