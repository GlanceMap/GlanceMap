package com.glancemap.glancemapcompanionapp.routes

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.io.path.createTempDirectory

class TripCopyTest {
    private val original = Trip("trip", "Croatie", "2026-06-16", "2026-06-19", people = 2, notes = "Ferry")
    private val other = Trip("other", "GR20")
    private val days =
        listOf(
            stage("d1", 1, 0.0, 15_000.0).copy(breakfast = TripMeal.PACK, notes = "Early start"),
            TripPlanDay(
                "d2",
                2,
                tripId = "trip",
                isRestDay = true,
                overnightType = TripOvernight.REFUGE,
                booking = TripBooking.BOOKED,
            ),
            stage("d3", 3, 15_000.0, 30_000.0).copy(overnight = "Refuge Vojak", stopReviewRequired = true),
            TripPlanDay("o1", 1, tripId = "other", isRestDay = true),
        )
    private val index =
        TripPlanRepository.TripPlanIndex(
            days = days,
            selectedDayId = "d1",
            trips = listOf(original, other),
            selectedTripId = "trip",
        )

    @Test
    fun duplicateCopiesDaysUnderNewIdsAndSelectsTheCopy() {
        var next = 0
        val result =
            index.withDuplicatedTrip("trip", TripDuplicate("Croatie · Plan B")) { "new-${next++}" }

        val copy = result.trips.last()
        assertEquals("Croatie · Plan B", copy.name)
        assertEquals(original.startDate, copy.startDate)
        assertEquals("Ferry", copy.notes)
        assertEquals(copy.id, result.selectedTripId)
        assertNull(result.selectedDayId)
        val copied = result.days.filter { it.tripId == copy.id }
        assertEquals(listOf(1, 2, 3), copied.map { it.dayNumber })
        assertTrue(copied.none { day -> days.any { it.id == day.id } })
        assertEquals(TripMeal.PACK, copied[0].breakfast)
        assertEquals(TripBooking.BOOKED, copied[1].booking)
        // The original is untouched.
        assertEquals(days, result.days.filter { it.tripId != copy.id })
    }

    @Test
    fun duplicateKeepsStagesLinkedInsideTheCopyOnly() {
        val result = index.withDuplicatedTrip("trip", TripDuplicate("B"))

        val copied = result.days.filter { it.tripId == result.selectedTripId && !it.isRestDay }
        val group = copied.first().stageGroupId
        assertTrue(group != null && group != "g")
        assertTrue(copied.all { it.stageGroupId == group })
        result.days.validateStageLinks()
    }

    @Test
    fun duplicateCanDropLogisticsAndNotes() {
        val result =
            index.withDuplicatedTrip(
                "trip",
                TripDuplicate("Fresh", keepLogistics = false, keepNotes = false),
            )

        val copy = result.trips.last()
        val copied = result.days.filter { it.tripId == copy.id }
        assertNull(copy.notes)
        assertTrue(copied.all { it.meals.all { meal -> meal == TripMeal.UNPLANNED } })
        assertTrue(copied.all { it.accommodation == TripOvernight.UNPLANNED && it.booking == null })
        assertTrue(copied.none { it.stopReviewRequired || it.notes != null })
        // Routes and stage boundaries are the plan itself, so they always stay.
        val originalEnds = days.filter { it.tripId == "trip" }.map { it.endDistanceMeters }
        assertEquals(originalEnds, copied.map { it.endDistanceMeters })
    }

    @Test
    fun deleteRemovesOnlyThatTripAndItsDays() {
        val result = index.withoutTrip("trip")

        assertEquals(listOf(other), result.trips)
        assertEquals(listOf("o1"), result.days.map { it.id })
        assertEquals("other", result.selectedTripId)
        assertNull(result.selectedDayId)
    }

    @Test
    fun deletingTheLastTripLeavesAnEmptyPlan() {
        val result = index.withoutTrip("trip").withoutTrip("other")

        assertTrue(result.trips.isEmpty() && result.days.isEmpty())
        assertNull(result.selectedTripId)
    }

    @Test
    fun repositoryPersistsDuplicateAndDelete() {
        val directory = createTempDirectory("trip-copy").toFile()
        try {
            runBlocking {
                val repository = TripPlanRepository(directory, "Legacy")
                repository.saveTrip(null, TripUpdate("Trip", "2026-06-16", "2026-06-17", 1, null))
                val tripId = requireNotNull(repository.load().selectedTripId)
                repository.addDay(isRestDay = true)

                val copied = repository.duplicateTrip(tripId, TripDuplicate("Trip B"))
                val copyId = requireNotNull(copied.selectedTripId)
                assertEquals(2, TripPlanRepository(directory, "Legacy").load().trips.size)

                repository.deleteTrip(tripId)
                val restored = TripPlanRepository(directory, "Legacy").load()
                assertEquals(listOf(copyId), restored.trips.map { it.id })
                assertTrue(restored.days.all { it.tripId == copyId })
            }
        } finally {
            directory.deleteRecursively()
        }
    }

    private fun stage(
        id: String,
        number: Int,
        start: Double,
        end: Double,
    ) = TripPlanDay(
        id,
        number,
        "gpx",
        tripId = "trip",
        startDistanceMeters = start,
        endDistanceMeters = end,
        stageGroupId = "g",
    )
}
