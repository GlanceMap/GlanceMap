package com.glancemap.glancemapcompanionapp.routes

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.io.path.createTempDirectory

class MissionAdventureCopyTest {
    private val original = MissionAdventure("trip", "Croatie", "2026-06-16", "2026-06-19", people = 2, notes = "Ferry")
    private val other = MissionAdventure("other", "GR20")
    private val days =
        listOf(
            stage("d1", 1, 0.0, 15_000.0).copy(breakfast = MissionMeal.PACK, notes = "Early start"),
            MissionPlanDay(
                "d2",
                2,
                adventureId = "trip",
                isRestDay = true,
                overnightType = MissionOvernight.REFUGE,
                booking = MissionBooking.BOOKED,
            ),
            stage("d3", 3, 15_000.0, 30_000.0).copy(overnight = "Refuge Vojak", stopReviewRequired = true),
            MissionPlanDay("o1", 1, adventureId = "other", isRestDay = true),
        )
    private val index =
        MissionPlanRepository.MissionPlanIndex(
            days = days,
            selectedDayId = "d1",
            adventures = listOf(original, other),
            selectedAdventureId = "trip",
        )

    @Test
    fun duplicateCopiesDaysUnderNewIdsAndSelectsTheCopy() {
        var next = 0
        val result =
            index.withDuplicatedAdventure("trip", MissionAdventureDuplicate("Croatie · Plan B")) { "new-${next++}" }

        val copy = result.adventures.last()
        assertEquals("Croatie · Plan B", copy.name)
        assertEquals(original.startDate, copy.startDate)
        assertEquals("Ferry", copy.notes)
        assertEquals(copy.id, result.selectedAdventureId)
        assertNull(result.selectedDayId)
        val copied = result.days.filter { it.adventureId == copy.id }
        assertEquals(listOf(1, 2, 3), copied.map { it.dayNumber })
        assertTrue(copied.none { day -> days.any { it.id == day.id } })
        assertEquals(MissionMeal.PACK, copied[0].breakfast)
        assertEquals(MissionBooking.BOOKED, copied[1].booking)
        // The original is untouched.
        assertEquals(days, result.days.filter { it.adventureId != copy.id })
    }

    @Test
    fun duplicateKeepsStagesLinkedInsideTheCopyOnly() {
        val result = index.withDuplicatedAdventure("trip", MissionAdventureDuplicate("B"))

        val copied = result.days.filter { it.adventureId == result.selectedAdventureId && !it.isRestDay }
        val group = copied.first().stageGroupId
        assertTrue(group != null && group != "g")
        assertTrue(copied.all { it.stageGroupId == group })
        result.days.validateStageLinks()
    }

    @Test
    fun duplicateCanDropLogisticsAndNotes() {
        val result =
            index.withDuplicatedAdventure(
                "trip",
                MissionAdventureDuplicate("Fresh", keepLogistics = false, keepNotes = false),
            )

        val copy = result.adventures.last()
        val copied = result.days.filter { it.adventureId == copy.id }
        assertNull(copy.notes)
        assertTrue(copied.all { it.meals.all { meal -> meal == MissionMeal.UNPLANNED } })
        assertTrue(copied.all { it.accommodation == MissionOvernight.UNPLANNED && it.booking == null })
        assertTrue(copied.none { it.stopReviewRequired || it.notes != null })
        // Routes and stage boundaries are the plan itself, so they always stay.
        val originalEnds = days.filter { it.adventureId == "trip" }.map { it.endDistanceMeters }
        assertEquals(originalEnds, copied.map { it.endDistanceMeters })
    }

    @Test
    fun deleteRemovesOnlyThatAdventureAndItsDays() {
        val result = index.withoutAdventure("trip")

        assertEquals(listOf(other), result.adventures)
        assertEquals(listOf("o1"), result.days.map { it.id })
        assertEquals("other", result.selectedAdventureId)
        assertNull(result.selectedDayId)
    }

    @Test
    fun deletingTheLastAdventureLeavesAnEmptyPlan() {
        val result = index.withoutAdventure("trip").withoutAdventure("other")

        assertTrue(result.adventures.isEmpty() && result.days.isEmpty())
        assertNull(result.selectedAdventureId)
    }

    @Test
    fun repositoryPersistsDuplicateAndDelete() {
        val directory = createTempDirectory("mission-copy").toFile()
        try {
            runBlocking {
                val repository = MissionPlanRepository(directory, "Legacy")
                repository.saveAdventure(null, MissionAdventureUpdate("Trip", "2026-06-16", "2026-06-17", 1, null))
                val tripId = requireNotNull(repository.load().selectedAdventureId)
                repository.addDay(isRestDay = true)

                val copied = repository.duplicateAdventure(tripId, MissionAdventureDuplicate("Trip B"))
                val copyId = requireNotNull(copied.selectedAdventureId)
                assertEquals(2, MissionPlanRepository(directory, "Legacy").load().adventures.size)

                repository.deleteAdventure(tripId)
                val restored = MissionPlanRepository(directory, "Legacy").load()
                assertEquals(listOf(copyId), restored.adventures.map { it.id })
                assertTrue(restored.days.all { it.adventureId == copyId })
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
    ) = MissionPlanDay(
        id,
        number,
        "gpx",
        adventureId = "trip",
        startDistanceMeters = start,
        endDistanceMeters = end,
        stageGroupId = "g",
    )
}
