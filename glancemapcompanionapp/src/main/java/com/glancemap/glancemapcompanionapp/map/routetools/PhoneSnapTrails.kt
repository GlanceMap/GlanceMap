package com.glancemap.glancemapcompanionapp.map.routetools

import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.geo.haversineDistanceMeters
import com.glancemap.trailcore.profile.TrailPoint
import kotlin.math.roundToInt

/**
 * Every threshold Snap to trails uses, in one place. `docs/architecture/phone-route-builder.md` ("Snap to trails")
 * explains them; change both together.
 */
internal object PhoneSnapTrailsThresholds {
    /** Without a turn first, the next via-point is at least this far along the recording from the last one. */
    const val VIA_MIN_SPACING_METERS = 150.0

    /** ... and at most this far. */
    const val VIA_MAX_SPACING_METERS = 250.0

    /** On a straight stretch, the via nearest this distance is chosen. */
    const val VIA_TARGET_SPACING_METERS = 200.0

    /** A change of direction at least this sharp is a turn (a switchback is near 180°) and always gets a via. */
    const val TURN_ANGLE_DEGREES = 60.0

    /** Between 150 and 250 m, a bend at least this sharp is preferred to the target distance. */
    const val BEND_ANGLE_DEGREES = 15.0

    /** The direction before and after a point is measured over this distance, so GPS jitter is not a turn. */
    const val TURN_PROBE_METERS = 25.0

    /** A turn via is never closer than this to the previous via or to the end. */
    const val TURN_MIN_SPACING_METERS = 30.0

    /** A routed leg is used only if no part of it is farther than this from the recorded leg, and back. */
    const val MAX_DEVIATION_METERS = 35.0

    /** A routed leg is used only if it is at most this many times as long as the recorded leg... */
    const val MAX_LENGTH_RATIO = 1.3

    /** ... plus this, so a short leg between two close turns is not refused for a few metres. */
    const val LENGTH_SLACK_METERS = 15.0

    /** Lines are compared at points this far apart, so a long straight piece is checked along its length. */
    const val COMPARE_STEP_METERS = 10.0

    /** Consecutive points of the result closer than this are one point. */
    const val DUPLICATE_POINT_METERS = 0.5
}

/** Why a leg of the result is routed or kept as recorded. */
internal enum class PhoneSnapLegOutcome {
    /** The routed leg follows the recording: it is used. */
    SNAPPED,

    /** Part of the routed leg leaves the recorded corridor, or the recording leaves the routed path. */
    TOO_FAR,

    /** The routed leg is much longer than what was walked: a detour around an off-trail piece. */
    TOO_LONG,

    /** BRouter found no route for the leg. */
    NOT_ROUTED,
}

/** One leg between two via-points: the recorded points, and BRouter's route between their ends, or null. */
internal data class PhoneSnapLeg(
    val recorded: List<TrailPoint>,
    val routed: List<TrailPoint>?,
)

/** The snapped route and how much of it follows trails. */
internal data class PhoneSnapResult(
    val points: List<TrailPoint>,
    val outcomes: List<PhoneSnapLegOutcome>,
    val snappedMeters: Double,
    val keptMeters: Double,
) {
    /** The share on trails, 0 to 100; never 100 while anything is kept as recorded, nor 0 once anything snapped. */
    val snappedPercent: Int
        get() {
            val total = snappedMeters + keptMeters
            if (total <= 0.0) return 0
            val percent = (snappedMeters / total * PERCENT).roundToInt()
            return when {
                keptMeters > 0.0 && percent >= PERCENT -> PERCENT - 1
                snappedMeters > 0.0 && percent <= 0 -> 1
                else -> percent
            }
        }

    fun count(outcome: PhoneSnapLegOutcome): Int = outcomes.count { it == outcome }
}

/**
 * Whether [routed] may stand in for [recorded]: within [PhoneSnapTrailsThresholds.MAX_DEVIATION_METERS] of it both
 * ways, and not longer than [PhoneSnapTrailsThresholds.MAX_LENGTH_RATIO] times it plus the slack.
 */
internal fun phoneSnapLegOutcome(
    recorded: List<GeoPoint>,
    routed: List<GeoPoint>?,
): PhoneSnapLegOutcome {
    val limit = PhoneSnapTrailsThresholds.MAX_DEVIATION_METERS
    return when {
        routed == null || routed.size < 2 || recorded.size < 2 -> PhoneSnapLegOutcome.NOT_ROUTED
        phoneSnapLengthMeters(routed) > phoneSnapAllowedLengthMeters(recorded) -> PhoneSnapLegOutcome.TOO_LONG
        phoneSnapMaxDeviationMeters(routed, recorded) > limit -> PhoneSnapLegOutcome.TOO_FAR
        phoneSnapMaxDeviationMeters(recorded, routed) > limit -> PhoneSnapLegOutcome.TOO_FAR
        else -> PhoneSnapLegOutcome.SNAPPED
    }
}

/**
 * Joins the legs in order: each routed leg that passes [phoneSnapLegOutcome], otherwise the recorded points, so the
 * result never takes another way than the one walked. Routed points keep BRouter's elevation; one without takes
 * the nearest recorded point's. Times, turn hints and segment breaks are dropped, and repeated points removed.
 */
internal fun phoneSnapResult(legs: List<PhoneSnapLeg>): PhoneSnapResult {
    val points = mutableListOf<TrailPoint>()
    val outcomes = mutableListOf<PhoneSnapLegOutcome>()
    var snapped = 0.0
    var kept = 0.0
    legs.forEach { leg ->
        val outcome = phoneSnapLegOutcome(leg.recorded.map { it.location }, leg.routed?.map { it.location })
        outcomes += outcome
        val chosen =
            if (outcome == PhoneSnapLegOutcome.SNAPPED) {
                checkNotNull(leg.routed).withElevationFrom(leg.recorded)
            } else {
                leg.recorded
            }
        val length = phoneSnapLengthMeters(chosen.map { it.location })
        if (outcome == PhoneSnapLegOutcome.SNAPPED) snapped += length else kept += length
        chosen.forEach { point -> points.appendDistinct(point) }
    }
    return PhoneSnapResult(points, outcomes, snapped, kept)
}

private fun phoneSnapAllowedLengthMeters(recorded: List<GeoPoint>): Double =
    phoneSnapLengthMeters(recorded) * PhoneSnapTrailsThresholds.MAX_LENGTH_RATIO +
        PhoneSnapTrailsThresholds.LENGTH_SLACK_METERS

/** "<name> (snapped)" from the [template], without a trailing ".gpx". */
internal fun phoneSnappedRouteTitle(
    originalName: String,
    template: String,
): String {
    val name = originalName.trim().let { if (it.endsWith(".gpx", ignoreCase = true)) it.dropLast(4).trim() else it }
    return template.format(name)
}

private fun List<TrailPoint>.withElevationFrom(recorded: List<TrailPoint>): List<TrailPoint> {
    val withElevation = recorded.filter { it.elevationMeters != null }
    return map { point ->
        if (point.elevationMeters != null || withElevation.isEmpty()) {
            point
        } else {
            val nearest = nearestPhoneSnapPoint(point.location, withElevation) { it.location }
            point.copy(elevationMeters = nearest?.elevationMeters)
        }
    }
}

private fun MutableList<TrailPoint>.appendDistinct(point: TrailPoint) {
    val previous = lastOrNull()
    if (previous != null &&
        haversineDistanceMeters(previous.location, point.location) < PhoneSnapTrailsThresholds.DUPLICATE_POINT_METERS
    ) {
        return
    }
    add(TrailPoint(location = point.location, elevationMeters = point.elevationMeters))
}

private const val PERCENT = 100
