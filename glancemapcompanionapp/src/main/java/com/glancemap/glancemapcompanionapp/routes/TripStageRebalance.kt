package com.glancemap.glancemapcompanionapp.routes

import com.glancemap.trailcore.profile.TrailRouteProfile
import java.util.UUID
import kotlin.math.roundToLong

internal fun TrailRouteProfile.stageSplitProgress(split: TripStageSplit): List<Double> =
    when (split) {
        TripStageSplit.WALKING_TIME -> cumulativeEstimatedDurationSeconds
        TripStageSplit.DISTANCE -> cumulativeDistanceMeters
        TripStageSplit.ELEVATION_GAIN -> cumulativeAscentMeters
    }

/**
 * Stops that split this section of GPX by [split], snapped to 50 m. Uses distance when the selected
 * metric does not increase within the section.
 */
internal fun TrailRouteProfile.evenStageStops(
    startMeters: Double,
    endMeters: Double,
    count: Int,
    split: TripStageSplit = TripStageSplit.WALKING_TIME,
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
        split == TripStageSplit.ELEVATION_GAIN && rawStops.leavesNonemptyStages() -> rawStops
        else -> (1 until count).map { stage -> startMeters + (endMeters - startMeters) * stage / count }
    }
}

/**
 * Spreads the stages that are not done yet evenly again, per set of linked stages. A hiking day without a GPX
 * beside them joins in. Done days keep their real finish and a booked night stays where it is, so only the days
 * between those fixed points change. A moved night with a planned stay is flagged for review.
 */
internal fun List<TripPlanDay>.rebalancedRemainingStages(
    tripId: String,
    split: TripStageSplit = TripStageSplit.WALKING_TIME,
    profileFor: (routeId: String) -> TrailRouteProfile?,
): List<TripPlanDay> {
    val moved = mutableMapOf<String, TripPlanDay>()
    val newGroupId = UUID.randomUUID().toString()
    val runs = filter { it.tripId == tripId }.rebalanceRuns { profileFor(it)?.totalDistanceMeters }.runs
    runs.forEach { run ->
        val profile = run.first().routeId?.let(profileFor) ?: return@forEach
        val start = run.first().start
        val end = requireNotNull(run.last().end)
        val boundaries = listOf(start) + profile.evenStageStops(start, end, run.size, split) + end
        run.forEachIndexed { index, stage ->
            val day = stage.day
            val newEnd = boundaries[index + 1]
            moved[day.id] =
                day.copy(
                    routeId = stage.routeId,
                    startDistanceMeters = boundaries[index],
                    endDistanceMeters = newEnd,
                    stageGroupId = if (stage.groupId == TRIP_SINGLE_STAGE_GROUP) newGroupId else stage.groupId,
                    stopReviewRequired =
                        day.stopReviewRequired || (stage.end != newEnd && day.hasPlannedStay()),
                )
        }
    }
    return map { moved[it.id] ?: it }
}

/** True when at least two stages can be spread between the same fixed stops. */
internal fun List<TripPlanDay>.canRebalanceRemainingStages(): Boolean = rebalanceRuns().runs.isNotEmpty()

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
