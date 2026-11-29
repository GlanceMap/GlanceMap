package com.glancemap.glancemapcompanionapp.routes

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MissionDayReorderTest {
    // A hiking row is 120 px, a day off 60 px (spacing included).
    private val pitches = listOf(120, 120, 60, 120, 120)

    @Test
    fun dayOffStaysUntilItCoversHalfOfItsNeighbour() {
        assertEquals(2, missionDragTargetIndex(fromIndex = 2, dragOffsetPx = 59f, rowPitchesPx = pitches))
        assertEquals(3, missionDragTargetIndex(fromIndex = 2, dragOffsetPx = 61f, rowPitchesPx = pitches))
        assertEquals(2, missionDragTargetIndex(fromIndex = 2, dragOffsetPx = -59f, rowPitchesPx = pitches))
        assertEquals(1, missionDragTargetIndex(fromIndex = 2, dragOffsetPx = -61f, rowPitchesPx = pitches))
    }

    @Test
    fun dragPassesSeveralRowsOfDifferentHeightsAndStopsAtTheEnds() {
        assertEquals(4, missionDragTargetIndex(fromIndex = 2, dragOffsetPx = 181f, rowPitchesPx = pitches))
        assertEquals(4, missionDragTargetIndex(fromIndex = 2, dragOffsetPx = 5_000f, rowPitchesPx = pitches))
        assertEquals(0, missionDragTargetIndex(fromIndex = 2, dragOffsetPx = -5_000f, rowPitchesPx = pitches))
    }

    @Test
    fun unmeasuredOrMissingRowKeepsItsSlot() {
        assertEquals(-1, missionDragTargetIndex(fromIndex = -1, dragOffsetPx = 300f, rowPitchesPx = pitches))
        assertEquals(0, missionDragTargetIndex(fromIndex = 0, dragOffsetPx = 300f, rowPitchesPx = emptyList()))
    }

    @Test
    fun rowsBetweenTheSlotsSlideTowardTheDraggedRowsOldSlot() {
        assertEquals(listOf(0, 0, 0, -1, -1), (0..4).map { missionDragShift(it, fromIndex = 2, targetIndex = 4) })
        assertEquals(listOf(1, 1, 0, 0, 0), (0..4).map { missionDragShift(it, fromIndex = 2, targetIndex = 0) })
        assertEquals(listOf(0, 0, 0, 0, 0), (0..4).map { missionDragShift(it, fromIndex = -1, targetIndex = 3) })
    }

    @Test
    fun onlyDaysOffCanBeDraggedAndTheyPreviewTheirNewDate() {
        val rest = MissionPlanDay("rest", 3, plannedDate = "2026-06-18", isRestDay = true, notes = "Resupply")
        val slot = MissionPlanDay("hike", 4, "route", plannedDate = "2026-06-19")

        assertTrue(rest.canBeDragged())
        assertFalse(slot.canBeDragged())
        val preview = rest.previewIn(slot)
        assertEquals(4, preview.dayNumber)
        assertEquals("2026-06-19", preview.plannedDate)
        assertEquals("Resupply", preview.notes)
    }

    @Test
    fun movingADayOffBetweenLinkedStagesKeepsTheLink() {
        val days =
            listOf(
                stage("a", 1, 0.0, 10_000.0),
                MissionPlanDay("off", 2, isRestDay = true),
                stage("b", 3, 10_000.0, 20_000.0),
                stage("c", 4, 20_000.0, 30_000.0),
            )

        val moved = days.moveMissionPlanDay("off", 2).unlinkReorderedStageGroups()

        assertEquals(listOf("a", "b", "off", "c"), moved.map { it.id })
        assertTrue(moved.filterNot { it.isRestDay }.all { it.stageGroupId == "g" })
    }

    @Test
    fun dayOffOnALinkedStageInsertsADayAndMovesTheStagesBack() {
        val days =
            listOf(
                stage("a", 1, 0.0, 10_000.0),
                stage("b", 2, 10_000.0, 20_000.0),
                stage("c", 3, 20_000.0, 30_000.0),
            )

        val result = days.insertMissionRestDayBefore("b", MissionPlanDay("off", 1, "gpx"))

        assertEquals(listOf("a", "off", "b", "c"), result.map { it.id })
        assertEquals(listOf(1, 2, 3, 4), result.map { it.dayNumber })
        assertTrue(result.single { it.id == "off" }.isRestDay)
        // No trail is lost: every stage keeps its GPX section and the set stays linked.
        val sections = { list: List<MissionPlanDay> -> list.map { it.startDistanceMeters to it.endDistanceMeters } }
        assertEquals(sections(days), sections(result.filterNot { it.isRestDay }))
        assertTrue(result.filterNot { it.isRestDay }.all { it.stageGroupId == "g" })
        result.validateStageLinks()
    }

    @Test(expected = IllegalArgumentException::class)
    fun dayOffOnAMissingDayIsRefused() {
        listOf(stage("a", 1, 0.0, 10_000.0)).insertMissionRestDayBefore("gone", MissionPlanDay("off", 1))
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
        startDistanceMeters = start,
        endDistanceMeters = end,
        stageGroupId = "g",
    )
}
