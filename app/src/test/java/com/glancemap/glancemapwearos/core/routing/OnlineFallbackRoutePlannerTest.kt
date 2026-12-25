package com.glancemap.glancemapwearos.core.routing

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import org.mapsforge.core.model.LatLong

class OnlineFallbackRoutePlannerTest {
    private val offline = FakePlanner("offline")
    private val online = FakePlanner("online")
    private var onlineAllowed = true
    private var filesOnWatch = setOf("E5_N45.rd5")
    private val planner =
        OnlineFallbackRoutePlanner(offline, online, { onlineAllowed }, { it in filesOnWatch })

    @Test
    fun routingFilesOnTheWatchComeFirst() =
        runTest {
            assertEquals("offline", planner.createRoute(ROUTE).title)
            assertEquals("offline", planner.createLoop(LOOP).title)
            assertEquals(0, online.calls)
        }

    @Test
    fun theServerAnswersWhenRoutingFilesAreMissing() =
        runTest {
            filesOnWatch = emptySet()
            assertEquals("online", planner.createRoute(ROUTE).title)
            assertEquals("online", planner.createLoop(LOOP).title)
            assertEquals(0, offline.calls)
        }

    @Test
    fun theServerAnswersWhenTheWatchFindsNoRoute() =
        runTest {
            offline.error = IllegalStateException("No route found")
            assertEquals("online", planner.createRoute(ROUTE).title)
        }

    @Test
    fun otherLoopDistancesFoundOnTheWatchAreAnAnswer() {
        offline.error = LoopRouteSuggestionException(8_000, 12_000)
        assertThrows(LoopRouteSuggestionException::class.java) { runTest { planner.createLoop(LOOP) } }
        assertEquals(0, online.calls)
    }

    @Test
    fun switchedOffNothingIsSent() {
        onlineAllowed = false
        filesOnWatch = emptySet()
        offline.error = IllegalStateException("Missing routing data")
        assertThrows(IllegalStateException::class.java) { runTest { planner.createRoute(ROUTE) } }
        assertEquals(0, online.calls)
    }

    private class FakePlanner(
        private val name: String,
    ) : RoutePlanner {
        var calls = 0
        var error: Exception? = null

        override suspend fun createRoute(request: RoutePlannerRequest) = answer()

        override suspend fun createLoop(request: RoundTripPlannerRequest) = answer()

        private fun answer(): RoutePlannerOutput {
            calls++
            error?.let { throw it }
            return RoutePlannerOutput("$name.gpx", name, ByteArray(0), emptyList())
        }
    }

    private companion object {
        val START = LatLong(45.92, 6.87)
        val ROUTE = RoutePlannerRequest(origin = START, destination = LatLong(45.93, 6.88))
        val LOOP = RoundTripPlannerRequest(start = START, targetDistanceMeters = 10_000, targetLabel = "10 km")
    }
}
