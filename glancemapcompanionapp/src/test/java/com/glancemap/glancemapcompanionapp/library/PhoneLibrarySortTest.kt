package com.glancemap.glancemapcompanionapp.library

import com.glancemap.glancemapcompanionapp.routes.RouteLibraryRoute
import com.glancemap.glancemapcompanionapp.routes.RouteLibrarySummary
import org.junit.Assert.assertEquals
import org.junit.Test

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
