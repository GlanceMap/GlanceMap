package com.glancemap.glancemapcompanionapp.routes

import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.profile.TrailPacingConfig
import com.glancemap.trailcore.profile.TrailPoint
import com.glancemap.trailcore.profile.buildTrailRouteProfile
import org.junit.Assert.assertEquals
import org.junit.Test

class TripLibraryTest {
    private val first = TripPlanDay("one", 1, routeId = "route", tripId = "trip")
    private val second = first.copy(id = "two", dayNumber = 2)

    @Test
    fun `every hiking night shows before stays are chosen, except the last day`() {
        val days =
            listOf(
                first,
                second,
                first.copy(id = "rest", dayNumber = 3, isRestDay = true),
                first.copy(id = "last", dayNumber = 4),
            )

        assertEquals(listOf("one", "two"), tripLibraryNightDays(days).map(TripPlanDay::id))
    }

    @Test
    fun `no stay days are left out and a chosen stay on the last day is kept`() {
        val days =
            listOf(
                first.copy(overnight = "Old name", overnightType = TripOvernight.NONE),
                second.copy(stopReviewRequired = true, overnight = "Hut"),
                first.copy(id = "last", dayNumber = 3, overnightType = TripOvernight.CAMPSITE),
                first.copy(id = "other-trip", tripId = "other"),
            )

        assertEquals(listOf("two", "last"), tripLibraryNightDays(days).map(TripPlanDay::id))
    }

    @Test
    fun `an unplanned night is named by its number and a stop awaiting review hides its old stay`() {
        val names =
            TripLibraryNames(
                day = { "Day $it" },
                namedDay = { day, name -> "Day $day $name" },
                night = { "Night $it" },
                nightsCategory = "Nights",
            )
        val finish = GeoPoint(45.0, 6.0)

        val unplanned = tripNightPoint(first, finish, names)
        val review =
            tripNightPoint(
                second.copy(overnight = "Hut", overnightType = TripOvernight.REFUGE, stopReviewRequired = true),
                finish,
                names,
            )
        val refuge =
            tripNightPoint(second.copy(overnight = "Hut", overnightType = TripOvernight.REFUGE), finish, names)

        assertEquals("Night 1", unplanned.tags["name"])
        assertEquals("information", unplanned.tags["tourism"])
        assertEquals("Night 2", review.tags["name"])
        assertEquals("information", review.tags["tourism"])
        assertEquals("Hut", refuge.tags["name"])
        assertEquals("alpine_hut", refuge.tags["tourism"])
    }

    @Test
    fun `night checkpoint uses the same interpolated finish as the trip map`() {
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

        val finish = requireNotNull(details.tripDayFinish(day))
        assertEquals(6.01, finish.longitude, 1e-9)
        assertEquals(details.tripDayMapPoints(day).last(), finish)
    }
}
