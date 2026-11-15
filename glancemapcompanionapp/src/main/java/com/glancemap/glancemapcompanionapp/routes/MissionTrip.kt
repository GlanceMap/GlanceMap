package com.glancemap.glancemapcompanionapp.routes

import com.glancemap.glancemapcompanionapp.map.PhoneMapCoordinate
import com.glancemap.glancemapcompanionapp.map.PhoneMapGpxOverlay
import com.glancemap.glancemapcompanionapp.map.PhoneMapGpxSettings
import com.glancemap.glancemapcompanionapp.map.PhoneMapPointSelectionMarker
import com.glancemap.glancemapcompanionapp.map.PhoneMapPointSelectionMarkerKind
import com.glancemap.glancemapcompanionapp.map.PhoneMapRouteSegment
import com.glancemap.trailcore.geo.GeoPoint
import kotlin.math.roundToInt

/** One day of the adventure as the Mission tab draws it: a hiking stage has a colour and a map section. */
internal data class MissionTripStage(
    val day: MissionPlanDay,
    val ui: MissionPlanDayUi?,
    val colorArgb: Int,
)

/** Everything the map draws for the Mission tab: one coloured overlay per hiking day and its night stops. */
internal data class MissionTripMapLayer(
    val overlays: List<PhoneMapGpxOverlay> = emptyList(),
    val markers: List<PhoneMapPointSelectionMarker> = emptyList(),
    /** Where to move the camera, and a token that changes when the user picks another day. */
    val focus: PhoneMapCoordinate? = null,
    val focusKey: String? = null,
)

/** One hiking day placed on the trip's shared distance axis. */
internal data class MissionTripProfileStage(
    val dayId: String,
    val colorArgb: Int,
    val startMeters: Double,
    val endMeters: Double,
    /** Trip distance to elevation; elevation is null where the GPX has none. */
    val points: List<Pair<Double, Double?>>,
    /** A day ticked as done is drawn faded. */
    val completed: Boolean = false,
)

/** What the Mission tab can do; the host owns navigation, the stage planner and the hike tabs. */
internal data class MissionTripActions(
    val onSelectDay: (String) -> Unit,
    val onShowNights: (Boolean) -> Unit,
    val onOpenDay: (MissionPlanDayUi) -> Unit,
    val onMoveNights: () -> Unit,
    /** Saves a day's new GPX finish; the next linked day's start follows it. */
    val onMoveNight: (dayId: String, gpxEndMeters: Double) -> Unit,
    /** Ticks a day as done; a non-null arrival is where the hiker really stopped on the day's GPX. */
    val onCompleteDay: (dayId: String, arrivalMeters: Double?) -> Unit,
    val onReopenDay: (dayId: String) -> Unit,
    val onRebalance: () -> Unit,
    val onOpenRecap: () -> Unit,
    val onUseAdventure: () -> Unit,
)

/** Hiking days cycle through the stage colours in order; days off keep a neutral colour and no section. */
internal fun MissionPlanUiState.tripStages(): List<MissionTripStage> {
    var hikeIndex = 0
    return planDays.map { day ->
        val ui = days.firstOrNull { it.day.id == day.id }
        val color =
            if (day.isRestDay) {
                MISSION_REST_COLOR_ARGB
            } else {
                MISSION_STAGE_COLORS_ARGB[hikeIndex++ % MISSION_STAGE_COLORS_ARGB.size]
            }
        MissionTripStage(day, ui, color)
    }
}

internal fun List<MissionTripStage>.tripMapLayer(
    selectedDayId: String?,
    showNights: Boolean,
): MissionTripMapLayer {
    val hikes = filter { it.ui != null && it.ui.mapPoints.size >= 2 }
    val overlays =
        hikes.map { stage ->
            val selected = stage.day.id == selectedDayId
            PhoneMapGpxOverlay(
                id = "mission/${stage.day.id}",
                displayName = stage.day.name ?: requireNotNull(stage.ui).route.displayName,
                segments = listOf(PhoneMapRouteSegment(requireNotNull(stage.ui).mapPoints)),
                settings =
                    PhoneMapGpxSettings(
                        trackColorArgb = stage.colorArgb,
                        trackWidth = if (selected) SELECTED_STAGE_WIDTH else STAGE_WIDTH,
                        trackOpacityPercent =
                            if (stage.day.completed) DONE_STAGE_OPACITY_PERCENT else FULL_OPACITY_PERCENT,
                        directionArrowsEnabled = selected,
                    ).normalized(),
            )
        }
    val markers =
        if (showNights) {
            hikes.map { stage ->
                PhoneMapPointSelectionMarker(
                    PhoneMapPointSelectionMarkerKind.CHECKPOINT,
                    requireNotNull(stage.ui).mapPoints.last().toCoordinate(),
                    label = stage.day.dayNumber.toString(),
                )
            }
        } else {
            emptyList()
        }
    val focusStage = hikes.firstOrNull { it.day.id == selectedDayId } ?: hikes.firstOrNull()
    return MissionTripMapLayer(
        overlays = overlays,
        markers = markers,
        focus = focusStage?.ui?.mapPoints?.let { it[it.size / 2] }?.toCoordinate(),
        focusKey = focusStage?.day?.id,
    )
}

/** The day's part of its GPX for the map, with exact start and end points and a bounded point count. */
internal fun RouteLibraryRouteDetails.missionDayMapPoints(day: MissionPlanDay): List<GeoPoint> {
    val window = missionPlanBriefing(day)
    if (window.distanceMeters <= 0.0 || profile.points.size < 2) return emptyList()
    val distances = profile.cumulativeDistanceMeters
    val inside =
        profile.points.indices
            .filter { distances[it] > window.startDistanceMeters && distances[it] < window.endDistanceMeters }
            .map { profile.points[it].location }
    val all = listOf(locationAt(window.startDistanceMeters)) + inside + locationAt(window.endDistanceMeters)
    val count = minOf(all.size, MAX_SECTION_POINTS)
    val step = all.lastIndex.toDouble() / (count - 1)
    return (0 until count).map { all[(it * step).roundToInt()] }
}

private fun RouteLibraryRouteDetails.locationAt(distanceMeters: Double): GeoPoint {
    val distances = profile.cumulativeDistanceMeters
    val index =
        (0 until profile.points.lastIndex).firstOrNull { distanceMeters <= distances[it + 1] }
            ?: (profile.points.lastIndex - 1)
    val from = profile.points[index].location
    val to = profile.points[index + 1].location
    val span = distances[index + 1] - distances[index]
    val fraction = if (span <= 0.0) 0.0 else ((distanceMeters - distances[index]) / span).coerceIn(0.0, 1.0)
    return GeoPoint(
        latitude = from.latitude + fraction * (to.latitude - from.latitude),
        longitude = from.longitude + fraction * (to.longitude - from.longitude),
    )
}

private fun GeoPoint.toCoordinate() = PhoneMapCoordinate(latitude, longitude)

/** Green, olive, blue, orange: the same order as the stage planner's graphs. */
internal val MISSION_STAGE_COLORS_ARGB =
    listOf(0xFF2E7D5B.toInt(), 0xFF8A7A12.toInt(), 0xFF187AA3.toInt(), 0xFFBC670E.toInt())
internal const val MISSION_REST_COLOR_ARGB = 0xFF8C978F.toInt()
private const val STAGE_WIDTH = 5f
private const val SELECTED_STAGE_WIDTH = 8f
private const val MAX_SECTION_POINTS = 1_500
private const val DONE_STAGE_OPACITY_PERCENT = 45
private const val FULL_OPACITY_PERCENT = 100
