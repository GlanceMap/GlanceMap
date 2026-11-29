package com.glancemap.glancemapcompanionapp.routes

import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.profile.TrailPoint
import com.glancemap.trailcore.profile.TrailWindow
import com.glancemap.trailcore.profile.buildTrailRouteProfile
import com.google.gson.Gson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MissionDayCompletionTest {
    // Four linked stages of one 40 km GPX, then a day with its own 8 km GPX.
    private val planDays =
        listOf(
            stage("d1", 1, 0.0, 10_000.0),
            stage("d2", 2, 10_000.0, 20_000.0),
            stage("d3", 3, 20_000.0, 30_000.0),
            stage("d4", 4, 30_000.0, 40_000.0),
            MissionPlanDay("d5", 5, "own", adventureId = "trip"),
        )
    private val state =
        MissionPlanUiState(
            isLoading = false,
            planDays = planDays,
            days =
                planDays.map { day ->
                    val total = if (day.routeId == "own") 8_000.0 else 40_000.0
                    dayUi(day, total, longitude = if (day.routeId == "own") 7.0 else 6.0)
                },
        )

    @Test
    fun arrivalOfALinkedDayCanMoveUntilTheNextDayWouldBeTooShort() {
        val range = requireNotNull(state.arrivalRange("d2"))

        assertEquals(20_000.0, range.plannedMeters, 0.0)
        assertEquals(10_500.0, range.minMeters, 0.0)
        assertEquals(29_500.0, range.maxMeters, 0.0)
        assertEquals(3, range.nextDayNumber)
        assertEquals(17_350.0, range.snapped(17_362.0), 0.0)
        assertEquals(29_500.0, range.snapped(99_000.0), 0.0)
        assertEquals(7_350.0, range.dayMeters(17_350.0), 0.0)
        assertEquals(12_650.0, requireNotNull(range.nextDayMeters(17_350.0)), 0.0)
    }

    @Test
    fun lastLinkedStageOnlyTicksAndAnOwnGpxDayCanStopAnywhereOnItsFile() {
        assertNull(state.arrivalRange("d4"))

        val own = requireNotNull(state.arrivalRange("d5"))
        assertEquals(8_000.0, own.plannedMeters, 0.0)
        assertEquals(8_000.0, own.maxMeters, 0.0)
        assertNull(own.nextDayMeters(6_000.0))
    }

    @Test
    fun tickingADayAtItsRealStopMakesTheNextDayAbsorbTheDifference() {
        val d2 = planDays[1]

        val done = planDays.changeLinkedDay(d2.withUpdate(d2.completedAt(17_000.0)))

        assertTrue(done.first { it.id == "d2" }.completed)
        assertEquals(17_000.0, done.first { it.id == "d2" }.endDistanceMeters)
        assertEquals(17_000.0, done.first { it.id == "d3" }.startDistanceMeters, 0.0)
        // Later nights do not move by default.
        assertEquals(30_000.0, done.first { it.id == "d3" }.endDistanceMeters)
        done.validateStageLinks()
    }

    @Test
    fun tickingAsPlannedKeepsTheFinishAndOtherEditsKeepTheTick() {
        val d1 = planDays[0]

        val done = d1.withUpdate(d1.completedAt(null))
        val edited = done.withUpdate(done.toUpdate().copy(lunch = MissionMeal.PACK))

        assertEquals(10_000.0, done.endDistanceMeters)
        assertTrue(edited.completed)
        assertFalse(done.withUpdate(done.toUpdate().copy(completed = false)).completed)
    }

    @Test
    fun doneDayStoredInOlderPlansReadsAsNotDoneAndRoundTrips() {
        val legacy = Gson().fromJson("""{"id":"x","dayNumber":1}""", MissionPlanDay::class.java)
        assertFalse(legacy.completed)

        val saved = Gson().toJson(planDays[0].copy(completed = true))
        assertTrue(Gson().fromJson(saved, MissionPlanDay::class.java).completed)
    }

    @Test
    fun progressCountsDoneHikingDaysAndWhatIsLeft() {
        val progress =
            state
                .copy(
                    planDays = planDays.map { if (it.id == "d1") it.copy(completed = true) else it },
                    days =
                        state.days.map { ui ->
                            if (ui.day.id == "d1") ui.copy(day = ui.day.copy(completed = true)) else ui
                        },
                ).tripProgress()

        assertEquals(1, progress.doneDays)
        assertEquals(5, progress.hikingDays)
        assertEquals(38_000.0, progress.remainingMeters, 0.0)
    }

    @Test
    fun gapIsReportedOnlyBetweenDaysWithSeparateGpxFiles() {
        assertNull(state.gapToNextDayMeters("d2"))
        assertNull(state.gapToNextDayMeters("d5"))
        // d4 ends at longitude 6.0 and the own-GPX day starts a degree east: far more than 300 m.
        assertTrue(requireNotNull(state.gapToNextDayMeters("d4")) > 50_000.0)
    }

    @Test
    fun walkingTimeStopsSplitAFlatSectionEquallyAndSnapTo50Metres() {
        val profile = flatProfile(40_000.0)

        val stops = profile.evenStageStops(17_000.0, 40_000.0, 3)

        assertEquals(2, stops.size)
        // A third and two thirds of the way from km 17 to km 40; the fixture's distances are approximate.
        assertEquals(24_667.0, stops[0], 200.0)
        assertEquals(32_333.0, stops[1], 200.0)
        assertEquals(stops[0] - 17_000.0, stops[1] - stops[0], 100.0)
        assertTrue(stops.all { it % 50.0 == 0.0 })
        assertTrue(profile.evenStageStops(0.0, 40_000.0, 1).isEmpty())
    }

    @Test
    fun rebalanceSpreadsOnlyTheDaysThatAreNotDoneAndKeepsABookedNightFixed() {
        val profile = flatProfile(40_000.0)
        val d2 = planDays[1]
        val afterStop = planDays.changeLinkedDay(d2.withUpdate(d2.completedAt(17_000.0)))
        val ticked = afterStop.map { if (it.id == "d1") it.copy(completed = true) else it }
        assertTrue(ticked.canRebalanceRemainingStages())

        val rebalanced = ticked.rebalancedRemainingStages("trip") { profile }

        // Done days keep their real finish.
        assertEquals(17_000.0, rebalanced.first { it.id == "d2" }.endDistanceMeters)
        // d3 and d4 share the remaining 23 km equally instead of 13 km and 10 km.
        assertEquals(28_500.0, requireNotNull(rebalanced.first { it.id == "d3" }.endDistanceMeters), 200.0)
        assertEquals(40_000.0, rebalanced.first { it.id == "d4" }.endDistanceMeters)
        assertEquals("own", rebalanced.first { it.id == "d5" }.routeId)
        rebalanced.validateStageLinks()

        val booked = ticked.map { if (it.id == "d3") it.copy(booking = MissionBooking.BOOKED) else it }
        assertFalse(booked.canRebalanceRemainingStages())
        assertEquals(booked, booked.rebalancedRemainingStages("trip") { profile })
    }

    @Test
    fun linkedStagesCanBeRebalancedBeforeAnyDayIsDone() {
        assertTrue(planDays.canRebalanceRemainingStages())
    }

    private fun flatProfile(meters: Double) =
        buildTrailRouteProfile(
            (0..(meters / 100.0).toInt()).map { index ->
                TrailPoint(GeoPoint(45.0, 6.0 + index * 100.0 / METERS_PER_DEGREE), elevationMeters = 1_000.0)
            },
        )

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

    private fun dayUi(
        day: MissionPlanDay,
        routeTotal: Double,
        longitude: Double,
    ): MissionPlanDayUi {
        val end = day.endDistanceMeters ?: routeTotal
        val distance = end - day.startDistanceMeters
        val window = TrailWindow(day.startDistanceMeters, end, distance, 0.0, 0.0, 3_600.0)
        val summary = RouteLibrarySummary(routeTotal, 0.0, 0.0, 3_600.0, 0, 0.0, 0.0)
        return MissionPlanDayUi(
            day,
            RouteLibraryRoute(requireNotNull(day.routeId), "Route", "example.gpx", 0L, summary),
            window,
            MissionDayTimeline(window, emptyList()),
            MissionDayPlanProfile(distance, 3_600.0, emptyList()),
            mapPoints = listOf(GeoPoint(45.0, longitude), GeoPoint(45.0, longitude)),
        )
    }

    private companion object {
        const val METERS_PER_DEGREE = 78_847.0
    }
}
