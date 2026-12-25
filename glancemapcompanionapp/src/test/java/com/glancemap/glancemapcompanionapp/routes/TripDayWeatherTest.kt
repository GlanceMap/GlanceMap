package com.glancemap.glancemapcompanionapp.routes

import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.profile.TrailPoint
import com.glancemap.trailcore.profile.TrailRouteProfile
import com.glancemap.trailcore.profile.buildTrailRouteProfile
import com.glancemap.trailcore.profile.windowBetweenDistances
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TripDayWeatherTest {
    @Test
    fun `a short day samples its exact GPX start and finish`() {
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
            listOf(TripDayWeatherSamplePosition.START, TripDayWeatherSamplePosition.FINISH),
            targets.map { target -> target.position },
        )
        assertEquals(0.0, targets[0].distanceFromDayStartMeters, 0.1)
        assertEquals(2_000.0, targets[1].distanceFromDayStartMeters, 0.1)
        assertEquals("Day 2 start", targets[0].location.label)
        assertEquals("Day 2 finish", targets[1].location.label)
        // On screen a route point is a distance, never its English label; a stay keeps its own name.
        assertEquals("0 m", targets[0].placeText())
        val hut = targets[0].location.copy(label = "Refuge des Bans")
        assertEquals(
            "Refuge des Bans",
            targets[0].copy(position = TripDayWeatherSamplePosition.STAY, location = hut).placeText(),
        )
    }

    @Test
    fun `samples about every hour and a half, two to six points`() {
        assertEquals(2, tripDayWeatherSampleCount(0.0))
        assertEquals(2, tripDayWeatherSampleCount(90.0 * 60.0))
        assertEquals(3, tripDayWeatherSampleCount(2.5 * 3_600.0))
        assertEquals(5, tripDayWeatherSampleCount(6.0 * 3_600.0))
        assertEquals(6, tripDayWeatherSampleCount(7.87 * 3_600.0))
        assertEquals(6, tripDayWeatherSampleCount(12.0 * 3_600.0))
    }

    @Test
    fun `places each point by the climb-aware pacing, evenly in time with the breaks`() {
        // A steep climb first, then flat: the hiker covers less ground in the first hours.
        val profile =
            buildTrailRouteProfile(
                points =
                    (0..40).map { index ->
                        TrailPoint(
                            location = GeoPoint(latitude = 46.0, longitude = 11.0 + index * 0.01),
                            elevationMeters = 1_000.0 + minOf(index, 20) * 60.0,
                        )
                    },
            )
        val details = routeDetails(profile)
        val day = TripPlanDay(id = "day", dayNumber = 1, routeId = "route", breakMinutes = 60)
        val walking = details.tripPlanBriefing(day).estimatedDurationSeconds
        val daySeconds = walking + 3_600.0

        val targets = details.tripDayWeatherTargets(day)

        assertEquals(tripDayWeatherSampleCount(daySeconds), targets.size)
        assertTrue(targets.size in 3..6)
        assertEquals(TripDayWeatherSamplePosition.START, targets.first().position)
        assertEquals(TripDayWeatherSamplePosition.FINISH, targets.last().position)
        assertTrue(targets.drop(1).dropLast(1).all { it.position == TripDayWeatherSamplePosition.ALONG })
        val step = daySeconds / (targets.size - 1)
        // At most 1.5 hours apart, unless six points cannot cover the day that closely.
        assertTrue(targets.size == 6 || step <= 90.0 * 60.0)
        targets.forEachIndexed { index, target ->
            assertEquals(step * index, target.plannedOffsetSeconds.toDouble(), 1.0)
            // Its walking time from the start is its share of the day's walking, not of its distance.
            val walked = profile.windowBetweenDistances(0.0, target.distanceFromDayStartMeters).estimatedDurationSeconds
            assertEquals(walking * index / (targets.size - 1), walked, 5.0)
        }
        val first = targets[1]
        assertTrue(first.distanceFromDayStartMeters < profile.totalDistanceMeters / (targets.size - 1))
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
        assertEquals(walking + 3_600.0, targets.last().plannedOffsetSeconds.toDouble(), 1.0)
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

    private fun routeDetails(profile: TrailRouteProfile = defaultProfile()): RouteLibraryRouteDetails =
        RouteLibraryRouteDetails(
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

    private fun defaultProfile(): TrailRouteProfile =
        buildTrailRouteProfile(
            points =
                (0..4).map { index ->
                    TrailPoint(
                        location = GeoPoint(latitude = 46.0, longitude = 11.0 + index * 0.01),
                        elevationMeters = 1_000.0 + index * 100.0,
                    )
                },
        )
}

private val HH_MM =
    java.time.format.DateTimeFormatter
        .ofPattern("HH:mm")
