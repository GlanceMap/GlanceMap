package com.glancemap.glancemapcompanionapp.routes

import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.glancemapcompanionapp.map.overlays.withDirectionArrows
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPointSelectionMarkerKind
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
    fun mapLayerDrawsOneColouredOverlayPerHikingDayAMoonAtEachNightAndANumberedFinish() {
        val layer = state.tripStages().tripMapLayer(selectedDayId = "d3")

        assertEquals(listOf("mission/d1", "mission/d3"), layer.overlays.map { it.id })
        assertEquals(MISSION_STAGE_COLORS_ARGB[1], layer.overlays[1].settings?.trackColorArgb)
        val widths = layer.overlays.map { requireNotNull(it.settings).trackWidth }
        assertTrue(widths[1] > widths[0])
        assertEquals(listOf("d1", "d3"), layer.dayMarkers.map { it.first })
        assertEquals(
            listOf(PhoneMapPointSelectionMarkerKind.NIGHT, PhoneMapPointSelectionMarkerKind.ROUTE_END),
            layer.markers.map { it.kind },
        )
        assertEquals(MISSION_STAGE_COLORS_ARGB.take(2), layer.markers.map { it.colorArgb })
        assertNull(layer.markers[0].label)
        assertEquals("3", layer.markers[1].label)
        assertEquals(6.12, layer.markers[1].point.longitude, 1e-9)
        assertEquals("d3", layer.focusKey)
    }

    @Test
    fun stageDirectionArrowsFollowTheGpxSettingInsteadOfTheSelection() {
        val layer = state.tripStages().tripMapLayer(selectedDayId = "d3")

        assertTrue(layer.overlays.none { requireNotNull(it.settings).directionArrowsEnabled })
        val withArrows = layer.overlays.withDirectionArrows(enabled = true)
        assertTrue(withArrows.all { requireNotNull(it.settings).directionArrowsEnabled })
        assertEquals(layer.overlays.map { it.settings?.trackWidth }, withArrows.map { it.settings?.trackWidth })
        val withoutArrows = layer.overlays.withDirectionArrows(enabled = false)
        assertTrue(withoutArrows.zip(layer.overlays).all { (unchanged, original) -> unchanged === original })
    }

    @Test
    fun aDraggedNightMovesItsMoonAlongBothLinkedDaysWithoutTouchingTheOverlays() {
        val stages = state.tripStages()
        val layer = stages.tripMapLayer(selectedDayId = "d1")
        // Day 1 covers trip 0–10 km and day 3 10–40 km; their map sections run 6.00–6.02 and 6.10–6.12.
        val handle = MissionNightHandle("d1", 1, 3, 10_000.0, 10_000.0, 0.0, 40_000.0)

        val atNight = requireNotNull(stages.nightPreviewPoint(MissionNightDrag(handle, 10_000.0)))
        val laterInDayThree = requireNotNull(stages.nightPreviewPoint(MissionNightDrag(handle, 39_000.0)))
        val moved = layer.withNightAt(MissionNightPreview("d1", laterInDayThree))

        assertTrue(laterInDayThree.longitude > atNight.longitude)
        assertEquals(laterInDayThree, moved.markers[0].point)
        assertEquals(layer.markers[1], moved.markers[1])
        assertTrue(moved.overlays === layer.overlays)
        assertTrue(layer.withNightAt(null) === layer)
    }

    @Test
    fun theMapFollowsADraggedNightAndStopsFollowingWhenNoNightIsDragged() {
        val layer = state.tripStages().tripMapLayer(selectedDayId = "d1")
        val dragged = PhoneMapCoordinate(45.5, 6.11)

        assertNull(layer.follow)
        assertEquals(dragged, layer.withNightAt(MissionNightPreview("d1", dragged)).follow)
        // Following does not move the per-day focus, so picking a day still works as before.
        assertEquals(layer.focusKey, layer.withNightAt(MissionNightPreview("d1", dragged)).focusKey)
        assertNull(layer.withNightAt(null).follow)
    }

    @Test
    fun followMovesAreThrottledToTheHikeCursorPace() {
        assertEquals(120L, missionNightFollowDelayMillis(lastMoveAtMillis = 1_000L, nowMillis = 1_000L))
        assertEquals(40L, missionNightFollowDelayMillis(lastMoveAtMillis = 1_000L, nowMillis = 1_080L))
        assertEquals(0L, missionNightFollowDelayMillis(lastMoveAtMillis = 1_000L, nowMillis = 1_500L))
    }

    @Test
    fun nightsAlwaysShowAndFocusFallsBackToTheFirstHikingDay() {
        val layer = state.tripStages().tripMapLayer(selectedDayId = "off")

        assertEquals(2, layer.markers.size)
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
