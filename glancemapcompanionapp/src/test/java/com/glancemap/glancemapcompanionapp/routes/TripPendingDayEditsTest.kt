package com.glancemap.glancemapcompanionapp.routes

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TripPendingDayEditsTest {
    private fun state(breakfast: TripMeal?): TripPlanUiState {
        val day = TripPlanDay(id = "d", dayNumber = 1, breakfast = breakfast)
        return TripPlanUiState(planDays = listOf(day), libraryDays = listOf(day), isLoading = false)
    }

    private fun TripPlanUiState.breakfast() = planDays.single().meals[0]

    @Test
    fun `rapid taps cycle pack provided not before any save ends`() {
        val edits = TripPendingDayEdits()
        var shown = edits.published(state(TripMeal.PACK))
        val tap1 = requireNotNull(edits.begin("d", tripMealTap(0), shown))
        shown = edits.shown(shown)
        assertEquals(TripMeal.PROVIDED, shown.breakfast())
        val tap2 = requireNotNull(edits.begin("d", tripMealTap(0), shown))
        shown = edits.shown(shown)
        assertEquals(TripMeal.NOT_NEEDED, shown.breakfast())
        assertEquals(TripMeal.NOT_NEEDED, shown.libraryDays.single().meals[0])

        // The first save ends and publishes its plan; the second tap still shows on top of it.
        edits.end(tap1)
        shown = edits.published(state(TripMeal.PROVIDED))
        assertEquals(TripMeal.NOT_NEEDED, shown.breakfast())
        edits.end(tap2)
        shown = edits.published(state(TripMeal.NOT_NEEDED))
        assertEquals(TripMeal.NOT_NEEDED, shown.breakfast())
    }

    @Test
    fun `a failed save rolls the tile back`() {
        val edits = TripPendingDayEdits()
        var shown = edits.published(state(TripMeal.PACK))
        val tap = requireNotNull(edits.begin("d", tripMealTap(0), shown))
        shown = edits.shown(shown)
        assertEquals(TripMeal.PROVIDED, shown.breakfast())
        edits.end(tap)
        shown = edits.shown(shown)
        assertEquals(TripMeal.PACK, shown.breakfast())
    }

    @Test
    fun `an edit of the route section does not show early`() {
        val edits = TripPendingDayEdits()
        val shown = edits.published(state(TripMeal.PACK))
        assertNull(edits.begin("d", { it.toUpdate().copy(plannedStartTime = "08:00") }, shown))
    }
}
