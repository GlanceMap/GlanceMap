package com.glancemap.glancemapcompanionapp.map.gpx

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Test

class PhoneGpxContentCacheTest {
    @Test
    fun reusesIdenticalBytesAndReparsesChangedContent() {
        val cache = PhoneGpxContentCache()
        val first = cache.parse(gpx("1.0"))
        assertSame(first, cache.parse(gpx("1.0")))
        val changed = cache.parse(gpx("1.1"))
        assertNotSame(first, changed)
        val location = changed.points.first().location
        assertEquals(1.1, location.latitude, 0.0)
    }

    @Test
    fun fileOverCombinedPointBudgetIsNotRetainedAndKeepsExistingEntries() {
        val cache = PhoneGpxContentCache(maxPoints = 3)
        val retained = cache.parse(gpx("1.0"))
        // Two track points plus two waypoints exceed the combined budget although each count fits alone.
        val withWaypoints = gpx("5.0", waypoints = 2)
        val oversized = cache.parse(withWaypoints)
        assertNotSame(oversized, cache.parse(withWaypoints))
        assertSame(retained, cache.parse(gpx("1.0")))
    }

    private fun gpx(
        latitude: String,
        waypoints: Int = 0,
    ): ByteArray {
        val wpts = (1..waypoints).joinToString("") { index -> "<wpt lat=\"$index\" lon=\"$index\"/>" }
        val track = "<trk><trkseg><trkpt lat=\"$latitude\" lon=\"2\"/><trkpt lat=\"3\" lon=\"4\"/></trkseg></trk>"
        val xml = "<gpx>$wpts$track</gpx>"
        return xml.toByteArray()
    }
}
