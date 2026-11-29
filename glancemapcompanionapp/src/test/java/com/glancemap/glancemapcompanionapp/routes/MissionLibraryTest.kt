package com.glancemap.glancemapcompanionapp.routes

import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.profile.TrailPacingConfig
import com.glancemap.trailcore.profile.TrailPoint
import com.glancemap.trailcore.profile.buildTrailRouteProfile
import org.junit.Assert.assertEquals
import org.junit.Test

class MissionLibraryTest {
    private val first = MissionPlanDay("one", 1, routeId = "route", adventureId = "mission")
    private val second = first.copy(id = "two", dayNumber = 2)

    @Test
    fun `mission folders list available hiking stages in day order`() {
        val days =
            listOf(
                second.copy(plannedStartTime = "08:30"),
                first.copy(id = "rest", dayNumber = 3, isRestDay = true, routeId = null),
                first.copy(id = "missing", dayNumber = 4, routeId = "deleted"),
                first,
                first.copy(id = "other", adventureId = "other"),
            )

        val adventures = listOf(MissionAdventure("mission", "Hut Circuit", defaultStartTime = "07:00"))
        val stages = missionLibraryStages(days, adventures, setOf("route")).getValue("mission")

        assertEquals(listOf("one", "two"), stages.map(MissionPlanDay::id))
        assertEquals(listOf("07:00", "08:30"), stages.map(MissionPlanDay::plannedStartTime))
    }

    @Test
    fun `confirmed mission nights omit suggestions and stops awaiting review`() {
        val confirmed = second.copy(overnightType = MissionOvernight.BIVOUAC)
        val days =
            listOf(
                first,
                confirmed,
                first.copy(id = "review", overnight = "Hut", stopReviewRequired = true),
                first.copy(id = "none", overnight = "Old name", overnightType = MissionOvernight.NONE),
                first.copy(id = "legacy", dayNumber = 3, overnight = "Alpine Hut"),
            )

        assertEquals(listOf("two", "legacy"), missionLibraryNightDays(days).map(MissionPlanDay::id))
    }

    @Test
    fun `night checkpoint uses the same interpolated finish as the mission map`() {
        val profile =
            buildTrailRouteProfile(
                listOf(TrailPoint(GeoPoint(45.0, 6.0)), TrailPoint(GeoPoint(45.0, 6.02))),
                TrailPacingConfig(),
            )
        val route =
            RouteLibraryRoute(
                "route",
                "Hut Circuit",
                "hut-circuit.gpx",
                0L,
                RouteLibrarySummary(profile.totalDistanceMeters, 0.0, 0.0, 0.0, 0, 0.0, 0.0),
            )
        val details = RouteLibraryRouteDetails(route, profile, emptyList())
        val day = first.copy(endDistanceMeters = profile.totalDistanceMeters / 2)

        val finish = requireNotNull(details.missionDayFinish(day))
        assertEquals(6.01, finish.longitude, 1e-9)
        assertEquals(details.missionDayMapPoints(day).last(), finish)
    }
}
