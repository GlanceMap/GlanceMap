package com.glancemap.glancemapcompanionapp.routes

import com.glancemap.glancemapcompanionapp.map.PhoneMapPointSelectionMarkerKind
import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.profile.TrailWindow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MissionTripTest {
    private val planDays =
        listOf(
            MissionPlanDay("d1", 1, "gpx", adventureId = "trip"),
            MissionPlanDay("off", 2, adventureId = "trip", isRestDay = true),
            MissionPlanDay("d3", 3, "gpx", adventureId = "trip"),
            MissionPlanDay("d4", 4, adventureId = "trip"),
        )
    private val state =
        MissionPlanUiState(
            isLoading = false,
            planDays = planDays,
            days =
                listOf(
                    dayUi(planDays[0], 10_000.0, longitudeFrom = 6.00),
                    dayUi(planDays[2], 30_000.0, longitudeFrom = 6.10),
                ),
        )

    @Test
    fun hikingDaysCycleThroughStageColoursAndDaysOffStayNeutral() {
        val stages = state.tripStages()

        assertEquals(listOf("d1", "off", "d3", "d4"), stages.map { it.day.id })
        assertEquals(MISSION_STAGE_COLORS_ARGB[0], stages[0].colorArgb)
        assertEquals(MISSION_REST_COLOR_ARGB, stages[1].colorArgb)
        assertEquals(MISSION_STAGE_COLORS_ARGB[1], stages[2].colorArgb)
        // A hiking day without a GPX yet still takes its place in the colour order.
        assertEquals(MISSION_STAGE_COLORS_ARGB[2], stages[3].colorArgb)
        assertNull(stages[3].ui)
    }

    @Test
    fun mapLayerDrawsOneColouredOverlayPerHikingDayAndANumberedNightAtEachFinish() {
        val layer = state.tripStages().tripMapLayer(selectedDayId = "d3", showNights = true)

        assertEquals(listOf("mission/d1", "mission/d3"), layer.overlays.map { it.id })
        assertEquals(MISSION_STAGE_COLORS_ARGB[1], layer.overlays[1].settings?.trackColorArgb)
        val widths = layer.overlays.map { requireNotNull(it.settings).trackWidth }
        assertTrue(widths[1] > widths[0])
        assertEquals(listOf("1", "3"), layer.markers.map { it.label })
        assertTrue(layer.markers.all { it.kind == PhoneMapPointSelectionMarkerKind.CHECKPOINT })
        assertEquals(6.12, layer.markers[1].point.longitude, 1e-9)
        assertEquals("d3", layer.focusKey)
    }

    @Test
    fun nightsCanBeHiddenAndFocusFallsBackToTheFirstHikingDay() {
        val layer = state.tripStages().tripMapLayer(selectedDayId = "off", showNights = false)

        assertTrue(layer.markers.isEmpty())
        assertEquals(2, layer.overlays.size)
        assertEquals("d1", layer.focusKey)
    }

    @Test
    fun tripProfileLaysHikingDaysEndToEndAndTapsResolveToADay() {
        val profile = state.tripStages().tripProfile()

        assertEquals(listOf("d1", "d3"), profile.map { it.dayId })
        assertEquals(0.0, profile[0].startMeters, 0.0)
        assertEquals(10_000.0, profile[1].startMeters, 0.0)
        assertEquals(40_000.0, profile[1].endMeters, 0.0)
        assertEquals(10_000.0, profile[1].points.first().first, 0.0)
        assertEquals("d1", profile.dayAtFraction(0.2f))
        assertEquals("d3", profile.dayAtFraction(0.26f))
        assertEquals("d3", profile.dayAtFraction(1.5f))
        assertNull(emptyList<MissionTripProfileStage>().dayAtFraction(0.5f))
        // Each fixture day climbs from 1,000 m to 1,500 m.
        assertEquals(1_250.0, requireNotNull(profile.elevationAt(5_000.0)), 1e-6)
        assertEquals(1_500.0, requireNotNull(profile.elevationAt(99_000.0)), 1e-6)
    }

    private fun dayUi(
        day: MissionPlanDay,
        distance: Double,
        longitudeFrom: Double,
    ): MissionPlanDayUi {
        val summary = RouteLibrarySummary(distance, 500.0, 300.0, 14_400.0, 0, 0.0, 0.0)
        val route = RouteLibraryRoute(requireNotNull(day.routeId), "Route ${day.id}", "example.gpx", 0L, summary)
        val window = TrailWindow(0.0, distance, distance, 500.0, 300.0, 14_400.0)
        return MissionPlanDayUi(
            day,
            route,
            window,
            MissionDayTimeline(window, emptyList()),
            MissionDayPlanProfile(
                distance,
                14_400.0,
                listOf(
                    MissionDayPlanProfilePoint(0.0, 0.0, 1_000.0),
                    MissionDayPlanProfilePoint(distance, 14_400.0, 1_500.0),
                ),
            ),
            mapPoints = listOf(GeoPoint(45.0, longitudeFrom), GeoPoint(45.0, longitudeFrom + 0.02)),
        )
    }
}
