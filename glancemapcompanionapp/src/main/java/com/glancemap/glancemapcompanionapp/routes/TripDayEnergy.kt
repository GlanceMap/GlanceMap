package com.glancemap.glancemapcompanionapp.routes

import com.glancemap.glancemapcompanionapp.map.settings.PhoneGeneralSettings
import com.glancemap.glancemapcompanionapp.map.settings.restingKcal
import com.glancemap.trailcore.recording.estimatePlannedCalories

/** Runs the shared recording calorie model over this day's planned GPX section, as the route's own Hike | Bike. */
internal fun RouteLibraryRouteDetails.tripDayEnergy(
    day: TripPlanDay,
    general: PhoneGeneralSettings,
): TripDayEnergy {
    val window = tripPlanBriefing(day)
    val activity =
        profile.estimatePlannedCalories(
            startDistanceMeters = window.startDistanceMeters,
            endDistanceMeters = window.endDistanceMeters,
            userWeightKg = general.userWeightKg,
            backpackWeightKg = general.backpackWeightKg,
            luggageWeightKg = general.luggageWeightKg,
            bikeWeightKg = general.bikeWeightKg,
            activityProfile = activityProfile,
        )
    return TripDayEnergy(
        activityKcal = activity.grossKcal,
        // The walk's active energy plus a whole day at rest, from the profile's resting energy when set.
        dayKcal = activity.activeKcal + general.restingKcal(),
    )
}

internal fun PhoneGeneralSettings.restDayKcal(): Double = restingKcal()
