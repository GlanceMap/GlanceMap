package com.glancemap.glancemapcompanionapp.hike

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.gestures.drag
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
 * Tap or slide sideways to move the cursor. When [shift] is set, press and hold, then slide to move the
 * planned start instead; vertical drags are left to the scrolling panel.
 */
internal fun Modifier.phoneHikeTimelineGestures(
    totalSeconds: Double,
    shift: () -> PhoneHikeStartShift?,
    onShiftStarted: () -> Unit,
    onInspect: (Double) -> Unit,
): Modifier =
    pointerInput(totalSeconds) {
        val inset = PHONE_HIKE_GRAPH_INSET_DP * density
        val width = { (size.width - 2 * inset).coerceAtLeast(1f) }
        val toSeconds = { x: Float -> ((x - inset) / width()).coerceIn(0f, 1f) * totalSeconds }
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val startShift = shift()
            if (startShift != null) {
                val held = awaitLongPressOrCancellation(down.id)
                if (held != null) {
                    onShiftStarted()
                    val completed =
                        drag(held.id) { change ->
                            change.consume()
                            startShift.onMove((change.position.x - held.position.x) / width() * totalSeconds)
                        }
                    startShift.onEnd(completed)
                    return@awaitEachGesture
                }
                val pointer = currentEvent.changes.firstOrNull { it.id == down.id }
                if (pointer == null || !pointer.pressed) {
                    if (pointer?.isConsumed != true) onInspect(toSeconds(down.position.x))
                    return@awaitEachGesture
                }
            }
            val slop = awaitHorizontalTouchSlopOrCancellation(down.id) { change, _ -> change.consume() }
            if (slop != null) {
                onInspect(toSeconds(slop.position.x))
                horizontalDrag(slop.id) { change ->
                    change.consume()
                    onInspect(toSeconds(change.position.x))
                }
            } else if (currentEvent.changes.none { it.pressed || it.isConsumed }) {
                onInspect(toSeconds(down.position.x))
            }
        }
    }
