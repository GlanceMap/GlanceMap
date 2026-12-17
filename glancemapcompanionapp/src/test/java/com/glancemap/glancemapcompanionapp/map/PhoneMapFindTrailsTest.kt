package com.glancemap.glancemapcompanionapp.map

import androidx.compose.ui.unit.IntSize
import com.glancemap.glancemapcompanionapp.discovery.NearbyTrail
import com.glancemap.glancemapcompanionapp.discovery.PublishedTrail
import com.glancemap.glancemapcompanionapp.discovery.TrailSource
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxSettings
import com.glancemap.glancemapcompanionapp.map.gpx.phoneMapGpxEndpointMarkers
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapCameraSnapshot
import com.glancemap.glancemapcompanionapp.map.overlays.findTrailOverlays
import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.profile.TrailPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneMapFindTrailsTest {
    private val west = trail("west", 7.000)
    private val east = trail("east", 7.002)

    @Test
    fun aTapOpensTheClosestLineWithinReach() {
        val listed = listOf(west, east, trail("no line", null))

        // One thousandth of a degree is about 77 m here.
        assertEquals("east", listed.trailAt(GeoPoint(46.0, 7.0015), 100.0)?.trail?.id)
        assertEquals("west", listed.trailAt(GeoPoint(46.0, 7.0005), 100.0)?.trail?.id)
        assertNull(listed.trailAt(GeoPoint(46.0, 7.01), 100.0))
    }

    @Test
    fun theSearchedAreaIsHalfTheVisibleWidth() {
        val camera = PhoneMapCameraSnapshot(46.0, 7.0, 10.0, groundResolutionMetersPerPixel = 40.0)
        val viewport = IntSize(1000, 600)

        assertEquals(20_000.0, camera.trailMapView(viewport)!!.radiusMeters, 0.1)
        assertTrue(camera.trailMapView(viewport)!!.isTooLarge)
        assertNull(camera.trailMapView(IntSize.Zero))
        assertNull(camera.copy(groundResolutionMetersPerPixel = null).trailMapView(viewport))
        // One zoom step halves the width; "Zoom in" goes far enough for the list to appear.
        val zoomed = camera.trailSearchZoom(viewport)
        assertEquals(11.74, zoomed, 0.01)
    }

    @Test
    fun theOpenTrailIsDrawnLastAndOnlyItGetsAStartAndAnEnd() {
        val settings = PhoneMapGpxSettings(directionArrowsEnabled = true)
        val listed = findTrailOverlays(listOf(west, east), null, settings)
        assertEquals(2, listed.size)
        assertTrue(listed.none { it.settings!!.directionArrowsEnabled })
        assertTrue(phoneMapGpxEndpointMarkers(listed).isEmpty())

        val loading = findTrailOverlays(listOf(west, east), west.trail, settings)
        assertEquals(2, loading.size)
        assertEquals("found-trail/west", loading.last().id)
        assertTrue(loading.last().settings!!.trackWidth > loading.first().settings!!.trackWidth)

        val whole = west.trail.copy(geometry = west.lines.single().map { TrailPoint(it) }, geometryComplete = true)
        val opened = findTrailOverlays(listOf(west, east), whole, settings)
        assertEquals(listOf("found-trail/east", "open-trail/west"), opened.map { it.id })
        assertEquals(2, phoneMapGpxEndpointMarkers(opened).size)
    }

    /** A north-south line at [longitude]. */
    private fun trail(
        id: String,
        longitude: Double?,
    ) = NearbyTrail(
        trail = PublishedTrail(id, id, TrailSource("Waymarked Trails", "1", "https://example.org", "©", "ODbL")),
        lines = listOfNotNull(longitude?.let { listOf(GeoPoint(45.9, it), GeoPoint(46.1, it)) }),
    )
}
