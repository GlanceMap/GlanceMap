package com.glancemap.glancemapcompanionapp.hike

import com.glancemap.glancemapcompanionapp.routes.MissionPlanDay
import com.glancemap.glancemapcompanionapp.routes.RouteLibraryRoute
import kotlin.math.abs

/** What the watch receives for the open activity: a whole Library GPX, or the mission [day] cut from it. */
internal data class PhoneHikeWatchTarget(
    val routeId: String,
    val day: MissionPlanDay? = null,
)

/** The part of the Library GPX that an activity tab shows. */
internal data class PhoneHikeTabSection(
    val trackId: String,
    val offsetMeters: Double,
    val distanceMeters: Double,
)

internal fun PhoneHikeRouteModel.tabSection(): PhoneHikeTabSection {
    val offset = route.routeOffsetMeters
    return PhoneHikeTabSection(route.trackId, offset, totalDistanceMeters)
}

/**
 * The GPX to send for the open activity, or null when it is not a Library GPX or its mission day is not in the
 * selected adventure. A first day and its whole GPX start at the same place, so the length tells them apart.
 */
internal fun phoneHikeWatchTarget(
    section: PhoneHikeTabSection,
    routes: List<RouteLibraryRoute>,
    days: List<MissionPlanDay>,
): PhoneHikeWatchTarget? {
    val route = routes.firstOrNull { "gpx/${it.id}" == section.trackId } ?: return null
    val total = route.summary.distanceMeters
    val candidates =
        buildList {
            if (abs(section.offsetMeters) < SAME_START_METERS) add(PhoneHikeWatchTarget(route.id) to total)
            days
                .filter { it.routeId == route.id && !it.isRestDay }
                .filter { abs(it.startDistanceMeters - section.offsetMeters) < SAME_START_METERS }
                .forEach { day ->
                    val length = (day.endDistanceMeters ?: total) - day.startDistanceMeters
                    add(PhoneHikeWatchTarget(route.id, day) to length)
                }
        }
    return candidates.minByOrNull { (_, length) -> abs(length - section.distanceMeters) }?.first
}

/** The header's Send to Watch icon; with the watch turned off, the Send to Watch screen is not reachable either. */
internal fun phoneHikeSendToWatchState(
    watchEnabled: Boolean,
    target: PhoneHikeWatchTarget?,
    preparing: Boolean,
): PhoneHikeSendToWatchState =
    when {
        !watchEnabled || target == null -> PhoneHikeSendToWatchState.HIDDEN
        preparing -> PhoneHikeSendToWatchState.PREPARING
        else -> PhoneHikeSendToWatchState.READY
    }

private const val SAME_START_METERS = 1.0
