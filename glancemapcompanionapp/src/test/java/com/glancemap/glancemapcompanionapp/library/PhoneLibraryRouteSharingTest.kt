package com.glancemap.glancemapcompanionapp.library

import org.junit.Assert.assertEquals
import org.junit.Test

class PhoneLibraryRouteSharingTest {
    @Test
    fun exportNamesAlwaysEndInGpxOnce() {
        assertEquals("Lakes loop.gpx", phoneLibraryRouteExportName("Lakes loop"))
        assertEquals("watch-track.GPX", phoneLibraryRouteExportName(" watch-track.GPX "))
        assertEquals("route.gpx", phoneLibraryRouteExportName("  "))
    }

    @Test
    fun openNamesAreSafeFileNamesWithALowercaseExtension() {
        assertEquals("Lakes loop.gpx", phoneLibraryRouteOpenName("Lakes loop"))
        assertEquals("watch-track.gpx", phoneLibraryRouteOpenName("watch-track.GPX"))
        assertEquals("GR34_ Erquy_Cap.gpx", phoneLibraryRouteOpenName("GR34: Erquy/Cap"))
        assertEquals(".._up.gpx", phoneLibraryRouteOpenName("../up"))
        assertEquals("route.gpx", phoneLibraryRouteOpenName("  "))
        assertEquals("route.gpx", phoneLibraryRouteOpenName(".gpx"))
        assertEquals("a".repeat(80) + ".gpx", phoneLibraryRouteOpenName("a".repeat(200)))
    }

    @Test
    fun `an export of several routes never reuses a name`() {
        val names = phoneLibraryRouteFreeNames(listOf("Lake", "lake", "Ridge", "A/B"), taken = setOf("Ridge.gpx"))

        assertEquals(listOf("Lake.gpx", "lake (2).gpx", "Ridge (2).gpx", "A_B.gpx"), names)
    }
}
