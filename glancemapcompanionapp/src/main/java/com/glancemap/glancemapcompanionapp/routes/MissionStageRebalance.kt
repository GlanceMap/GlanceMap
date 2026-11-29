package com.glancemap.glancemapcompanionapp.routes

import com.glancemap.trailcore.profile.TrailRouteProfile
import kotlin.math.roundToLong

internal fun TrailRouteProfile.stageSplitProgress(split: MissionStageSplit): List<Double> =
    when (split) {
        MissionStageSplit.WALKING_TIME -> cumulativeEstimatedDurationSeconds
        MissionStageSplit.DISTANCE -> cumulativeDistanceMeters
        MissionStageSplit.ELEVATION_GAIN -> cumulativeAscentMeters
    }

/**
 * Stops that split this section of GPX by [split], snapped to 50 m. Uses distance when the selected
 * metric does not increase within the section.
 */
internal fun TrailRouteProfile.evenStageStops(
    startMeters: Double,
    endMeters: Double,
    count: Int,
    split: MissionStageSplit = MissionStageSplit.WALKING_TIME,
): List<Double> {
    require(count >= 1 && endMeters > startMeters) { "A rebalanced section needs some GPX distance." }
    val progress = stageSplitProgress(split)
    val distances = cumulativeDistanceMeters
    val startProgress = interpolate(distances, progress, startMeters)
    val endProgress = interpolate(distances, progress, endMeters)
    val rawStops =
        (1 until count).map { stage ->
            if (endProgress > startProgress) {
                val target = startProgress + (endProgress - startProgress) * stage / count
                interpolate(progress, distances, target)
            } else {
                startMeters + (endMeters - startMeters) * stage / count
            }
        }
    val snapped = rawStops.map { (it / REBALANCE_SNAP_METERS).roundToLong() * REBALANCE_SNAP_METERS }

    fun List<Double>.leavesNonemptyStages(): Boolean {
        val boundaries = listOf(startMeters) + this + endMeters
        return boundaries.zipWithNext().all { (from, to) -> to > from }
    }

    return when {
        snapped.leavesNonemptyStages() -> snapped
        split == MissionStageSplit.ELEVATION_GAIN && rawStops.leavesNonemptyStages() -> rawStops
        else -> (1 until count).map { stage -> startMeters + (endMeters - startMeters) * stage / count }
    }
}

/**
 * Spreads the stages that are not done yet evenly again, per set of linked stages. Done days keep their real
 * finish and a booked night stays where it is, so only the days between those fixed points change. A moved
 * night with a planned stay is flagged for review.
 */
internal fun List<MissionPlanDay>.rebalancedRemainingStages(
    adventureId: String,
    split: MissionStageSplit = MissionStageSplit.WALKING_TIME,
    profileFor: (routeId: String) -> TrailRouteProfile?,
): List<MissionPlanDay> {
    val moved = mutableMapOf<String, MissionPlanDay>()
    val adventureDays = filter { it.adventureId == adventureId }
    val bookedRestStops = adventureDays.bookedRestStops()
    adventureDays
        .filter { it.stageGroupId != null && !it.isRestDay }
        .groupBy { it.stageGroupId }
        .values
        .forEach { group ->
            val remaining = group.sortedBy { it.dayNumber }.filterNot(MissionPlanDay::completed)
            val profile = remaining.firstOrNull()?.routeId?.let(profileFor) ?: return@forEach
            remaining.runsBetweenFixedNights(bookedRestStops).filter { it.size >= 2 }.forEach { run ->
                val start = run.first().startDistanceMeters
                val end = requireNotNull(run.last().endDistanceMeters)
                val boundaries = listOf(start) + profile.evenStageStops(start, end, run.size, split) + end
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

/** True when at least two linked stages can be spread between the same fixed stops. */
internal fun List<MissionPlanDay>.canRebalanceRemainingStages(): Boolean {
    val bookedRestStops = bookedRestStops()
    return filter { it.stageGroupId != null && !it.completed && !it.isRestDay }
        .groupBy { it.stageGroupId }
        .values
        .any { group -> group.sortedBy { it.dayNumber }.runsBetweenFixedNights(bookedRestStops).any { it.size >= 2 } }
}

private fun List<MissionPlanDay>.bookedRestStops(): Set<String> =
    buildSet {
        val previousHikeIds = mutableMapOf<String?, String>()
        for (day in sortedBy(MissionPlanDay::dayNumber)) {
            if (!day.isRestDay) {
                previousHikeIds[day.adventureId] = day.id
            } else if (day.booking == MissionBooking.BOOKED) {
                previousHikeIds[day.adventureId]?.let { add(it) }
            }
        }
    }

/**
 * Splits ordered stages after each booked night, whose position is a fixed point, and wherever the stages stop
 * being contiguous (a done day ticked out of order sits between them).
 */
private fun List<MissionPlanDay>.runsBetweenFixedNights(bookedRestStops: Set<String>): List<List<MissionPlanDay>> {
    val runs = mutableListOf<MutableList<MissionPlanDay>>(mutableListOf())
    forEach { day ->
        val previous = runs.last().lastOrNull()
        val contiguous = previous == null || previous.endDistanceMeters == day.startDistanceMeters
        if (!contiguous) runs += mutableListOf<MissionPlanDay>()
        runs.last() += day
        if (day.booking == MissionBooking.BOOKED || day.id in bookedRestStops) runs += mutableListOf<MissionPlanDay>()
    }
    return runs.filter { it.isNotEmpty() }
}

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
