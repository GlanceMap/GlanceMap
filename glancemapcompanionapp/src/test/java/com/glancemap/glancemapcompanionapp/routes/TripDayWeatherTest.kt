package com.glancemap.glancemapcompanionapp.routes

import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.profile.TrailPoint
import com.glancemap.trailcore.profile.buildTrailRouteProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TripDayWeatherTest {
    @Test
    fun `samples the exact GPX day start midpoint and finish`() {
        val details = routeDetails()
        val day =
            TripPlanDay(
                id = "day-2",
                dayNumber = 2,
                routeId = details.route.id,
                startDistanceMeters = 1_000.0,
                endDistanceMeters = 3_000.0,
            )

        val targets = details.tripDayWeatherTargets(day)

        assertEquals(
            listOf(
                TripDayWeatherSamplePosition.START,
                TripDayWeatherSamplePosition.MIDPOINT,
                TripDayWeatherSamplePosition.FINISH,
            ),
            targets.map { target -> target.position },
        )
        assertEquals(0.0, targets[0].distanceFromDayStartMeters, 0.1)
        assertEquals(1_000.0, targets[1].distanceFromDayStartMeters, 0.1)
        assertEquals(2_000.0, targets[2].distanceFromDayStartMeters, 0.1)
        assertEquals("Day 2 start", targets[0].location.label)
        assertEquals("Day 2 midpoint", targets[1].location.label)
        assertEquals("Day 2 finish", targets[2].location.label)
    }

    @Test
    fun `uses only locations from the selected trip day route`() {
        val targets =
            routeDetails()
                .tripDayWeatherTargets(
                    TripPlanDay(
                        id = "day",
                        dayNumber = 1,
                        routeId = "route",
                        startDistanceMeters = 0.0,
                        endDistanceMeters = 2_000.0,
                    ),
                )

        assertTrue(targets.all { target -> target.location.latitude == 46.0 })
        assertTrue(targets.all { target -> target.location.longitude in 11.0..11.04 })
    }

    @Test
    fun `aligns GPX weather samples with the planned hike start time`() {
        val day =
            TripPlanDay(
                id = "day",
                dayNumber = 1,
                routeId = "route",
                plannedDate = "2026-08-12",
                plannedStartTime = "07:30",
                startDistanceMeters = 0.0,
                endDistanceMeters = 2_000.0,
            )

        val targets = routeDetails().tripDayWeatherTargets(day)
        val plannedTimes = targets.mapNotNull { target -> target.plannedDateTime(day) }

        assertEquals("2026-08-12T07:30", plannedTimes.first().toString())
        assertTrue(plannedTimes.zipWithNext().all { (first, second) -> second.isAfter(first) })
        assertEquals(0L, targets.first().plannedOffsetSeconds)
    }

    @Test
    fun `spreads the day's breaks so the finish sample lands at the shown arrival`() {
        val details = routeDetails()
        val day =
            TripPlanDay(
                id = "day",
                dayNumber = 1,
                routeId = "route",
                plannedDate = "2026-08-12",
                plannedStartTime = "09:00",
                startDistanceMeters = 0.0,
                endDistanceMeters = 2_000.0,
                breakMinutes = 60,
            )
        val walking = details.tripPlanBriefing(day).estimatedDurationSeconds

        val targets = details.tripDayWeatherTargets(day)
        val finish = targets.last().plannedDateTime(day)

        assertEquals("09:00".tripArrivalTime(walking, 60), finish?.toLocalTime()?.format(HH_MM))
        assertEquals((walking + 3_600.0) / 2.0, targets[1].plannedOffsetSeconds.toDouble(), 1.0)
    }

    @Test
    fun `builds a bounded elevation and time profile for one trip day`() {
        val details = routeDetails()
        val day =
            TripPlanDay(
                id = "day",
                dayNumber = 1,
                routeId = details.route.id,
                startDistanceMeters = 1_000.0,
                endDistanceMeters = 3_000.0,
            )

        val profile = details.tripDayPlanProfile(day)

        assertEquals(0.0, profile.points.first().distanceFromDayStartMeters, 0.1)
        assertEquals(profile.totalDistanceMeters, profile.points.last().distanceFromDayStartMeters, 0.1)
        assertEquals(0.0, profile.points.first().estimatedOffsetSeconds, 0.1)
        assertEquals(profile.estimatedDurationSeconds, profile.points.last().estimatedOffsetSeconds, 0.1)
        assertTrue(profile.points.all { point -> point.elevationMeters != null })
    }

    private fun routeDetails(): RouteLibraryRouteDetails {
        val profile =
            buildTrailRouteProfile(
                points =
                    (0..4).map { index ->
                        TrailPoint(
                            location = GeoPoint(latitude = 46.0, longitude = 11.0 + index * 0.01),
                            elevationMeters = 1_000.0 + index * 100.0,
                        )
                    },
            )
        return RouteLibraryRouteDetails(
            route =
                RouteLibraryRoute(
                    id = "route",
                    displayName = "Dolomites Loop",
                    storedFileName = "dolomites.gpx",
                    importedAtMillis = 1L,
                    summary =
                        RouteLibrarySummary(
                            distanceMeters = profile.totalDistanceMeters,
                            elevationGainMeters = profile.totalAscentMeters,
                            elevationLossMeters = profile.totalDescentMeters,
                            estimatedDurationSeconds = profile.estimatedDurationSeconds,
                            waypointCount = 0,
                            firstThirtyMinutesDistanceMeters = 0.0,
                            firstThirtyMinutesAscentMeters = 0.0,
                        ),
                ),
            profile = profile,
            waypoints = emptyList(),
        )
    }
}

private val HH_MM =
    java.time.format.DateTimeFormatter
        .ofPattern("HH:mm")
