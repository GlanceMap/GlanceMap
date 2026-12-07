package com.glancemap.glancemapcompanionapp.routes

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.util.Locale

class MissionTripOverviewTest {
    @Test
    fun `date range is as short as it reads clearly`() {
        val locale = Locale.UK
        assertEquals("7 – 9 Dec", missionDateRange(date(2026, 12, 7), date(2026, 12, 9), locale))
        assertEquals("28 Nov – 2 Dec", missionDateRange(date(2026, 11, 28), date(2026, 12, 2), locale))
        assertEquals("30 Dec 2026 – 2 Jan 2027", missionDateRange(date(2026, 12, 30), date(2027, 1, 2), locale))
        assertEquals("7 Dec", missionDateRange(date(2026, 12, 7), date(2026, 12, 7), locale))
        assertEquals("7 Dec", missionDateRange(date(2026, 12, 7), null, locale))
        assertNull(missionDateRange(null, null, locale))
    }

    @Test
    fun `main route is the GPX shared by most hiking days`() {
        val split = listOf(hike("a", "trip"), hike("b", "trip"), rest("c"), hike("d", "other"))
        assertEquals("trip", split.mainRouteId())
        // Separate GPX files, one a day: none is the main one, so every row names its own.
        assertNull(listOf(hike("a", "one"), hike("b", "two")).mainRouteId())
        assertNull(listOf(hike("a", "one")).mainRouteId())
    }

    @Test
    fun `to plan splits meals from nights and counts the last day's night`() {
        val days =
            listOf(
                MissionPlanDay("one", 1, breakfast = MissionMeal.PACK, overnightType = MissionOvernight.REFUGE),
                MissionPlanDay("last", 2, overnightType = null),
            )
        val totals = state(days).adventureTotals()
        assertEquals(5, totals.unplannedMeals)
        assertEquals(1, totals.unplannedNights)
        assertEquals(6, totals.unplannedItems)
    }

    @Test
    fun `to plan opens the first day with something missing`() {
        val planned =
            MissionPlanDay(
                "planned",
                1,
                isRestDay = true,
                breakfast = MissionMeal.PACK,
                lunch = MissionMeal.PROVIDED,
                dinner = MissionMeal.NOT_NEEDED,
                overnightType = MissionOvernight.REFUGE,
            )
        val toBook = planned.copy(id = "to-book", dayNumber = 2, booking = MissionBooking.TO_BOOK)
        val noRoute = planned.copy(id = "no-route", dayNumber = 3, isRestDay = false)
        assertEquals("to-book", state(listOf(planned, toBook, noRoute)).firstDayToPlan()?.id)
        assertEquals("no-route", state(listOf(planned, noRoute)).firstDayToPlan()?.id)
        assertNull(state(listOf(planned)).firstDayToPlan())
    }

    @Test
    fun `the row marked Today follows the calendar date, not Today's activity`() {
        val today = date(2026, 12, 7)
        val dated = MissionPlanDay("dated", 2, plannedDate = "2026-12-07")
        // The ★ day is only Today's activity; on another date it is not marked.
        val starred = MissionPlanDay("starred", 1, plannedDate = "2026-12-06")
        val days = listOf(starred, dated)
        assertEquals(listOf("dated"), days.filter { it.isDatedOn(today) }.map(MissionPlanDay::id))
        assertFalse(
            state(days)
                .copy(selectedDayId = "starred")
                .planDays
                .first()
                .isDatedOn(today),
        )
        // No day dated today, or no dates at all: no row is marked.
        assertTrue(days.none { it.isDatedOn(date(2026, 12, 8)) })
        assertFalse(MissionPlanDay("undated", 3).isDatedOn(today))
        assertFalse(MissionPlanDay("broken", 4, plannedDate = "7 Dec").isDatedOn(today))
    }

    private fun date(
        year: Int,
        month: Int,
        day: Int,
    ) = LocalDate.of(year, month, day)

    private fun hike(
        id: String,
        routeId: String,
    ) = MissionPlanDay(id, 1, routeId = routeId)

    private fun rest(id: String) = MissionPlanDay(id, 1, isRestDay = true, routeId = "rest-gpx")

    private fun state(days: List<MissionPlanDay>) =
        MissionPlanUiState(
            planDays = days,
            adventures = listOf(MissionAdventure("trip", "Trip")),
            selectedAdventureId = "trip",
        )
}
