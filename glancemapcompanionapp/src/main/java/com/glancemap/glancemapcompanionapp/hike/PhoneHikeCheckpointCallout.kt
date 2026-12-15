package com.glancemap.glancemapcompanionapp.hike

import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.geo.haversineDistanceMeters

internal enum class PhoneHikeCheckpointCalloutState {
    /** You are on the route before the checkpoint: live distance, climb, time and ETA. */
    AHEAD,

    /** You are on the route past the checkpoint. */
    PASSED,

    /** Your position is not on the route: only the plan's own values are known. */
    OFF_ROUTE,
}

/**
 * What the map callout says about one checkpoint, measured along the GPX from where you are.
 * [seconds] is the walking time to it for [PhoneHikeCheckpointCalloutState.AHEAD] and the
 * planned time from the start for [PhoneHikeCheckpointCalloutState.OFF_ROUTE].
 */
internal data class PhoneHikeCheckpointCallout(
    val checkpointId: String,
    val name: String,
    val number: Int,
    val coordinate: GeoPoint,
    val elevationMeters: Double?,
    val state: PhoneHikeCheckpointCalloutState,
    val distanceMeters: Double = 0.0,
    val ascentMeters: Double? = null,
    val descentMeters: Double? = null,
    val seconds: Double? = null,
    val includedStopMinutes: Int = 0,
)

/**
 * Builds the callout for [checkpointId], or null when the plan no longer has it. [current] is your
 * position on the route, null when you are off it (the hike screen only sets it while on the GPX).
 */
internal fun PhoneHikeRouteModel.checkpointCallout(
    plan: PhoneHikePlan,
    checkpointId: String,
    current: PhoneHikePosition?,
): PhoneHikeCheckpointCallout? {
    val ordered = orderedCheckpoints(plan)
    val index = ordered.indexOfFirst { (checkpoint, _) -> checkpoint.id == checkpointId }
    if (index < 0) return null
    val (checkpoint, position) = ordered[index]
    val base =
        PhoneHikeCheckpointCallout(
            checkpointId = checkpoint.id,
            name = checkpoint.name,
            number = index + 1,
            coordinate = position.coordinate,
            elevationMeters = position.elevationMeters,
            state = PhoneHikeCheckpointCalloutState.OFF_ROUTE,
        )
    return when {
        current == null -> base.copy(seconds = plannedSecondsAt(position, ordered))
        position.distanceMeters < current.distanceMeters - PASSED_TOLERANCE_METERS ->
            base.copy(
                state = PhoneHikeCheckpointCalloutState.PASSED,
                distanceMeters = current.distanceMeters - position.distanceMeters,
            )
        else ->
            base.copy(
                state = PhoneHikeCheckpointCalloutState.AHEAD,
                distanceMeters = (position.distanceMeters - current.distanceMeters).coerceAtLeast(0.0),
                ascentMeters = difference(position.ascentMeters, current.ascentMeters),
                descentMeters = difference(position.descentMeters, current.descentMeters),
                seconds =
                    (plannedSecondsAt(position, ordered) - plannedSecondsAt(current, ordered)).coerceAtLeast(0.0),
                includedStopMinutes =
                    ordered
                        .filter { (_, stop) ->
                            stop.distanceMeters >= current.distanceMeters - STOP_EDGE_METERS &&
                                stop.distanceMeters < position.distanceMeters - STOP_EDGE_METERS
                        }.sumOf { (stop, _) -> stop.stopMinutes },
            )
    }
}

/** The checkpoint whose flag is nearest [tap] within [toleranceMeters], if any. */
internal fun PhoneHikeRouteModel.checkpointNear(
    plan: PhoneHikePlan,
    tap: GeoPoint,
    toleranceMeters: Double,
): String? =
    orderedCheckpoints(plan)
        .map { (checkpoint, position) -> checkpoint.id to haversineDistanceMeters(tap, position.coordinate) }
        .filter { (_, distance) -> distance <= toleranceMeters }
        .minByOrNull { (_, distance) -> distance }
        ?.first

private fun difference(
    ahead: Double?,
    here: Double?,
): Double? = if (ahead != null && here != null) (ahead - here).coerceAtLeast(0.0) else null

/** A checkpoint you are standing on is still ahead until you have clearly moved past it. */
private const val PASSED_TOLERANCE_METERS = 10.0

/** Matches the stop rule in [PhoneHikeRouteModel.plannedSecondsAt]. */
private const val STOP_EDGE_METERS = 0.01
