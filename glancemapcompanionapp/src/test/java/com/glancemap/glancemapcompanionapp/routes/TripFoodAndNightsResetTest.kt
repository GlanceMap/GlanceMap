package com.glancemap.glancemapcompanionapp.routes

import com.glancemap.glancemapcompanionapp.weather.WeatherForecastLocation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TripFoodAndNightsResetTest {
    private val planned =
        TripPlanDay(
            id = "d1",
            dayNumber = 1,
            routeId = "gpx",
            name = "Col du Lac",
            plannedDate = "2026-12-08",
            plannedStartTime = "07:30",
            overnight = "Refuge du Lac",
            notes = "Water at the col",
            startDistanceMeters = 0.0,
            endDistanceMeters = 12_000.0,
            tripId = "trip",
            breakfast = TripMeal.PACK,
            lunch = TripMeal.PROVIDED,
            dinner = TripMeal.NOT_NEEDED,
            overnightType = TripOvernight.REFUGE,
            booking = TripBooking.BOOKED,
            weatherLocation = WeatherForecastLocation(45.0, 6.0, 2100.0, "Col"),
            stageGroupId = "g",
            stopReviewRequired = true,
            completed = true,
            breakMinutes = 45,
        )

    @Test
    fun `reset clears meals and the night and keeps everything else`() {
        val reset = planned.withUpdate(planned.foodAndNightsReset())

        assertEquals(listOf(TripMeal.UNPLANNED, TripMeal.UNPLANNED, TripMeal.UNPLANNED), reset.meals)
        assertEquals(TripOvernight.UNPLANNED, reset.accommodation)
        assertNull(reset.overnight)
        assertNull(reset.overnightType)
        assertNull(reset.booking)
        assertFalse(reset.stopReviewRequired)
        // Everything but food and the night is the same day as before.
        val cleared =
            planned.copy(
                breakfast = null,
                lunch = null,
                dinner = null,
                overnight = null,
                overnightType = null,
                booking = null,
                stopReviewRequired = false,
            )
        assertEquals(cleared, reset)
    }

    @Test
    fun `a day off keeps its weather place and stays a day off`() {
        val rest =
            TripPlanDay(
                "rest",
                2,
                tripId = "trip",
                isRestDay = true,
                dinner = TripMeal.PACK,
                overnightType = TripOvernight.CAMPSITE,
                booking = TripBooking.TO_BOOK,
                weatherLocation = WeatherForecastLocation(45.1, 6.1, 1500.0, "Village"),
            )
        val reset = rest.withUpdate(rest.foodAndNightsReset())

        assertTrue(reset.isRestDay)
        assertEquals(rest.weatherLocation, reset.weatherLocation)
        assertEquals(TripMeal.UNPLANNED, reset.meals[2])
        assertEquals(TripOvernight.UNPLANNED, reset.accommodation)
        assertNull(reset.booking)
    }

    @Test
    fun `only days with food or a night are edited, each through the day edit`() {
        val empty = TripPlanDay("empty", 2, tripId = "trip", plannedStartTime = "08:00", notes = "Rest")
        val nameOnly = TripPlanDay("name-only", 3, tripId = "trip", overnight = "Gîte")
        val edits = mutableMapOf<String, TripPlanDayUpdate>()

        resetTripFoodAndNights(listOf(planned, empty, nameOnly)) { id, edit ->
            val day = listOf(planned, empty, nameOnly).first { it.id == id }
            edits[id] = edit(day)
        }

        assertEquals(setOf("d1", "name-only"), edits.keys)
        assertNull(edits.getValue("name-only").overnight)
        assertEquals("07:30", edits.getValue("d1").plannedStartTime)
        assertEquals(45, edits.getValue("d1").breakMinutes)
        assertTrue(edits.getValue("d1").completed)
    }
}
