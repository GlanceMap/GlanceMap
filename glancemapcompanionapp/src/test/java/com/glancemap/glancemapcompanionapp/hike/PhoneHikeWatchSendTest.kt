package com.glancemap.glancemapcompanionapp.hike

import com.glancemap.glancemapcompanionapp.routes.MissionPlanDay
import com.glancemap.glancemapcompanionapp.routes.RouteLibraryRoute
import com.glancemap.glancemapcompanionapp.routes.RouteLibrarySummary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PhoneHikeWatchSendTest {
    private val first = day("day-1", 1, 0.0, 4_000.0)
    private val second = day("day-2", 2, 4_000.0, null)
    private val days = listOf(first, second)

    @Test
    fun sendToWatchIconHidesWithoutWatchOrTargetAndSpinsWhilePreparing() {
        assertEquals(PhoneHikeSendToWatchState.HIDDEN, phoneHikeSendToWatchState(false, true, false))
        assertEquals(PhoneHikeSendToWatchState.HIDDEN, phoneHikeSendToWatchState(true, false, true))
        assertEquals(PhoneHikeSendToWatchState.PREPARING, phoneHikeSendToWatchState(true, true, true))
        assertEquals(PhoneHikeSendToWatchState.READY, phoneHikeSendToWatchState(true, true, false))
    }

    @Test
    fun folderAndReceivedGpxTabsAreKnownFromTheirTabKey() {
        val folderUri = "content://com.android.externalstorage.documents/tree/1234/document/1234%3AGPX%2Froche.gpx"
        assertEquals(PhoneHikeGpxFile.Folder(folderUri), phoneHikeGpxFile("gpx/folder:$folderUri"))
        assertEquals(
            PhoneHikeGpxFile.Received("/data/files/watch-gpx-exports/hike.gpx"),
            phoneHikeGpxFile("received//data/files/watch-gpx-exports/hike.gpx"),
        )
        assertNull(phoneHikeGpxFile("gpx/route-id"))
        assertNull(phoneHikeGpxFile("gpx/folder:"))
    }

    @Test
    fun `sends the whole library route when the tab shows all of it`() {
        assertEquals(PhoneHikeWatchTarget("loop"), target(0.0, 10_000.0))
    }

    @Test
    fun `sends the first planned day when the tab shows only that part`() {
        // The cut GPX ends on a route point, so its length is close to the plan, not equal.
        assertEquals(PhoneHikeWatchTarget("loop", first), target(0.0, 4_035.0))
    }

    @Test
    fun `sends a later planned day by its start`() {
        assertEquals(PhoneHikeWatchTarget("loop", second), target(4_000.0, 6_000.0))
    }

    @Test
    fun `offers nothing for a day that is no longer planned`() {
        assertNull(target(2_500.0, 3_000.0))
    }

    @Test
    fun `offers nothing for a track outside the library`() {
        assertNull(target(0.0, 10_000.0, trackId = "received/loop.gpx"))
        assertNull(target(0.0, 10_000.0, trackId = "gpx/other"))
    }

    @Test
    fun `a route saved without its distance can still send a later day`() {
        val section = PhoneHikeTabSection("gpx/loop", 4_000.0, 6_000.0)

        assertEquals(PhoneHikeWatchTarget("loop", second), phoneHikeWatchTarget(section, listOf(route(0.0)), days))
    }

    private fun target(
        offsetMeters: Double,
        distanceMeters: Double,
        trackId: String = "gpx/loop",
    ) = phoneHikeWatchTarget(PhoneHikeTabSection(trackId, offsetMeters, distanceMeters), listOf(route(10_000.0)), days)

    private fun day(
        id: String,
        number: Int,
        startMeters: Double,
        endMeters: Double?,
    ) = MissionPlanDay(
        id = id,
        dayNumber = number,
        routeId = "loop",
        startDistanceMeters = startMeters,
        endDistanceMeters = endMeters,
    )

    private fun route(distanceMeters: Double) =
        RouteLibraryRoute(
            id = "loop",
            displayName = "Loop",
            storedFileName = "loop.gpx",
            importedAtMillis = 1L,
            summary =
                RouteLibrarySummary(
                    distanceMeters = distanceMeters,
                    elevationGainMeters = 0.0,
                    elevationLossMeters = 0.0,
                    estimatedDurationSeconds = 0.0,
                    waypointCount = 0,
                    firstThirtyMinutesDistanceMeters = 0.0,
                    firstThirtyMinutesAscentMeters = 0.0,
                ),
        )
}
