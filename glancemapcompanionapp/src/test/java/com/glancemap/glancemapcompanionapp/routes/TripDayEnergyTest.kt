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
    private val points =
        (0..10).map { TrailPoint(GeoPoint(45.0 + it * 0.005, 6.0), elevationMeters = 500.0 + it * 20) }
    private val summary = RouteLibrarySummary(5_500.0, 200.0, 0.0, 5_000.0, 0, 0.0, 0.0)
    private val route = RouteLibraryRoute("tour", "Tour", "tour.gpx", 1L, summary)
    private val hike = RouteLibraryRouteDetails(route, buildTrailRouteProfile(points), emptyList())
    private val ride = hike.copy(activityProfile = PhoneActivityProfile.BIKE.storageValue)
    private val day = TripPlanDay(id = "day", dayNumber = 1, routeId = "tour")

    @Test
    fun aDaysCaloriesFollowItsRouteAndNotTheActivityRecordWasLastUsedWith() {
        val hiker = PhoneGeneralSettings()
        val cyclist = hiker.copy(recordingActivity = PhoneActivityProfile.BIKE)

        assertEquals(hike.tripDayEnergy(day, hiker), hike.tripDayEnergy(day, cyclist))
        assertNotEquals(hike.tripDayEnergy(day, hiker).activityKcal, ride.tripDayEnergy(day, hiker).activityKcal, 1.0)
    }

    @Test
    fun aRideDayAddsTheLuggageToTheBackpackAndAHikeDayDoesNot() {
        val backpackOnly = PhoneGeneralSettings(backpackWeightKg = 8f)
        val both = backpackOnly.copy(luggageWeightKg = 12f)
        val allInTheBackpack = backpackOnly.copy(backpackWeightKg = 20f)

        assertEquals(hike.tripDayEnergy(day, backpackOnly), hike.tripDayEnergy(day, both))
        assertEquals(
            ride.tripDayEnergy(day, allInTheBackpack).activityKcal,
            ride.tripDayEnergy(day, both).activityKcal,
            0.001,
        )
    }
}
