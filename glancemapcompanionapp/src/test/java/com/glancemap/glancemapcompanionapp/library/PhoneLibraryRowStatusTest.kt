package com.glancemap.glancemapcompanionapp.library

import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMap
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPoiSource
import com.glancemap.glancemapcompanionapp.routes.RouteLibraryRoute
import com.glancemap.glancemapcompanionapp.routes.RouteLibrarySummary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File

class PhoneLibraryRowStatusTest {
    private val poi = PhoneLibraryItem.Pois(PhoneMapPoiSource("spring.poi", true))

    @Test
    fun visibleItemsShowNoStatusWhetherOnOrOff() {
        listOf(true, false).forEach { checked ->
            val visibility = PhoneLibraryVisibility(checked, available = true, hiddenByLayers = false)
            assertNull(libraryItemStatus(poi, visibility))
        }
    }

    @Test
    fun itemsExplainWhyTheyCannotShowOnTheMap() {
        assertEquals(
            R.string.library_hidden_by_layers,
            libraryItemStatus(poi, PhoneLibraryVisibility(true, available = true, hiddenByLayers = true)),
        )
        assertEquals(
            R.string.library_unavailable_on_map,
            libraryItemStatus(poi, PhoneLibraryVisibility(false, available = false, hiddenByLayers = false)),
        )
    }

    @Test
    fun missingGpxIsNotReportedUnavailableWhileLoading() {
        val route =
            PhoneLibraryItem.Gpx(
                RouteLibraryRoute(
                    "route",
                    "Route",
                    "route.gpx",
                    1L,
                    RouteLibrarySummary(1000.0, 0.0, 0.0, 1000.0, 0, 0.0, 0.0),
                ),
            )
        val missing = PhoneLibraryVisibility(false, available = false, hiddenByLayers = false)
        assertNull(libraryItemStatus(route, missing, gpxLoading = true))
        assertEquals(R.string.library_unavailable_on_map, libraryItemStatus(route, missing, gpxLoading = false))
        assertEquals(R.string.library_unavailable_on_map, libraryItemStatus(poi, missing, gpxLoading = true))
    }

    @Test
    fun receivedGpxAndOfflineMapsStayQuiet() {
        assertNull(libraryItemStatus(PhoneLibraryItem.ReceivedGpx(File("watch.gpx"), 1L, 1L), null))
        val map = PhoneOfflineMap(File("alps.map"), contentRevision = "test")
        assertNull(libraryItemStatus(PhoneLibraryItem.OfflineMap(map, 1L), null))
    }

    @Test
    fun mapDataStatusFollowsCoverage() {
        assertEquals(PhoneLibraryMapDataStatus.UNKNOWN, phoneLibraryMapDataStatus(null, 0))
        assertEquals(PhoneLibraryMapDataStatus.NOT_REQUIRED, phoneLibraryMapDataStatus(0, 0))
        assertEquals(PhoneLibraryMapDataStatus.MISSING, phoneLibraryMapDataStatus(4, 0))
        assertEquals(PhoneLibraryMapDataStatus.PARTIAL, phoneLibraryMapDataStatus(4, 2))
        assertEquals(PhoneLibraryMapDataStatus.READY, phoneLibraryMapDataStatus(4, 4))
    }
}
