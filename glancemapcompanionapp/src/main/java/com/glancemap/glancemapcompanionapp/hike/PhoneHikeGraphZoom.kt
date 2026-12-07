package com.glancemap.glancemapcompanionapp.hike

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import com.glancemap.glancemapcompanionapp.routes.MissionProfileWindow
import com.glancemap.glancemapcompanionapp.routes.MissionProfileZoomButtons
import com.glancemap.glancemapcompanionapp.routes.ProfileEdgeAutoScroll
import com.glancemap.glancemapcompanionapp.routes.detectProfilePinch

/**
 * The Activity graph's zoom and cursor slide, on its time axis in seconds, like the trip profile's zoom. A slide
 * moves the cursor [PHONE_HIKE_SCRUB_RATIO] of the finger's travel; holding the finger near an edge keeps the
 * cursor going that way ([ProfileEdgeAutoScroll]), so it reaches the end without lifting. The view follows the
 * cursor when zoomed in.
 */
@Stable
internal class PhoneHikeGraphZoom(
    private val totalSeconds: Double,
) {
    var window by mutableStateOf(MissionProfileWindow.whole(totalSeconds, MIN_WINDOW_SECONDS))
        private set
    val edge = ProfileEdgeAutoScroll().also { it.onScroll = ::autoScroll }
    var onInspect: (Double) -> Unit = {}
    private var scrubSeconds: Double? = null

    /** Only hikes long enough to zoom show the zoom buttons. */
    val zoomable: Boolean get() = totalSeconds > MIN_ZOOMABLE_SECONDS

    fun secondsAt(fraction: Float): Double = window.metersAt(fraction)

    fun isVisible(seconds: Double): Boolean = seconds in window.startMeters..window.endMeters

    /** The buttons zoom around the cursor when it is on screen, else around the middle of the view. */
    fun zoomBy(
        factor: Double,
        cursorSeconds: Double,
    ) {
        val focus = cursorSeconds.takeIf(::isVisible) ?: (window.startMeters + window.lengthMeters / 2.0)
        window = window.zoomedBy(factor, focus, totalSeconds)
    }

    fun pinch(
        fraction: Float,
        zoom: Double,
    ) {
        window = window.zoomedBy(zoom, window.metersAt(fraction), totalSeconds)
    }

    /** A cursor moved from elsewhere (the map, the stops) slides into view at the current zoom. */
    fun reveal(seconds: Double) {
        if (scrubSeconds == null) window = window.showing(seconds, seconds, totalSeconds)
    }

    /** A slide starts with the cursor under the finger at [fraction] of the plot. */
    fun scrubStart(fraction: Float) {
        scrubTo(secondsAt(fraction))
    }

    /** The finger moved by [fraction] of the plot and now rests at [fingerFraction]. */
    fun scrubBy(
        fraction: Float,
        fingerFraction: Float,
    ) {
        val current = scrubSeconds ?: return
        scrubTo(current + fraction * PHONE_HIKE_SCRUB_RATIO * window.lengthMeters)
        edge.track(fingerFraction)
    }

    fun scrubEnd() {
        scrubSeconds = null
        edge.stop()
    }

    private fun autoScroll(windows: Double) {
        scrubSeconds?.let { scrubTo(it + windows * window.lengthMeters) }
    }

    private fun scrubTo(seconds: Double) {
        val target = seconds.coerceIn(0.0, totalSeconds)
        scrubSeconds = target
        window = window.showing(target, target, totalSeconds)
        onInspect(target)
    }
}

/**
 * Tap to put the cursor there, or slide sideways to move it finely; this never changes the plan. Vertical drags
 * are left to the scrolling panel, and two fingers are left to the pinch.
 */
internal fun Modifier.phoneHikeTimelineGestures(zoom: PhoneHikeGraphZoom): Modifier =
    pointerInput(zoom) {
        detectProfilePinch { centroidX, factor -> zoom.pinch(centroidX / size.width, factor.toDouble()) }
    }.pointerInput(zoom) {
        val inset = PHONE_HIKE_GRAPH_INSET_DP * density
        val plotWidth = { (size.width - 2 * inset).coerceAtLeast(1f) }
        val fractionAt = { x: Float -> ((x - inset) / plotWidth()).coerceIn(0f, 1f) }
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val slop = awaitHorizontalTouchSlopOrCancellation(down.id) { change, _ -> change.consume() }
            if (slop != null) {
                var lastX = down.position.x
                val follow = { x: Float ->
                    zoom.scrubBy((x - lastX) / plotWidth(), fractionAt(x))
                    lastX = x
                }
                try {
                    zoom.scrubStart(fractionAt(down.position.x))
                    follow(slop.position.x)
                    horizontalDrag(slop.id) { change ->
                        change.consume()
                        follow(change.position.x)
                    }
                } finally {
                    zoom.scrubEnd()
                }
            } else if (currentEvent.changes.none { it.pressed || it.isConsumed }) {
                zoom.onInspect(zoom.secondsAt(fractionAt(down.position.x)))
            }
        }
    }

/** The trip profile's zoom buttons above the graph, zooming around the cursor. */
@Composable
internal fun PhoneHikeGraphZoomButtons(
    zoom: PhoneHikeGraphZoom,
    cursorSeconds: Double,
    totalSeconds: Double,
) {
    if (!zoom.zoomable) return
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MissionProfileZoomButtons(
            canZoomOut = zoom.window.isZoomed(totalSeconds),
            onZoomOut = { zoom.zoomBy(1.0 / PHONE_HIKE_ZOOM_STEP, cursorSeconds) },
            onZoomIn = { zoom.zoomBy(PHONE_HIKE_ZOOM_STEP, cursorSeconds) },
        )
    }
}

/** Zoomed in, the graph still shows at least 10 minutes; hikes under 30 minutes do not zoom. */
private const val MIN_WINDOW_SECONDS = 600.0
private const val MIN_ZOOMABLE_SECONDS = 1_800.0
private const val PHONE_HIKE_ZOOM_STEP = 2.0

/** Zoomed in, only the hour marks inside [window]; the others would pile up against the plot's edges. */
internal fun PhoneHikeGraphInputs.visibleIn(window: MissionProfileWindow): PhoneHikeGraphInputs {
    val range = window.startMeters..window.endMeters
    return copy(marks = marks.filter { it.seconds in range })
}

/** Zoomed in, only the checkpoints and distance marks inside [window], for the same reason. */
internal fun GraphShape.visibleIn(
    window: MissionProfileWindow,
    timeline: PhoneHikeTimeline,
): GraphShape {
    val range = window.startMeters..window.endMeters
    val shown = checkpoints.indices.filter { timeline.secondsAt(checkpoints[it].second) in range }
    return GraphShape(
        runs = runs,
        elevations = elevations,
        checkpoints = shown.map(checkpoints::get),
        checkpointLabels = shown.map(checkpointLabels::get),
        distanceTicks = distanceTicks.filter { it.seconds in range },
    )
}
