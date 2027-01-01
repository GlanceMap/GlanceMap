package com.glancemap.glancemapcompanionapp.routes

import org.junit.Assert.assertEquals
import org.junit.Test

class TripListInfoTest {
    private fun day(
        id: String,
        number: Int,
        trip: String? = "a",
        route: String? = "r",
        rest: Boolean = false,
    ) = TripPlanDay(id = id, dayNumber = number, routeId = route, tripId = trip, isRestDay = rest)

    @Test
    fun countsDaysPerTrip() {
        val info =
            tripListInfo(
                listOf(
                    day("1", 1).copy(completed = true),
                    day("2", 2, route = null),
                    day("3", 3, route = null, rest = true),
                    day("4", 1, trip = "b"),
                    day("5", 1, trip = null),
                ),
            )

        assertEquals(TripListInfo(hikingDays = 2, restDays = 1, doneDays = 1, daysWithRoute = 1), info["a"])
        assertEquals(1, info.getValue("b").hikingDays)
        assertEquals(setOf("a", "b"), info.keys)
        assertEquals(3, info.getValue("a").totalDays)
    }

    @Test
    fun shareableDaysSkipRestDaysAndDaysWithoutRouteInOrder() {
        val days =
            listOf(
                day("3", 3),
                day("1", 1),
                day("2", 2, rest = true),
                day("4", 4, route = null),
                day("5", 5, trip = "b"),
            )

        assertEquals(listOf("1", "3"), days.tripShareableDays("a").map(TripPlanDay::id))
    }

    @Test
    fun shareFileNamesAreSafeAndUnique() {
        val used = mutableSetOf<String>()

        assertEquals("GR34 - Day 2 - Erquy.gpx", tripShareFileName("GR34", "Day 2", "Erquy", used))
        assertEquals("GR34 - Day 2 - Erquy (2).gpx", tripShareFileName("GR34", "Day 2", "Erquy", used))
        assertEquals("A_B - Day 1.gpx", tripShareFileName("A/B", "Day 1", " ", used))
    }
}
