package com.glancemap.glancemapcompanionapp.routes

import com.glancemap.glancemapcompanionapp.map.PhoneGeneralSettings
import com.glancemap.trailcore.recording.RecordingCalorieEstimate
import com.glancemap.trailcore.recording.estimatePlannedCalories
import com.glancemap.trailcore.recording.plannedDayEnergyKcal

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
        dayKcal = plannedDayEnergyKcal(activity, general.userWeightKg),
    )
}

internal fun PhoneGeneralSettings.restDayKcal(): Double = plannedDayEnergyKcal(RecordingCalorieEstimate(), userWeightKg)
