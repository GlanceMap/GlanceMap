package com.glancemap.glancemapcompanionapp.routes

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class TripDefaultBreaksTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private val threeDays =
        TripUpdate(
            name = "Croatie",
            startDate = "2026-11-27",
            endDate = "2026-11-29",
            people = 1,
            notes = null,
            defaultBreakMinutes = 45,
        )

    @Test
    fun `a new trip's hiking days start with its daily breaks`() =
        runBlocking {
            val repository = TripPlanRepository(temporaryFolder.root, "Legacy")

            val created = repository.saveTrip(null, threeDays)

            assertEquals(45, created.selectedTrip?.defaultBreakMinutes)
            assertEquals(listOf(45, 45, 45), created.days.map { it.breakMinutes })
        }

    @Test
    fun `changing the default moves days still on it and keeps a day's own breaks`() =
        runBlocking {
            val repository = TripPlanRepository(temporaryFolder.root, "Legacy")
            val created = repository.saveTrip(null, threeDays)
            val id = requireNotNull(created.selectedTripId)
            val ownBreaks = created.days[1].id
            repository.editDay(ownBreaks) { it.toUpdate().copy(breakMinutes = 90) }

            val saved = repository.saveTrip(id, threeDays.copy(endDate = "2026-11-30", defaultBreakMinutes = 30))

            assertEquals(listOf(30, 90, 30, 30), saved.days.sortedBy { it.dayNumber }.map { it.breakMinutes })
        }

    @Test
    fun `no default leaves days without breaks, and an added hiking day takes the default`() =
        runBlocking {
            val repository = TripPlanRepository(temporaryFolder.root, "Legacy")
            val created = repository.saveTrip(null, threeDays.copy(defaultBreakMinutes = 0))
            assertEquals(listOf(null, null, null), created.days.map { it.breakMinutes })
            assertEquals(null, created.selectedTrip?.defaultBreakMinutes)

            repository.saveTrip(requireNotNull(created.selectedTripId), threeDays)
            val added = repository.addDay()
            val rest = repository.addDay(isRestDay = true)

            assertEquals(45, added.days.maxBy { it.dayNumber }.breakMinutes)
            assertEquals(null, rest.days.maxBy { it.dayNumber }.breakMinutes)
        }

    @Test
    fun onlyANewTripStartsWithAnHourOfBreaks() {
        val unsaved: Trip? = null
        assertEquals(60, unsaved.editorBreakMinutes())
        assertEquals(0, Trip("old", "Old").editorBreakMinutes())
        assertEquals(30, Trip("own", "Own", defaultBreakMinutes = 30).editorBreakMinutes())
        assertEquals("09:00", TRIP_DEFAULT_START_TIME)
    }
}
