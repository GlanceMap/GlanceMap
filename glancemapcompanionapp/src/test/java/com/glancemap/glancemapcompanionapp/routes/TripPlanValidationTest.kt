package com.glancemap.glancemapcompanionapp.routes

import com.google.gson.Gson
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.File
import kotlin.io.path.createTempDirectory

class TripPlanValidationTest {
    @Test
    fun invalidSavedDayExplainsTheFieldInsteadOfFailedRequirement() {
        val json = """{"days":[{"id":"day","dayNumber":0}]}"""
        val error = assertThrows(IllegalArgumentException::class.java) { decodeTripPlanIndex(json, "Legacy") }
        assertEquals("A planned day has an invalid day number.", error.message)
    }

    @Test
    fun savedPlanStructureErrorsRemainDistinct() {
        val missing = assertThrows(IllegalArgumentException::class.java) { decodeTripPlanIndex("{}", "Legacy") }
        assertEquals("The saved trip plan is missing its day list.", missing.message)
        val unreadable =
            assertThrows(IllegalArgumentException::class.java) {
                decodeTripPlanIndex("{\"days\":null}", "Legacy")
            }
        assertEquals("The saved trip day list could not be read.", unreadable.message)
        val plan =
            TripPlanRepository.TripPlanIndex(
                days = listOf(TripPlanDay("day", 1, tripId = "missing")),
                trips = listOf(Trip("trip", "Trip")),
            )
        val orphan =
            assertThrows(IllegalArgumentException::class.java) {
                decodeTripPlanIndex(Gson().toJson(plan), "Legacy")
            }
        assertEquals("A saved day belongs to a trip that is missing.", orphan.message)
    }

    @Test
    fun invalidTripDetailsExplainWhyTheyWereRejected() {
        val people = assertThrows(IllegalArgumentException::class.java) { Trip("trip", "Trip", people = 0) }
        assertEquals("A trip must have between 1 and 99 hikers.", people.message)
        val date =
            assertThrows(IllegalArgumentException::class.java) {
                Trip("trip", "Trip", startDate = "2026-10-18", endDate = "2026-10-17")
            }
        assertEquals("The trip end date is before its start date.", date.message)
    }

    @Test
    fun staleDayEditsExplainTheFailureAndPreserveTheSavedPlan() =
        runBlocking {
            val directory = createTempDirectory("trip-validation").toFile()
            try {
                val repository = TripPlanRepository(directory, "Legacy")
                repository.saveTrip(null, TripUpdate("Trip", "2026-10-18", "2026-10-19", 1, null))
                val file = File(directory, "trip-plan.json")
                val before = file.readText()
                val failure = runCatching { repository.assignRoute("removed-day", "route") }.exceptionOrNull()
                assertEquals("This day no longer exists. Reopen the trip and try again.", failure?.message)
                assertEquals(before, file.readText())
            } finally {
                directory.deleteRecursively()
            }
        }
}
