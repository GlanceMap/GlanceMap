package com.glancemap.glancemapcompanionapp.filepicker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CompanionHomeAreaTest {
    @Test
    fun normalLaunchOpensMap() {
        assertEquals(CompanionHomeArea.MAP, initialCompanionHomeArea(0L, 0L))
    }

    @Test
    fun fileShareAndLiveTrackingLaunchesKeepTheirDestinations() {
        assertEquals(CompanionHomeArea.SEND_TO_WATCH, initialCompanionHomeArea(0L, 1L))
        assertEquals(CompanionHomeArea.LIVE_TRACKING, initialCompanionHomeArea(1L, 0L))
        assertEquals(CompanionHomeArea.LIVE_TRACKING, initialCompanionHomeArea(1L, 1L))
    }

    @Test
    fun onlySendToWatchAndLiveHikeNeedAWatch() {
        val watchAreas = CompanionHomeArea.entries.filter { it.requiresWatch }
        assertEquals(listOf(CompanionHomeArea.SEND_TO_WATCH, CompanionHomeArea.LIVE_HIKE), watchAreas)
    }

    @Test
    fun planListsTripWeatherThenFindTrailsWhichOpensOnTheMap() {
        val plan = companionMenuSections.first().areas

        assertEquals(
            listOf(CompanionHomeArea.TRIP_PLAN, CompanionHomeArea.ROUTE_WEATHER, CompanionHomeArea.FIND_TRAILS),
            plan,
        )
        assertTrue(CompanionHomeArea.FIND_TRAILS.usesMapDestination())
    }
}
