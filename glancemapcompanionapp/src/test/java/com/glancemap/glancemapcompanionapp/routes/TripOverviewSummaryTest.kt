package com.glancemap.glancemapcompanionapp.routes

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.util.Locale

class TripOverviewSummaryTest {
    @Test
    fun `date range is as short as it reads clearly`() {
        val locale = Locale.UK
        assertEquals("7 – 9 Dec", tripDateRange(date(2026, 12, 7), date(2026, 12, 9), locale))
        assertEquals("28 Nov – 2 Dec", tripDateRange(date(2026, 11, 28), date(2026, 12, 2), locale))
        assertEquals("30 Dec 2026 – 2 Jan 2027", tripDateRange(date(2026, 12, 30), date(2027, 1, 2), locale))
        assertEquals("7 Dec", tripDateRange(date(2026, 12, 7), date(2026, 12, 7), locale))
        assertEquals("7 Dec", tripDateRange(date(2026, 12, 7), null, locale))
        assertNull(tripDateRange(null, null, locale))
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
                TripPlanDay("one", 1, breakfast = TripMeal.PACK, overnightType = TripOvernight.REFUGE),
                TripPlanDay("last", 2, overnightType = null),
            )
        val totals = state(days).tripTotals()
        assertEquals(5, totals.unplannedMeals)
        assertEquals(1, totals.unplannedNights)
        assertEquals(6, totals.unplannedItems)
    }

    @Test
    fun `the nights recap counts each kind of night, in the menu's order, and skips the rest`() {
        val days =
            listOf(
                TripPlanDay("one", 1, overnightType = TripOvernight.REFUGE),
                TripPlanDay("two", 2, overnightType = TripOvernight.BIVOUAC),
                TripPlanDay("three", 3, overnightType = TripOvernight.REFUGE),
                TripPlanDay("four", 4, overnightType = null),
            )
        val kinds = state(days).tripTotals().nightKinds
        assertEquals(listOf(TripOvernight.BIVOUAC to 1, TripOvernight.REFUGE to 2), kinds)
        assertEquals(
            "Nights · Bivouac 1 · Refuge 2",
            tripNightBreakdown("Nights", listOf("Bivouac" to 1, "Refuge" to 2)),
        )
    }

    @Test
    fun `meals and nights tiles open the first day with a meal or a night left`() {
        val planned =
            TripPlanDay(
                "planned",
                1,
                isRestDay = true,
                breakfast = TripMeal.PACK,
                lunch = TripMeal.PROVIDED,
                dinner = TripMeal.NOT_NEEDED,
                overnightType = TripOvernight.REFUGE,
            )
        val toBook = planned.copy(id = "to-book", dayNumber = 2, booking = TripBooking.TO_BOOK)
        val noRoute = planned.copy(id = "no-route", dayNumber = 3, isRestDay = false)
        val noDinner = planned.copy(id = "no-dinner", dayNumber = 4, dinner = null)
        val noNight = planned.copy(id = "no-night", dayNumber = 5, overnightType = null)
        assertEquals(
            TripSummaryTargets(mealDayId = "no-dinner", nightDayId = "to-book"),
            state(listOf(planned, toBook, noRoute, noDinner, noNight)).summaryTargets(),
        )
        assertEquals("no-night", state(listOf(planned, noNight)).summaryTargets().nightDayId)
        assertEquals(TripSummaryTargets(), state(listOf(planned, noRoute)).summaryTargets())
    }

    @Test
    fun `meals turn done once planned and nights go from to plan to to book to done`() {
        val planned =
            TripPlanDay(
                "planned",
                1,
                breakfast = TripMeal.PACK,
                lunch = TripMeal.PROVIDED,
                dinner = TripMeal.NOT_NEEDED,
                overnightType = TripOvernight.REFUGE,
                booking = TripBooking.BOOKED,
            )
        val done = state(listOf(planned)).tripTotals()
        assertEquals(TripTileStatus.DONE, done.mealsStatus())
        assertEquals(TripTileStatus.DONE, done.nightsStatus())
        val toBook = state(listOf(planned.copy(booking = TripBooking.TO_BOOK))).tripTotals()
        assertEquals(TripTileStatus.TO_BOOK, toBook.nightsStatus())
        val toPlan =
            state(listOf(planned.copy(lunch = null), planned.copy(id = "b", dayNumber = 2, overnightType = null)))
                .tripTotals()
        assertEquals(TripTileStatus.TO_PLAN, toPlan.mealsStatus())
        assertEquals(TripTileStatus.TO_PLAN, toPlan.nightsStatus())
    }

    @Test
    fun `the row marked Today follows the calendar date, not Today's activity`() {
        val today = date(2026, 12, 7)
        val dated = TripPlanDay("dated", 2, plannedDate = "2026-12-07")
        // The ★ day is only Today's activity; on another date it is not marked.
        val starred = TripPlanDay("starred", 1, plannedDate = "2026-12-06")
        val days = listOf(starred, dated)
        assertEquals(listOf("dated"), days.filter { it.isDatedOn(today) }.map(TripPlanDay::id))
        assertFalse(
            state(days)
                .copy(selectedDayId = "starred")
                .planDays
                .first()
                .isDatedOn(today),
        )
        // No day dated today, or no dates at all: no row is marked.
        assertTrue(days.none { it.isDatedOn(date(2026, 12, 8)) })
        assertFalse(TripPlanDay("undated", 3).isDatedOn(today))
        assertFalse(TripPlanDay("broken", 4, plannedDate = "7 Dec").isDatedOn(today))
    }

    private fun date(
        year: Int,
        month: Int,
        day: Int,
    ) = LocalDate.of(year, month, day)

    private fun hike(
        id: String,
        routeId: String,
    ) = TripPlanDay(id, 1, routeId = routeId)

    private fun rest(id: String) = TripPlanDay(id, 1, isRestDay = true, routeId = "rest-gpx")

    private fun state(days: List<TripPlanDay>) =
        TripPlanUiState(
            planDays = days,
            trips = listOf(Trip("trip", "Trip")),
            selectedTripId = "trip",
        )
}
