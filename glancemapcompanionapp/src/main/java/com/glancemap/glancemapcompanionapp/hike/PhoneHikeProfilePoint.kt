package com.glancemap.glancemapcompanionapp.hike

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import kotlin.math.roundToInt

/** Horizontal padding of the timeline graph, shared by drawing and touch mapping. */
internal const val PHONE_HIKE_GRAPH_INSET_DP = 6f

internal data class PhoneHikeProfilePoint(
    val seconds: Double,
    val elevation: Double?,
    val breakBefore: Boolean,
)

internal fun phoneHikeProfilePoints(
    model: PhoneHikeRouteModel,
    timeline: PhoneHikeTimeline,
): List<PhoneHikeProfilePoint> {
    val route =
        model.graphPoints.mapNotNull { point ->
            model.atDistance(point.distanceMeters)?.let { position ->
                PhoneHikeProfilePoint(timeline.secondsAt(position), point.elevationMeters, point.startsNewSegment)
            }
        }
    return (
        route +
            timeline.stops.flatMap { stop ->
                listOf(
                    PhoneHikeProfilePoint(stop.start, stop.position.elevationMeters, false),
                    PhoneHikeProfilePoint(stop.end, stop.position.elevationMeters, false),
                )
            }
    ).sortedBy(PhoneHikeProfilePoint::seconds)
}

/** Continuous drawable stretches of the profile; missing elevation or a new GPX segment starts a new one. */
internal fun phoneHikeProfileRuns(points: List<PhoneHikeProfilePoint>): List<List<PhoneHikeProfilePoint>> {
    val runs = mutableListOf<MutableList<PhoneHikeProfilePoint>>()
    var previousDrawable = false
    points.forEach { point ->
        val drawable = point.elevation?.isFinite() == true
        if (drawable) {
            if (!previousDrawable || point.breakBefore) runs += mutableListOf<PhoneHikeProfilePoint>()
            runs.last() += point
        }
        previousDrawable = drawable
    }
    return runs
}

internal fun phoneHikeElevationText(
    meters: Double,
    metric: Boolean,
): String = if (metric) "${meters.roundToInt()} m" else "${(meters * 3.28084).roundToInt()} ft"

/**
 * Share of a sideways finger movement the cursor follows while sliding on the graph. At 1:1 a small slip of
 * the finger jumped the cursor (and the map, which keeps it centred) too far; at this ratio the cursor moves
 * a fraction of the finger's travel, so it can be placed precisely.
 */
internal const val PHONE_HIKE_SCRUB_RATIO = 0.4f

/**
 * Where the cursor sits for a finger at [fingerX] after a slide that started at [anchorX]: the cursor starts
 * under the finger, then moves [ratio] of the finger's travel.
 */
internal fun phoneHikeScrubX(
    anchorX: Float,
    fingerX: Float,
    ratio: Float = PHONE_HIKE_SCRUB_RATIO,
): Float = anchorX + (fingerX - anchorX) * ratio

/**
 * Tap to put the cursor there, or slide sideways to move it finely (see [PHONE_HIKE_SCRUB_RATIO]); this never
 * changes the plan. Vertical drags are left to the scrolling panel.
 */
internal fun Modifier.phoneHikeTimelineGestures(
    totalSeconds: Double,
    onInspect: (Double) -> Unit,
): Modifier =
    pointerInput(totalSeconds) {
        val inset = PHONE_HIKE_GRAPH_INSET_DP * density
        val toSeconds = { x: Float ->
            ((x - inset) / (size.width - 2 * inset).coerceAtLeast(1f)).coerceIn(0f, 1f) * totalSeconds
        }
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val slop = awaitHorizontalTouchSlopOrCancellation(down.id) { change, _ -> change.consume() }
            if (slop != null) {
                val anchorX = down.position.x
                onInspect(toSeconds(phoneHikeScrubX(anchorX, slop.position.x)))
                horizontalDrag(slop.id) { change ->
                    change.consume()
                    onInspect(toSeconds(phoneHikeScrubX(anchorX, change.position.x)))
                }
            } else if (currentEvent.changes.none { it.pressed || it.isConsumed }) {
                onInspect(toSeconds(down.position.x))
            }
        }
    }
