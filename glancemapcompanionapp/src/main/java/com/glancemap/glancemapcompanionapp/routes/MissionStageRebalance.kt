package com.glancemap.glancemapcompanionapp.routes

import com.glancemap.trailcore.profile.TrailRouteProfile
import kotlin.math.roundToLong

/**
 * Stops that split the GPX between [startMeters] and [endMeters] into [count] days of equal estimated walking
 * time, snapped to 50 m. Falls back to equal distance when the profile has no time estimate.
 */
internal fun TrailRouteProfile.evenTimeStops(
    startMeters: Double,
    endMeters: Double,
    count: Int,
): List<Double> {
    require(count >= 1 && endMeters > startMeters) { "A rebalanced section needs some GPX distance." }
    val startSeconds = secondsAt(startMeters)
    val endSeconds = secondsAt(endMeters)
    val stops =
        (1 until count).map { stage ->
            val raw =
                if (endSeconds > startSeconds) {
                    metersAt(startSeconds + (endSeconds - startSeconds) * stage / count)
                } else {
                    startMeters + (endMeters - startMeters) * stage / count
                }
            (raw / REBALANCE_SNAP_METERS).roundToLong() * REBALANCE_SNAP_METERS
        }
    val boundaries = listOf(startMeters) + stops + endMeters
    // Snapping must never empty a day; a very short section keeps its exact, unsnapped split.
    return if (boundaries.zipWithNext().all { (from, to) -> to > from }) {
        stops
    } else {
        (1 until count).map { stage -> startMeters + (endMeters - startMeters) * stage / count }
    }
}

/**
 * Spreads the stages that are not done yet evenly again, per set of linked stages. Done days keep their real
 * finish and a booked night stays where it is, so only the days between those fixed points change. A moved
 * night with a planned stay is flagged for review.
 */
internal fun List<MissionPlanDay>.rebalancedRemainingStages(
    adventureId: String,
    profileFor: (routeId: String) -> TrailRouteProfile?,
): List<MissionPlanDay> {
    val moved = mutableMapOf<String, MissionPlanDay>()
    filter { it.adventureId == adventureId && it.stageGroupId != null && !it.isRestDay }
        .groupBy { it.stageGroupId }
        .values
        .forEach { group ->
            val remaining = group.sortedBy { it.dayNumber }.filterNot(MissionPlanDay::completed)
            val profile = remaining.firstOrNull()?.routeId?.let(profileFor) ?: return@forEach
            remaining.runsBetweenFixedNights().filter { it.size >= 2 }.forEach { run ->
                val start = run.first().startDistanceMeters
                val end = requireNotNull(run.last().endDistanceMeters)
                val boundaries = listOf(start) + profile.evenTimeStops(start, end, run.size) + end
                run.forEachIndexed { index, day ->
                    val newEnd = boundaries[index + 1]
                    moved[day.id] =
                        day.copy(
                            startDistanceMeters = boundaries[index],
                            endDistanceMeters = newEnd,
                            stopReviewRequired =
                                day.stopReviewRequired || (day.endDistanceMeters != newEnd && day.hasPlannedStay()),
                        )
                }
            }
        }
    return map { moved[it.id] ?: it }
}

/** True when rebalancing would have something to spread: a done day, then at least two free linked stages. */
internal fun List<MissionPlanDay>.canRebalanceRemainingStages(): Boolean =
    any { it.completed && !it.isRestDay } &&
        filter { it.stageGroupId != null && !it.completed }
            .groupBy { it.stageGroupId }
            .values
            .any { group -> group.sortedBy { it.dayNumber }.runsBetweenFixedNights().any { it.size >= 2 } }

/**
 * Splits ordered stages after each booked night, whose position is a fixed point, and wherever the stages stop
 * being contiguous (a done day ticked out of order sits between them).
 */
private fun List<MissionPlanDay>.runsBetweenFixedNights(): List<List<MissionPlanDay>> {
    val runs = mutableListOf<MutableList<MissionPlanDay>>(mutableListOf())
    forEach { day ->
        val previous = runs.last().lastOrNull()
        val contiguous = previous == null || previous.endDistanceMeters == day.startDistanceMeters
        if (!contiguous) runs += mutableListOf<MissionPlanDay>()
        runs.last() += day
        if (day.booking == MissionBooking.BOOKED) runs += mutableListOf<MissionPlanDay>()
    }
    return runs.filter { it.isNotEmpty() }
}

private fun TrailRouteProfile.secondsAt(distanceMeters: Double): Double =
    interpolate(cumulativeDistanceMeters, cumulativeEstimatedDurationSeconds, distanceMeters)

private fun TrailRouteProfile.metersAt(seconds: Double): Double =
    interpolate(cumulativeEstimatedDurationSeconds, cumulativeDistanceMeters, seconds)

/** Linear interpolation of [values] at [target] on the non-decreasing [axis]. */
private fun interpolate(
    axis: List<Double>,
    values: List<Double>,
    target: Double,
): Double {
    if (axis.isEmpty()) return 0.0
    val after = axis.indexOfFirst { it >= target }
    return when {
        after < 0 -> values.last()
        after == 0 -> values.first()
        else -> {
            val span = axis[after] - axis[after - 1]
            val fraction = if (span <= 0.0) 0.0 else (target - axis[after - 1]) / span
            values[after - 1] + fraction * (values[after] - values[after - 1])
        }
    }
}

private const val REBALANCE_SNAP_METERS = 50.0
