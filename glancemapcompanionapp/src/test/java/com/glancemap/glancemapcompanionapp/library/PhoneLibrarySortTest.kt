package com.glancemap.glancemapcompanionapp.library

import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxItem
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxTrack
import com.glancemap.glancemapcompanionapp.routes.RouteLibraryRoute
import com.glancemap.glancemapcompanionapp.routes.RouteLibrarySummary
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

class PhoneLibrarySortTest {
    private val short = route("a", "beta", distance = 2000.0, ascent = 300.0)
    private val long = route("b", "Alpha", distance = 9000.0, ascent = 100.0)
    private val middle = route("c", "gamma", distance = 5000.0, ascent = 800.0)
    private val items = listOf(short, long, middle)

    @Test
    fun newestKeepsTheLibraryOrder() {
        assertEquals(items, items.sortedForLibrary(PhoneLibrarySort.NEWEST))
    }

    @Test
    fun nameIgnoresCase() {
        assertEquals(listOf(long, short, middle), items.sortedForLibrary(PhoneLibrarySort.NAME))
    }

    @Test
    fun distanceAndAscentPutTheBiggestFirst() {
        assertEquals(listOf(long, middle, short), items.sortedForLibrary(PhoneLibrarySort.DISTANCE))
        assertEquals(listOf(middle, short, long), items.sortedForLibrary(PhoneLibrarySort.ASCENT))
    }

    @Test
    fun folderAndReceivedSummariesParticipateInSorting() {
        val folder =
            PhoneLibraryItem.FolderGpx(
                PhoneMapGpxItem("folder", "Folder", PhoneMapGpxTrack("folder", emptyList()), false),
                PhoneLibraryGpxSummary(6000.0, 400.0, 0.0, 1200.0, true),
            )
        val received =
            PhoneLibraryItem.ReceivedGpx(
                File("received.gpx"),
                1L,
                1L,
                PhoneLibraryGpxSummary(3000.0, null, null, null, false),
            )
        val missing = PhoneLibraryItem.ReceivedGpx(File("missing.gpx"), 1L, 1L)
        val mixed = listOf(received, short, missing, folder)
        assertEquals(listOf(folder, received, short, missing), mixed.sortedForLibrary(PhoneLibrarySort.DISTANCE))
        assertEquals(listOf(folder, short, received, missing), mixed.sortedForLibrary(PhoneLibrarySort.ASCENT))
    }

    private fun route(
        id: String,
        title: String,
        distance: Double,
        ascent: Double,
    ) = PhoneLibraryItem.Gpx(
        RouteLibraryRoute(
            id = id,
            displayName = title,
            storedFileName = "$id.gpx",
            importedAtMillis = 1L,
            summary = RouteLibrarySummary(distance, ascent, 0.0, 1000.0, 0, 0.0, 0.0),
        ),
    )
}
