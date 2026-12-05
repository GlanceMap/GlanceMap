package com.glancemap.glancemapcompanionapp.library

import android.content.Context
import android.content.res.Resources
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxSettingsPreferences
import com.glancemap.glancemapcompanionapp.map.guidance.PhoneGuidanceRouteDraft
import com.glancemap.glancemapcompanionapp.map.guidance.phoneGuidanceEtaConfig
import com.glancemap.glancemapcompanionapp.map.settings.PhoneGeneralSettingsPreferences
import com.glancemap.glancemapcompanionapp.routes.CompanionGpxRouteParser
import com.glancemap.glancemapcompanionapp.routes.MissionPlanDayUi
import com.glancemap.glancemapcompanionapp.routes.RouteLibraryViewModel
import com.glancemap.trailcore.profile.TrailPoint

/** The route a Library item gives guidance: its title, its points and how far along the GPX it starts. */
private data class PhoneLibraryGuidanceRoute(
    val title: String,
    val points: List<TrailPoint>,
    val offsetMeters: Double,
)

/**
 * Reads a Library item's track for guidance. A GPX that is the selected mission day's route starts where that
 * day starts. Runs on the IO dispatcher.
 */
internal suspend fun phoneLibraryGuidanceDraft(
    item: PhoneLibraryItem,
    context: Context,
    resources: Resources,
    selectedDay: MissionPlanDayUi?,
    routeLibraryViewModel: RouteLibraryViewModel,
): PhoneGuidanceRouteDraft {
    val route = phoneLibraryGuidanceRoute(item, context, resources, selectedDay, routeLibraryViewModel)
    require(route.points.size >= 2) {
        resources.getString(R.string.phone_guidance_route_unavailable)
    }
    val general = PhoneGeneralSettingsPreferences(context).load()
    val gpx = PhoneMapGpxSettingsPreferences(context).load()
    return PhoneGuidanceRouteDraft(
        trackId = item.key,
        trackTitle = route.title,
        points = route.points,
        routeOffsetMeters = route.offsetMeters,
        activityProfile = general.activityProfile.storageValue,
        etaConfig = phoneGuidanceEtaConfig(gpx, general),
    )
}

private suspend fun phoneLibraryGuidanceRoute(
    item: PhoneLibraryItem,
    context: Context,
    resources: Resources,
    selectedDay: MissionPlanDayUi?,
    routeLibraryViewModel: RouteLibraryViewModel,
): PhoneLibraryGuidanceRoute =
    when (item) {
        is PhoneLibraryItem.Gpx -> {
            val missionDay = selectedDay?.takeIf { it.route.id == item.route.id }
            val uri =
                missionDay?.let { selected -> routeLibraryViewModel.contentUriFor(selected.day) }
                    ?: routeLibraryViewModel.contentUriFor(item.route.id)
            val parsed =
                uri?.let { source ->
                    context.contentResolver
                        .openInputStream(source)
                        ?.use(CompanionGpxRouteParser::parse)
                } ?: error(resources.getString(R.string.library_gpx_unavailable))
            PhoneLibraryGuidanceRoute(
                item.route.displayName,
                parsed.points,
                missionDay?.day?.startDistanceMeters ?: 0.0,
            )
        }
        is PhoneLibraryItem.FolderGpx ->
            PhoneLibraryGuidanceRoute(item.item.displayName, item.item.track.points, 0.0)
        is PhoneLibraryItem.ReceivedGpx -> {
            val parsed = item.file.inputStream().use(CompanionGpxRouteParser::parse)
            PhoneLibraryGuidanceRoute(item.title, parsed.points, 0.0)
        }
        else -> error(resources.getString(R.string.phone_guidance_route_unavailable))
    }
