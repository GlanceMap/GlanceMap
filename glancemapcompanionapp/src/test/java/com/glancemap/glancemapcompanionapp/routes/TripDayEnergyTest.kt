package com.glancemap.glancemapcompanionapp.routes

import com.glancemap.glancemapcompanionapp.map.settings.PhoneActivityProfile
import com.glancemap.glancemapcompanionapp.map.settings.PhoneGeneralSettings
import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.profile.TrailPoint
import com.glancemap.trailcore.profile.buildTrailRouteProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class TripDayEnergyTest {
    @Test
    fun aDaysCaloriesFollowItsRouteAndNotTheActivityRecordWasLastUsedWith() {
        val points = (0..10).map { TrailPoint(GeoPoint(45.0 + it * 0.005, 6.0), elevationMeters = 500.0 + it * 20) }
        val summary = RouteLibrarySummary(5_500.0, 200.0, 0.0, 5_000.0, 0, 0.0, 0.0)
        val route = RouteLibraryRoute("tour", "Tour", "tour.gpx", 1L, summary)
        val hike = RouteLibraryRouteDetails(route, buildTrailRouteProfile(points), emptyList())
        val ride = hike.copy(activityProfile = PhoneActivityProfile.BIKE.storageValue)
        val day = TripPlanDay(id = "day", dayNumber = 1, routeId = "tour")
        val hiker = PhoneGeneralSettings()
        val cyclist = hiker.copy(recordingActivity = PhoneActivityProfile.BIKE)

        assertEquals(hike.tripDayEnergy(day, hiker), hike.tripDayEnergy(day, cyclist))
        assertNotEquals(hike.tripDayEnergy(day, hiker).activityKcal, ride.tripDayEnergy(day, hiker).activityKcal, 1.0)
    }
}
