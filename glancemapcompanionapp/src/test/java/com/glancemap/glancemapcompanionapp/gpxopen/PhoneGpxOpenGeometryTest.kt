package com.glancemap.glancemapcompanionapp.gpxopen

import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapRouteBounds
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapRouteSegment
import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.geo.haversineDistanceMeters
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneGpxOpenGeometryTest {
    private val line = listOf(GeoPoint(45.0, 6.0), GeoPoint(45.01, 6.0), GeoPoint(45.02, 6.02))

    private fun List<GeoPoint>.meters() = zipWithNext(::haversineDistanceMeters).sum()

    @Test
    fun `dashes cover about half of the track and keep its ends`() {
        val dashes = dashedSegments(listOf(PhoneMapRouteSegment(line)), dashCount = 10)

        assertEquals(10, dashes.size)
        assertEquals(line.first(), dashes.first().points.first())
        assertEquals(line.meters() / 2.0, dashes.sumOf { it.points.meters() }, line.meters() * 0.02)
        assertTrue(dashes.all { it.points.size >= 2 && !it.isGap })
    }

    @Test
    fun `dashes never bridge the gap between two track segments`() {
        val far = listOf(GeoPoint(46.0, 7.0), GeoPoint(46.01, 7.0))
        val gap = PhoneMapRouteSegment(listOf(line.last(), far.first()), isGap = true)

        val dashes = dashedSegments(listOf(PhoneMapRouteSegment(line), gap, PhoneMapRouteSegment(far)), dashCount = 8)

        assertTrue(dashes.none { dash -> dash.points.any { it.latitude in 45.03..45.99 } })
        assertTrue(dashes.all { it.points.meters() < line.meters() })
    }

    @Test
    fun `a track without length stays as it is`() {
        val still = listOf(PhoneMapRouteSegment(listOf(line.first(), line.first())))
        assertEquals(still, dashedSegments(still))
    }

    @Test
    fun `a larger area gets a smaller zoom and fits the width`() {
        val small = phoneGpxOpenZoom(PhoneMapRouteBounds(6.0, 45.0, 6.05, 45.02), 360.0, 700.0)
        val large = phoneGpxOpenZoom(PhoneMapRouteBounds(6.0, 45.0, 6.5, 45.2), 360.0, 700.0)

        assertTrue(large < small)
        val trackWidthDp = 0.5 / 360.0 * 512.0 * Math.pow(2.0, large)
        assertTrue(trackWidthDp <= 360.0)
    }

    @Test
    fun `a single place uses the closest zoom and no points have no bounds`() {
        val place = requireNotNull(phoneGpxOpenBounds(listOf(GeoPoint(45.0, 6.0))))

        assertEquals(16.0, phoneGpxOpenZoom(place, 360.0, 700.0), 0.0)
        assertEquals(45.0, place.center().latitude, 0.0)
        assertNull(phoneGpxOpenBounds(emptyList()))
    }

    @Test
    fun `several files get different colours and the first keeps the track colour`() {
        val colors = (0..4).map { phoneGpxOpenColor(it, trackColorArgb = 7) }
        assertEquals(7, colors.first())
        assertEquals(colors.size, colors.distinct().size)
    }
}
