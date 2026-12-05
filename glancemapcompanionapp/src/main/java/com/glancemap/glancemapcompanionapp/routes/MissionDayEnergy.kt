package com.glancemap.glancemapcompanionapp.routes

import com.glancemap.glancemapcompanionapp.map.settings.PhoneGeneralSettings
import com.glancemap.glancemapcompanionapp.map.settings.restingKcal
import com.glancemap.trailcore.recording.estimatePlannedCalories

/** Runs the shared recording calorie model over this day's planned GPX section. */
internal fun RouteLibraryRouteDetails.missionDayEnergy(
    day: MissionPlanDay,
    general: PhoneGeneralSettings,
): MissionDayEnergy {
    val window = missionPlanBriefing(day)
    val activity =
        profile.estimatePlannedCalories(
            startDistanceMeters = window.startDistanceMeters,
            endDistanceMeters = window.endDistanceMeters,
            userWeightKg = general.userWeightKg,
            backpackWeightKg = general.backpackWeightKg,
            bikeWeightKg = general.bikeWeightKg,
            activityProfile = general.activityProfile.storageValue,
        )
    return MissionDayEnergy(
        activityKcal = activity.grossKcal,
        // The walk's active energy plus a whole day at rest, from the profile's resting energy when set.
        dayKcal = activity.activeKcal + general.restingKcal(),
    )
}

internal fun PhoneGeneralSettings.restDayKcal(): Double = restingKcal()
