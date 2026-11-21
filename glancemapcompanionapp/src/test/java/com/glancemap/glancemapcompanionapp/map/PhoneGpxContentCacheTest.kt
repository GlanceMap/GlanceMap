package com.glancemap.glancemapcompanionapp.map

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

    private fun gpx(latitude: String): ByteArray {
        val xml = "<gpx><trk><trkseg><trkpt lat=\"$latitude\" lon=\"2\"/><trkpt lat=\"3\" lon=\"4\"/></trkseg></trk></gpx>"
        return xml.toByteArray()
    }
}
