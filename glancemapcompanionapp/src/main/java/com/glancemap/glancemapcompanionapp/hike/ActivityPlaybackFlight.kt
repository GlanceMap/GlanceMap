package com.glancemap.glancemapcompanionapp.hike

import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.geo.haversineDistanceMeters
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot

private const val METERS_PER_DEGREE = 111_320.0

/** How many seconds of flight the camera stands back, so the ground does not rush past on a long route. */
private const val RANGE_FLIGHT_SECONDS = 6.0
private const val MINIMUM_RANGE_METERS = 1_500.0
private const val MAXIMUM_RANGE_METERS = 20_000.0

/** The look-ahead spans several legs of a switchback, so their average direction is the climb's. */
private const val LOOK_AHEAD_FLIGHT_SECONDS = 3.0
private const val MINIMUM_LOOK_AHEAD_METERS = 500.0
private const val MAXIMUM_LOOK_AHEAD_METERS = 10_000.0
private const val LOOK_AHEAD_SAMPLES = 12

/** An average place this close, as a share of the look-ahead, has no clear direction: the track doubles back. */
private const val UNCLEAR_DIRECTION_FRACTION = 0.08

private const val HEADING_SMOOTHING_SECONDS = 1.0
private const val MAXIMUM_TURN_DEGREES_PER_SECOND = 45.0
private const val GLIDE_SECONDS = 0.35
private const val RANGE_SMOOTHING_SECONDS = 0.6

/** A frame this late counts as this long, so a stall does not make the camera lurch. */
private const val MAXIMUM_FRAME_SECONDS = 0.1

/** A marker moving further than this between frames jumped: a seek, or the end of a gap. */
private const val JUMP_METERS = 100.0
private const val JUMP_SPEED_FACTOR = 4.0

/** A jump longer than this would be a blur; the camera cuts to the new place instead. */
private const val LONGEST_GLIDE_METERS = 50_000.0
private const val GLIDE_DONE_METERS = 1.0
private const val RANGE_DONE_FRACTION = 0.005
private const val HEADING_DONE_DEGREES = 0.2

/** How the camera flies one route at one flyover length. */
internal data class ActivityPlaybackFlight(
    val speedMetersPerSecond: Double,
    val rangeMeters: Double,
    val lookAheadMeters: Double,
)

internal fun activityPlaybackFlight(
    totalDistanceMeters: Double,
    lengthSeconds: Int,
): ActivityPlaybackFlight {
    val speed = totalDistanceMeters / lengthSeconds
    return ActivityPlaybackFlight(
        speedMetersPerSecond = speed,
        rangeMeters = (speed * RANGE_FLIGHT_SECONDS).coerceIn(MINIMUM_RANGE_METERS, MAXIMUM_RANGE_METERS),
        lookAheadMeters =
            (speed * LOOK_AHEAD_FLIGHT_SECONDS)
                .coerceIn(MINIMUM_LOOK_AHEAD_METERS, MAXIMUM_LOOK_AHEAD_METERS)
                .coerceAtMost(totalDistanceMeters / 2.0),
    )
}

/**
 * The direction from here to the average place of the track ahead. Averaging over several switchback legs gives
 * the way the climb goes, not the way one leg does. Near the end it looks from further back, so the direction
 * stays defined up to the last point. Null where the track doubles back and no direction is clear.
 */
internal fun activityPlaybackHeading(
    timeline: ActivityPlaybackTimeline,
    distanceMeters: Double,
    lookAheadMeters: Double,
): Double? {
    val from = distanceMeters.coerceAtMost(timeline.totalDistanceMeters - lookAheadMeters).coerceAtLeast(0.0)
    val origin = timeline.locationAt(from) ?: return null
    val eastScale = cos(Math.toRadians(origin.latitude))
    var east = 0.0
    var north = 0.0
    for (sample in 1..LOOK_AHEAD_SAMPLES) {
        val ahead = timeline.locationAt(from + lookAheadMeters * sample / LOOK_AHEAD_SAMPLES) ?: origin
        east += shortestDegrees(ahead.longitude - origin.longitude) * eastScale
        north += ahead.latitude - origin.latitude
    }
    val averageMeters = hypot(east, north) / LOOK_AHEAD_SAMPLES * METERS_PER_DEGREE
    val isClear = averageMeters >= lookAheadMeters * UNCLEAR_DIRECTION_FRACTION
    return if (isClear) (Math.toDegrees(atan2(east, north)) + 360.0) % 360.0 else null
}

internal data class ActivityPlaybackPose(
    val center: GeoPoint,
    val headingDegrees: Double,
    val rangeMeters: Double,
    /** False while the camera is still gliding or turning, so it needs more frames after playback stops. */
    val isSettled: Boolean,
)

/**
 * The 3D camera's movement. The centre is the marker itself while it moves along the track; only a jump, such as a
 * seek or the first frame, glides. The heading turns at a limited speed towards the look-ahead direction.
 */
internal class ActivityPlaybackRig(
    private var center: GeoPoint,
    private var heading: Double,
    private var range: Double,
) {
    private var marker: GeoPoint? = null
    private var offsetLatitude = 0.0
    private var offsetLongitude = 0.0

    /** The zoom the user pinched to, which a flyover keeps until its length changes. */
    private var chosenRange: Double? = null
    private var chosenFor: ActivityPlaybackFlight? = null

    fun chooseRange(
        meters: Double,
        flight: ActivityPlaybackFlight,
    ) {
        range = meters
        chosenRange = meters
        chosenFor = flight
    }

    fun update(
        target: GeoPoint,
        wantedHeading: Double?,
        flight: ActivityPlaybackFlight,
        frameSeconds: Double,
    ): ActivityPlaybackPose {
        val seconds = frameSeconds.coerceIn(0.0, MAXIMUM_FRAME_SECONDS)
        glideTo(target, flight.speedMetersPerSecond * seconds * JUMP_SPEED_FACTOR + JUMP_METERS, seconds)
        val wantedRange = chosenRange.takeIf { chosenFor == flight } ?: flight.rangeMeters
        range = activityPlaybackEase(range, wantedRange, seconds, RANGE_SMOOTHING_SECONDS)
        val turn = wantedHeading?.let { shortestDegrees(it - heading) } ?: 0.0
        val eased = turn - activityPlaybackEase(turn, 0.0, seconds, HEADING_SMOOTHING_SECONDS)
        val limit = MAXIMUM_TURN_DEGREES_PER_SECOND * seconds
        heading = (heading + eased.coerceIn(-limit, limit) + 360.0) % 360.0
        val settled =
            offsetLatitude == 0.0 &&
                offsetLongitude == 0.0 &&
                abs(range - wantedRange) <= wantedRange * RANGE_DONE_FRACTION &&
                abs(turn) <= HEADING_DONE_DEGREES
        return ActivityPlaybackPose(center, heading, range, settled)
    }

    private fun glideTo(
        target: GeoPoint,
        longestStepMeters: Double,
        seconds: Double,
    ) {
        val previous = marker
        if (previous == null || haversineDistanceMeters(previous, target) > longestStepMeters) {
            offsetLatitude = center.latitude - target.latitude
            offsetLongitude = shortestDegrees(center.longitude - target.longitude)
        }
        marker = target
        offsetLatitude = activityPlaybackEase(offsetLatitude, 0.0, seconds, GLIDE_SECONDS)
        offsetLongitude = activityPlaybackEase(offsetLongitude, 0.0, seconds, GLIDE_SECONDS)
        val away = hypot(offsetLatitude, offsetLongitude) * METERS_PER_DEGREE
        if (away < GLIDE_DONE_METERS || away > LONGEST_GLIDE_METERS) {
            offsetLatitude = 0.0
            offsetLongitude = 0.0
        }
        center =
            GeoPoint(
                (target.latitude + offsetLatitude).coerceIn(-90.0, 90.0),
                shortestDegrees(target.longitude + offsetLongitude),
            )
    }
}

/** Moves [current] towards [target]; after [smoothingSeconds] about a third of the way is left. */
internal fun activityPlaybackEase(
    current: Double,
    target: Double,
    seconds: Double,
    smoothingSeconds: Double,
): Double = target + (current - target) * exp(-seconds / smoothingSeconds)

private fun shortestDegrees(degrees: Double): Double = ((degrees + 540.0) % 360.0 + 360.0) % 360.0 - 180.0
