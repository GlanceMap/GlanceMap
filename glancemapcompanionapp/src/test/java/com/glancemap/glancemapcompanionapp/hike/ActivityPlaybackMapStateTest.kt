package com.glancemap.glancemapcompanionapp.hike

import com.glancemap.trailcore.geo.GeoPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class ActivityPlaybackMapStateTest {
    private val state = ActivityPlaybackMapState()

    @Test
    fun `the marker moves without the map getting a new state`() {
        state.show("a", GeoPoint(46.0, 6.0))
        val marker = requireNotNull(state.markerFor("a"))
        state.show("a", GeoPoint(46.0, 7.0))

        assertSame(marker, state.markerFor("a"))
        assertEquals(7.0, requireNotNull(marker.value).point.longitude, 0.0)
    }

    @Test
    fun `playback stays open but shows no marker across a gap`() {
        state.show("a", null)

        assertNotNull(state.markerFor("a"))
        assertNull(state.markerFor("a")?.value)
    }

    @Test
    fun `only the route being played has a marker`() {
        assertNull(state.markerFor(null))
        state.show("a", GeoPoint(46.0, 6.0))

        assertNull(state.markerFor("b"))
        assertNull(state.markerFor(null))
    }

    @Test
    fun `closing the previous route keeps the one opened after it`() {
        state.show("a", GeoPoint(46.0, 6.0))
        state.show("b", GeoPoint(46.0, 7.0))
        state.close("a")
        assertNotNull(state.markerFor("b")?.value)

        state.close("b")
        assertNull(state.markerFor("b"))
    }
}
