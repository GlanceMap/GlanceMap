package com.glancemap.glancemapcompanionapp.routes

import com.glancemap.glancemapcompanionapp.map.gpx.PHONE_MAP_TRIP_OVERLAY_PREFIX
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxOverlay
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxSettings
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapRouteBounds
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapRouteSegment
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPointSelectionMarker
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPointSelectionMarkerKind
import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.geo.haversineDistanceMeters
import com.glancemap.trailcore.profile.TrailWindow
import kotlin.math.roundToInt

/** One day of the trip as the Trip tab draws it: a hiking stage has a colour and a map section. */
internal data class TripOverviewStage(
    val day: TripPlanDay,
    val ui: TripPlanDayUi?,
    val colorArgb: Int,
)

/** Everything the map draws for the Trip tab: one coloured overlay per hiking day and its night stops. */
internal data class TripOverviewMapLayer(
    val overlays: List<PhoneMapGpxOverlay> = emptyList(),
    /** Each hiking day's finish marker (a night, or the trip's finish), keyed by that day's id. */
    val dayMarkers: List<Pair<String, PhoneMapPointSelectionMarker>> = emptyList(),
    /** Where to move the camera, and a token that changes when the user picks another day. */
    val focus: PhoneMapCoordinate? = null,
    val focusKey: String? = null,
    /** The night being dragged on the trip profile; the map keeps it centred, like the Hike cursor. */
    val follow: PhoneMapCoordinate? = null,
    /** Set by Plan on map: the camera fits this box instead of moving to [focus]. */
    val fitBounds: PhoneMapRouteBounds? = null,
    /** An S where the trip starts, and where a day starts away from the previous day's finish. */
    val startMarkers: List<PhoneMapPointSelectionMarker> = emptyList(),
    /** What a tap on a drawn day shows: the trip, the day and its planned section, keyed by the overlay id. */
    val stages: Map<String, TripOverviewMapStage> = emptyMap(),
) {
    val markers: List<PhoneMapPointSelectionMarker> get() = startMarkers + dayMarkers.map { it.second }

    /** The same camera moves with nothing drawn: the trip's GPX and checkpoints are hidden. */
    fun withoutDrawing(): TripOverviewMapLayer =
        copy(
            overlays = emptyList(),
            dayMarkers = emptyList(),
            startMarkers = emptyList(),
            stages = emptyMap(),
        )

    /** The same layer with one night drawn, and followed, where it is being dragged to; the GPX overlays stay. */
    fun withNightAt(preview: TripNightPreview?): TripOverviewMapLayer =
        if (preview == null) {
            this
        } else {
            copy(
                dayMarkers =
                    dayMarkers.map { (dayId, marker) ->
                        dayId to if (dayId == preview.dayId) marker.copy(point = preview.point) else marker
                    },
                follow = preview.point,
            )
        }
}

/** One drawn hiking day as a map tap card shows it: its trip, number, section figures and profile. */
internal data class TripOverviewMapStage(
    val tripName: String?,
    val day: TripPlanDay,
    val route: RouteLibraryRoute,
    /** The day's planned section: distance, ascent, descent and estimated time, as the Trip screen shows. */
    val section: TrailWindow,
    /** Distance from the day's start to elevation; elevation is null where the GPX has none. */
    val profile: List<Pair<Double, Double?>>,
) {
    companion object {
        /** [stage] must have its day's UI, as every drawn hiking day does. */
        fun of(
            stage: TripOverviewStage,
            tripName: String?,
        ): TripOverviewMapStage {
            val ui = requireNotNull(stage.ui)
            return TripOverviewMapStage(
                tripName = tripName,
                day = stage.day,
                route = ui.route,
                section = ui.briefing,
                profile = ui.profile.points.map { it.distanceFromDayStartMeters to it.elevationMeters },
            )
        }
    }
}

/** A night being dragged on the trip profile: the day whose finish moves, and where it would land on the map. */
internal data class TripNightPreview(
    val dayId: String,
    val point: PhoneMapCoordinate,
)

/** One hiking day placed on the trip's shared distance axis. */
internal data class TripOverviewProfileStage(
    val dayId: String,
    val colorArgb: Int,
    val startMeters: Double,
    val endMeters: Double,
    /** Trip distance to elevation; elevation is null where the GPX has none. */
    val points: List<Pair<Double, Double?>>,
    /** A day ticked as done is drawn faded. */
    val completed: Boolean = false,
    /** The plan's day number, shown under the day's stretch of the profile. */
    val dayNumber: Int = 0,
)

/** What the Trip tab can do; the host owns navigation, the stage planner and the hike tabs. */
internal data class TripOverviewActions(
    val onSelectDay: (String) -> Unit,
    val onOpenDay: (TripPlanDayUi) -> Unit,
    /** Saves a day's new GPX finish; the next linked day's start follows it. */
    val onMoveNight: (dayId: String, gpxEndMeters: Double) -> Unit,
    /** Where a night being dragged would land, so the map can move its moon live; null when the drag ends. */
    val onPreviewNight: (TripNightPreview?) -> Unit = {},
    /** Starts ticking a day as done; the host asks where the hiker really stopped. */
    val onMarkDone: (dayId: String) -> Unit,
    val onReopenDay: (dayId: String) -> Unit,
    /** Rebalances the days not done yet with the chosen split, which the trip keeps. */
    val onRebalance: (TripStageSplit) -> Unit,
    /** Removes a day; a linked stage's stretch goes to its neighbours or off the trip. */
    val onRemoveDay: (dayId: String, mode: TripDayRemoval) -> Unit = { _, _ -> },
    /** Back to the Trip Plan tab, where the whole trip is edited. */
    val onOpenPlan: () -> Unit,
    val onUseTrip: () -> Unit,
)

/** Hiking days cycle through the stage colours in order; days off keep a neutral colour and no section. */
internal fun TripPlanUiState.tripStages(): List<TripOverviewStage> {
    var hikeIndex = 0
    return planDays.map { day ->
        val ui = days.firstOrNull { it.day.id == day.id }
        val color =
            if (day.isRestDay) {
                TRIP_REST_COLOR_ARGB
            } else {
                TRIP_STAGE_COLORS_ARGB[hikeIndex++ % TRIP_STAGE_COLORS_ARGB.size]
            }
        TripOverviewStage(day, ui, color)
    }
}

internal fun List<TripOverviewStage>.tripMapLayer(
    selectedDayId: String?,
    tripName: String? = null,
): TripOverviewMapLayer {
    val hikes = filter { it.ui != null && it.ui.mapPoints.size >= 2 }
    val overlays =
        hikes.map { stage ->
            val selected = stage.day.id == selectedDayId
            PhoneMapGpxOverlay(
                id = "$PHONE_MAP_TRIP_OVERLAY_PREFIX${stage.day.id}",
                displayName = stage.day.name ?: requireNotNull(stage.ui).route.displayName,
                segments = listOf(PhoneMapRouteSegment(requireNotNull(stage.ui).mapPoints)),
                settings =
                    PhoneMapGpxSettings(
                        trackColorArgb = stage.colorArgb,
                        trackWidth = if (selected) SELECTED_STAGE_WIDTH else STAGE_WIDTH,
                        trackOpacityPercent =
                            if (stage.day.completed) DONE_STAGE_OPACITY_PERCENT else FULL_OPACITY_PERCENT,
                        // Direction arrows follow the general GPX setting; the map applies it to every stage.
                        directionArrowsEnabled = false,
                    ).normalized(),
            )
        }
    // Every hiking day but the last ends at a numbered night, drawn as the profile's moon in the day's colour.
    val markers =
        hikes.mapIndexed { index, stage ->
            val finish = requireNotNull(stage.ui).mapPoints.last().toCoordinate()
            stage.day.id to
                if (index == hikes.lastIndex) {
                    PhoneMapPointSelectionMarker(PhoneMapPointSelectionMarkerKind.TRACK_END, finish)
                } else {
                    PhoneMapPointSelectionMarker(
                        PhoneMapPointSelectionMarkerKind.NIGHT,
                        finish,
                        label = nightLabel(stage),
                        colorArgb = stage.colorArgb,
                    )
                }
        }
    val focusStage = hikes.firstOrNull { it.day.id == selectedDayId } ?: hikes.firstOrNull()
    return TripOverviewMapLayer(
        overlays = overlays,
        dayMarkers = markers,
        startMarkers = hikes.startMarkers(),
        stages =
            hikes.associate { "$PHONE_MAP_TRIP_OVERLAY_PREFIX${it.day.id}" to TripOverviewMapStage.of(it, tripName) },
        focus =
            focusStage
                ?.ui
                ?.mapPoints
                ?.let { it[it.size / 2] }
                ?.toCoordinate(),
        focusKey = focusStage?.day?.id,
    )
}

/** The day whose night is spent here, or "2–3" when days off right after it add nights at the same place. */
private fun List<TripOverviewStage>.nightLabel(stage: TripOverviewStage): String {
    val first = stage.day.dayNumber
    val last = first + drop(indexOf(stage) + 1).takeWhile { it.day.isRestDay }.size
    return if (last == first) "$first" else "$first–$last"
}

private fun List<TripOverviewStage>.startMarkers(): List<PhoneMapPointSelectionMarker> =
    mapIndexedNotNull { index, stage ->
        val start = requireNotNull(stage.ui).mapPoints.first()
        val previousFinish = getOrNull(index - 1)?.ui?.mapPoints?.last()
        start
            .takeIf { previousFinish == null || haversineDistanceMeters(previousFinish, it) >= GAP_WARNING_METERS }
            ?.let { PhoneMapPointSelectionMarker(PhoneMapPointSelectionMarkerKind.TRACK_START, it.toCoordinate()) }
    }

/**
 * Where a night dragged to [TripNightDrag.targetTripMeters] sits on the map: walked along the map sections
 * of the two linked days it separates. Null when either day has no map section.
 */
internal fun List<TripOverviewStage>.nightPreviewPoint(drag: TripNightDrag): PhoneMapCoordinate? {
    val handle = drag.handle
    val index = indexOfFirst { it.day.id == handle.dayId }
    val day = getOrNull(index)?.ui?.mapPoints.orEmpty()
    // The next day on the trip profile, the one the handle links to.
    val next =
        drop(index + 1)
            .firstOrNull { (it.ui?.profile?.totalDistanceMeters ?: 0.0) > 0.0 }
            ?.ui
            ?.mapPoints
            .orEmpty()
    val span = handle.nextDayEndTripMeters - handle.dayStartTripMeters
    return if (day.size < 2 || next.size < 2 || span <= 0.0) {
        null
    } else {
        val fraction = ((drag.targetTripMeters - handle.dayStartTripMeters) / span).coerceIn(0.0, 1.0)
        (day + next.drop(1)).pointAtFraction(fraction).toCoordinate()
    }
}

private fun List<GeoPoint>.pointAtFraction(fraction: Double): GeoPoint {
    val legs = zipWithNext { from, to -> haversineDistanceMeters(from, to) }
    var remaining = legs.sum() * fraction
    legs.forEachIndexed { index, leg ->
        if (remaining <= leg && leg > 0.0) {
            val from = this[index]
            val to = this[index + 1]
            val t = remaining / leg
            return GeoPoint(
                latitude = from.latitude + t * (to.latitude - from.latitude),
                longitude = from.longitude + t * (to.longitude - from.longitude),
            )
        }
        remaining -= leg
    }
    return last()
}

/** The day's part of its GPX for the map, with exact start and end points and a bounded point count. */
internal fun RouteLibraryRouteDetails.tripDayMapPoints(day: TripPlanDay): List<GeoPoint> {
    val window = tripPlanBriefing(day)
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

internal fun RouteLibraryRouteDetails.tripDayFinish(day: TripPlanDay): GeoPoint? =
    if (profile.points.size < 2 || day.startDistanceMeters >= profile.totalDistanceMeters) {
        null
    } else {
        locationAt(day.endDistanceFor(profile.totalDistanceMeters))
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

/** Green, olive, blue, orange. */
internal val TRIP_STAGE_COLORS_ARGB =
    listOf(0xFF2E7D5B.toInt(), 0xFF8A7A12.toInt(), 0xFF187AA3.toInt(), 0xFFBC670E.toInt())
internal const val TRIP_REST_COLOR_ARGB = 0xFF8C978F.toInt()
private const val STAGE_WIDTH = 5f
private const val SELECTED_STAGE_WIDTH = 8f
private const val MAX_SECTION_POINTS = 1_500
private const val DONE_STAGE_OPACITY_PERCENT = 45
private const val FULL_OPACITY_PERCENT = 100
