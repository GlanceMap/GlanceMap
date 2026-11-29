package com.glancemap.glancemapcompanionapp.routes

import com.glancemap.trailcore.profile.TrailWindow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MissionNightHandleTest {
    // Three linked stages of one GPX (0–10, 10–25, 25–40 km), then a day with its own GPX.
    private val stages =
        listOf(
            stage("d1", 1, 0.0, 10_000.0, group = "g"),
            MissionTripStage(MissionPlanDay("off", 2, isRestDay = true), null, MISSION_REST_COLOR_ARGB),
            stage("d3", 3, 10_000.0, 25_000.0, group = "g"),
            stage("d4", 4, 25_000.0, 40_000.0, group = "g"),
            stage("d5", 5, 0.0, 8_000.0, group = null),
        )

    @Test
    fun linkedNeighboursGetAHandleEvenAcrossADayOffButSeparateGpxDaysDoNot() {
        val handles = stages.nightHandles()

        assertEquals(listOf("d1", "d3"), handles.map { it.dayId })
        assertEquals(listOf(1 to 3, 3 to 4), handles.map { it.dayNumber to it.nextDayNumber })
        assertEquals(10_000.0, handles[0].tripMeters, 0.0)
        assertEquals(25_000.0, handles[1].tripMeters, 0.0)
        assertEquals(25_000.0, handles[1].gpxEndMeters, 0.0)
    }

    @Test
    fun draggingSnapsTo50MetresAndKeepsBothDaysAtLeast500Metres() {
        val handle = stages.nightHandles()[1]

        assertEquals(27_350.0, handle.targetTripMeters(27_362.0), 0.0)
        // Day 3 starts at 10 km and day 4 ends at 40 km on the trip axis.
        assertEquals(10_500.0, handle.targetTripMeters(2_000.0), 0.0)
        assertEquals(39_500.0, handle.targetTripMeters(90_000.0), 0.0)
    }

    @Test
    fun dropPositionTranslatesToTheGpxFinishToSave() {
        val handle = stages.nightHandles()[1]
        val drag = MissionNightDrag(handle, draggedTripMeters = 28_010.0)

        assertTrue(drag.moved)
        assertEquals(28_000.0, drag.targetTripMeters, 0.0)
        assertEquals(28_000.0, handle.gpxEndAt(drag.targetTripMeters), 0.0)
        assertEquals(18_000.0, drag.dayMeters, 0.0)
        assertEquals(12_000.0, drag.nextDayMeters, 0.0)
        assertFalse(MissionNightDrag(handle, handle.tripMeters + 10.0).moved)
    }

    @Test
    fun aGpxSectionThatStartsMidRouteStillSavesGpxDistances() {
        // The linked stages cover km 5–20 of their GPX; the trip axis starts at 0.
        val midRoute =
            listOf(
                stage("a", 1, 5_000.0, 12_000.0, group = "g"),
                stage("b", 2, 12_000.0, 20_000.0, group = "g"),
            )
        val handle = midRoute.nightHandles().single()

        assertEquals(7_000.0, handle.tripMeters, 0.0)
        assertEquals(13_000.0, handle.gpxEndAt(handle.targetTripMeters(8_000.0)), 0.0)
    }

    @Test
    fun onlyAHandleWithinReachIsGrabbed() {
        val handles = stages.nightHandles()

        assertEquals("d3", handles.grabbedAt(24_200.0, reachMeters = 1_000.0)?.dayId)
        assertNull(handles.grabbedAt(18_000.0, reachMeters = 1_000.0))
        assertNull(emptyList<MissionNightHandle>().grabbedAt(0.0, reachMeters = 1_000.0))
    }

    @Test
    fun stagesTooShortToShortenHaveNoHandle() {
        val tiny =
            listOf(
                stage("a", 1, 0.0, 400.0, group = "g"),
                stage("b", 2, 400.0, 900.0, group = "g"),
            )

        assertTrue(tiny.nightHandles().isEmpty())
    }

    @Test
    fun droppedNightMovesBothLinkedDaysThroughTheDayEditPathAndUndoRestoresThem() {
        val days = stages.map { it.day.copy(adventureId = "trip") }
        val handle = stages.nightHandles()[1]
        val d3 = days.first { it.id == "d3" }.copy(overnightType = MissionOvernight.REFUGE)
        val planned = days.map { if (it.id == "d3") d3 else it }

        val newEnd = handle.gpxEndAt(handle.targetTripMeters(28_000.0))
        val moved = planned.changeLinkedDay(d3.withUpdate(d3.toUpdate().copy(endDistanceMeters = newEnd)))

        assertEquals(28_000.0, moved.first { it.id == "d3" }.endDistanceMeters)
        assertEquals(28_000.0, moved.first { it.id == "d4" }.startDistanceMeters, 0.0)
        // The refuge was planned for the old stop, so it is flagged for review.
        assertTrue(moved.first { it.id == "d3" }.stopReviewRequired)
        moved.validateStageLinks()

        val movedD3 = moved.first { it.id == "d3" }
        val undone =
            moved.changeLinkedDay(movedD3.withUpdate(movedD3.toUpdate().copy(endDistanceMeters = handle.gpxEndMeters)))
        assertEquals(25_000.0, undone.first { it.id == "d3" }.endDistanceMeters)
        assertEquals(25_000.0, undone.first { it.id == "d4" }.startDistanceMeters, 0.0)
    }

    private fun stage(
        id: String,
        number: Int,
        start: Double,
        end: Double,
        group: String?,
    ): MissionTripStage {
        val day =
            MissionPlanDay(
                id,
                number,
                "gpx-$group",
                startDistanceMeters = start,
                endDistanceMeters = end,
                stageGroupId = group,
            )
        val distance = end - start
        val window = TrailWindow(start, end, distance, 0.0, 0.0, 3_600.0)
        val summary = RouteLibrarySummary(distance, 0.0, 0.0, 3_600.0, 0, 0.0, 0.0)
        val ui =
            MissionPlanDayUi(
                day,
                RouteLibraryRoute("gpx-$group", "Route", "example.gpx", 0L, summary),
                window,
                MissionDayTimeline(window, emptyList()),
                MissionDayPlanProfile(
                    distance,
                    3_600.0,
                    listOf(
                        MissionDayPlanProfilePoint(0.0, 0.0, 1_000.0),
                        MissionDayPlanProfilePoint(distance, 3_600.0, 1_200.0),
                    ),
                ),
            )
        return MissionTripStage(day, ui, MISSION_STAGE_COLORS_ARGB[0])
    }
}
