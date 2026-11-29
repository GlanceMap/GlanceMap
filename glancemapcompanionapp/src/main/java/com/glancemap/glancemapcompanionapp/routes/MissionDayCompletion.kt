package com.glancemap.glancemapcompanionapp.routes

import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.geo.haversineDistanceMeters
import com.glancemap.trailcore.geo.projectPointOntoRoute
import com.glancemap.trailcore.profile.TrailRouteProfile
import kotlin.math.roundToLong

/**
 * Where a day being ticked as done may really have finished, in metres along its own GPX.
 * With a linked next stage, that stage starts wherever this day ends and absorbs the difference.
 */
internal data class MissionArrivalRange(
    val dayStartMeters: Double,
    val plannedMeters: Double,
    val minMeters: Double,
    val maxMeters: Double,
    val nextDayNumber: Int? = null,
    /** The linked next stage's finish; null when the next day has its own GPX or there is none. */
    val nextDayEndMeters: Double? = null,
) {
    fun snapped(
        meters: Double,
    ): Double = ((meters / ARRIVAL_SNAP_METERS).roundToLong() * ARRIVAL_SNAP_METERS).coerceIn(minMeters, maxMeters)

    fun dayMeters(arrivalMeters: Double): Double = arrivalMeters - dayStartMeters

    fun nextDayMeters(arrivalMeters: Double): Double? = nextDayEndMeters?.minus(arrivalMeters)
}

/** Done versus left for the adventure's hiking days. */
internal data class MissionTripProgress(
    val doneDays: Int,
    val hikingDays: Int,
    val remainingMeters: Double,
)

/**
 * The arrival positions the hiker can pick for [dayId], or null when the day has no GPX or is too short to
 * adjust; the day can still be ticked as done at its planned finish.
 */
internal fun MissionPlanUiState.arrivalRange(dayId: String): MissionArrivalRange? {
    val ui = days.firstOrNull { it.day.id == dayId } ?: return null
    val day = ui.day
    val next = nextHikingDay(day)
    val linkedNext = next?.takeIf { it.isLinkedAfter(day) }
    // The last stage of a linked set must finish at its saved end; only its tick changes.
    val fixedFinish = day.stageGroupId != null && linkedNext == null
    val min = day.startDistanceMeters + MIN_DAY_METERS
    val max =
        when {
            linkedNext != null -> linkedNext.endDistanceMeters?.minus(MIN_DAY_METERS) ?: min
            fixedFinish -> min
            else -> ui.route.summary.distanceMeters
        }
    return MissionArrivalRange(
        dayStartMeters = day.startDistanceMeters,
        plannedMeters = ui.briefing.endDistanceMeters,
        minMeters = min,
        maxMeters = max,
        nextDayNumber = linkedNext?.dayNumber,
        nextDayEndMeters = linkedNext?.endDistanceMeters,
    ).takeIf { max > min && it.plannedMeters in min..max }
}

/** A map point or the hiker's position, placed on the day's GPX. */
internal data class MissionArrivalFix(
    val arrivalMeters: Double,
    /** How far the point was from the GPX; a large value means the hiker left the route. */
    val offRouteMeters: Double,
)

/**
 * The place on the GPX nearest to [point], searched only between the arrivals [range] allows so that a route
 * passing the same spot twice cannot resolve to another day.
 */
internal fun TrailRouteProfile.arrivalNear(
    point: GeoPoint,
    range: MissionArrivalRange,
): MissionArrivalFix? {
    val inside = points.indices.filter { cumulativeDistanceMeters[it] in range.minMeters..range.maxMeters }
    val section =
        inside.firstOrNull()?.let { (it - 1).coerceAtLeast(0)..(inside.last() + 1).coerceAtMost(points.lastIndex) }
    return section
        ?.let { indices ->
            projectPointOntoRoute(
                points = indices.map { points[it].location },
                cumulativeDistancesMeters = indices.map { cumulativeDistanceMeters[it] },
                point = point,
            )
        }?.let { projection ->
            MissionArrivalFix(
                arrivalMeters = projection.distanceFromStartMeters.coerceIn(range.minMeters, range.maxMeters),
                offRouteMeters = projection.distanceToRouteMeters,
            )
        }
}

/** Ticks a day as done, optionally at the position where the hiker really stopped. */
internal fun MissionPlanDay.completedAt(
    arrivalMeters: Double?,
): MissionPlanDayUpdate = toUpdate().copy(endDistanceMeters = arrivalMeters ?: endDistanceMeters, completed = true)

internal fun MissionPlanUiState.tripProgress(): MissionTripProgress {
    val hikes = planDays.filterNot(MissionPlanDay::isRestDay)
    return MissionTripProgress(
        doneDays = hikes.count(MissionPlanDay::completed),
        hikingDays = hikes.size,
        remainingMeters = days.filterNot { it.day.completed || it.day.isRestDay }.sumOf { it.briefing.distanceMeters },
    )
}

/**
 * Days with separate GPX files are not connected: the distance from where [dayId] ends to where the next
 * hiking day starts, when it is big enough to matter. Null for linked stages, which always join.
 */
internal fun MissionPlanUiState.gapToNextDayMeters(dayId: String): Double? {
    val ui = days.firstOrNull { it.day.id == dayId }
    val next = ui?.let { nextHikingDay(it.day)?.takeUnless { next -> next.isLinkedAfter(it.day) } }
    val from = ui?.mapPoints?.lastOrNull()
    val to = days.firstOrNull { it.day.id == next?.id }?.mapPoints?.firstOrNull()
    return if (from == null || to == null) {
        null
    } else {
        haversineDistanceMeters(from, to).takeIf { it >= GAP_WARNING_METERS }
    }
}

private fun MissionPlanUiState.nextHikingDay(
    day: MissionPlanDay,
): MissionPlanDay? =
    planDays
        .filter { !it.isRestDay && it.dayNumber > day.dayNumber }
        .minByOrNull(MissionPlanDay::dayNumber)

private fun MissionPlanDay.isLinkedAfter(previous: MissionPlanDay): Boolean =
    stageGroupId != null &&
        stageGroupId == previous.stageGroupId &&
        previous.endDistanceMeters != null &&
        previous.endDistanceMeters == startDistanceMeters

private const val ARRIVAL_SNAP_METERS = 50.0
private const val MIN_DAY_METERS = 500.0
private const val GAP_WARNING_METERS = 300.0
