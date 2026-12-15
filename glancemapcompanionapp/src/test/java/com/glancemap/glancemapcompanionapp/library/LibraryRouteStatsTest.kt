package com.glancemap.glancemapcompanionapp.library

import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxItem
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxTrack
import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.profile.TrailPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LibraryRouteStatsTest {
    private val gpx =
        PhoneMapGpxItem(
            "tour",
            "Tour",
            PhoneMapGpxTrack("tour", listOf(TrailPoint(GeoPoint(47.0, 11.0)), TrailPoint(GeoPoint(47.01, 11.0)))),
            enabled = false,
        )

    @Test
    fun folderRouteKeepsEveryStatInItsSlot() {
        val summary = PhoneLibraryGpxSummary(160_100.0, 5517.4, 5512.6, 197_820.0, estimated = true)

        val stats = PhoneLibraryItem.FolderGpx(gpx, summary).libraryRouteStats()

        assertEquals(LibraryRouteStats(160_100.0, 5517, 5513, 197_820.0, estimated = true), stats)
    }

    @Test
    fun missingElevationAndZeroDurationLeaveEmptySlots() {
        val summary = PhoneLibraryGpxSummary(2_000.0, null, null, 0.0, estimated = false)

        val stats = requireNotNull(PhoneLibraryItem.FolderGpx(gpx, summary).libraryRouteStats())

        assertNull(stats.ascentMeters)
        assertNull(stats.descentMeters)
        assertNull(stats.durationSeconds)
    }

    @Test
    fun routeWithoutSummaryYetHasNoStats() {
        assertNull(PhoneLibraryItem.FolderGpx(gpx).libraryRouteStats())
    }
}
