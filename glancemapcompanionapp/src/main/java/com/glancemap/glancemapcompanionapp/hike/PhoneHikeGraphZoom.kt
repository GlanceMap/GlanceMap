package com.glancemap.glancemapcompanionapp.hike

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import com.glancemap.glancemapcompanionapp.routes.ProfileEdgeAutoScroll
import com.glancemap.glancemapcompanionapp.routes.TripProfileWindow
import com.glancemap.glancemapcompanionapp.routes.detectProfilePinch

/**
 * The Activity graph's zoom and cursor slide, on its time axis in seconds, like the trip profile's zoom. The axis
 * is the walk, widened by [setAxis] to the loaded forecast around it, so zooming out past the walk reads the weather
 * before and after it; the cursor stays on the walk. A slide
 * moves the cursor with the finger, 1:1 at the current zoom; holding the finger near an edge keeps the
 * cursor going that way ([ProfileEdgeAutoScroll]), so it reaches the end without lifting. The view follows the
 * cursor when zoomed in.
 */
@Stable
internal class PhoneHikeGraphZoom(
    private val totalSeconds: Double,
) {
    var window by mutableStateOf(TripProfileWindow.whole(totalSeconds, MIN_WINDOW_SECONDS))
        private set

    /** Where the axis starts, in seconds from departure (0 or before), and how long it is. */
    private var axisStart = 0.0
    private var axisLength = totalSeconds
    val edge = ProfileEdgeAutoScroll().also { it.onScroll = ::autoScroll }
    var onInspect: (Double) -> Unit = {}
    private var scrubSeconds: Double? = null

    /** Only hikes long enough to zoom show the zoom buttons. */
    val zoomable: Boolean get() = axisLength > MIN_ZOOMABLE_SECONDS

    val isZoomed: Boolean get() = window.isZoomed(axisLength)

    /** Widens the axis to [axis], kept around the walk; the view stays where it is as far as the new axis allows. */
    fun setAxis(axis: ClosedFloatingPointRange<Double>) {
        val start = minOf(axis.start, 0.0)
        val length = maxOf(axis.endInclusive, totalSeconds) - start
        if (start == axisStart && length == axisLength) return
        axisStart = start
        axisLength = length
        window = window.onAxis(axisStart) { it.zoomedBy(1.0, it.startMeters, axisLength) }
    }

    fun secondsAt(fraction: Float): Double = window.metersAt(fraction)

    /** The screen reader's zoom goes around the cursor when it is on screen, else around the middle of the view. */
    fun zoomBy(
        factor: Double,
        cursorSeconds: Double,
    ) {
        val focus = cursorSeconds.takeIf(::isVisible) ?: (window.startMeters + window.lengthMeters / 2.0)
        window = window.onAxis(axisStart) { it.zoomedBy(factor, focus - axisStart, axisLength) }
    }

    fun pinch(
        fraction: Float,
        zoom: Double,
    ) {
        val focus = window.metersAt(fraction) - axisStart
        window = window.onAxis(axisStart) { it.zoomedBy(zoom, focus, axisLength) }
    }

    /** A cursor moved from elsewhere (the map, the stops) slides into view at the current zoom. */
    fun reveal(seconds: Double) {
        if (scrubSeconds == null) window = window.showingOnAxis(seconds, axisStart, axisLength)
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
        scrubTo(current + fraction * window.lengthMeters)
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
        window = window.showingOnAxis(target, axisStart, axisLength)
        onInspect(target)
    }
}

internal fun PhoneHikeGraphZoom.isVisible(seconds: Double): Boolean = seconds in window.startMeters..window.endMeters

/** [change] works on the window counted from [axisStart], the way [TripProfileWindow] keeps it inside its axis. */
private fun TripProfileWindow.onAxis(
    axisStart: Double,
    change: (TripProfileWindow) -> TripProfileWindow,
): TripProfileWindow {
    val moved = change(copy(startMeters = startMeters - axisStart))
    return moved.copy(startMeters = moved.startMeters + axisStart)
}

/** The same zoom, slid just enough to show [seconds] on the axis. */
private fun TripProfileWindow.showingOnAxis(
    seconds: Double,
    axisStart: Double,
    axisLength: Double,
) = onAxis(axisStart) { it.showing(seconds - axisStart, seconds - axisStart, axisLength) }

/**
 * Tap to put the cursor there, or slide sideways to move it with the finger; this never changes the plan.
 * Vertical drags are left to the scrolling panel, and two fingers are left to the pinch.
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

@Composable
internal fun rememberPhoneHikeGraphZoom(seconds: Double) = remember(seconds) { PhoneHikeGraphZoom(seconds) }

/** Zoomed in, the graph still shows at least 10 minutes; hikes under 30 minutes do not zoom. */
private const val MIN_WINDOW_SECONDS = 600.0
private const val MIN_ZOOMABLE_SECONDS = 1_800.0

/**
 * Zoomed in, only the hour marks inside [window]; the others would pile up against the plot's edges. With the
 * forecast [around] the walk, its sky and rain join the walk's, and once the view reaches past the walk the icon
 * row takes its hours from every loaded hour, thinned to fit ([phoneHikeThinnedMarks]).
 */
internal fun PhoneHikeGraphInputs.visibleIn(
    window: TripProfileWindow,
    around: PhoneHikeForecastAround? = null,
): PhoneHikeGraphInputs {
    val range = window.startMeters..window.endMeters
    if (around == null) return copy(marks = marks.filter { it.seconds in range })
    val pastWalk =
        window.startMeters < -WALK_EDGE_SECONDS || window.endMeters > timeline.totalSeconds + WALK_EDGE_SECONDS
    val shown =
        if (pastWalk) {
            phoneHikeThinnedMarks(around.marks.filter { it.seconds in range }, zone)
        } else {
            marks.filter { it.seconds in range }
        }
    return copy(bands = around.bands, weather = around.chart, marks = shown)
}

/** How far past the walk the view must reach before the icon row switches to the hours around it. */
private const val WALK_EDGE_SECONDS = 60.0

/** Zoomed in, only the checkpoints and distance marks inside [window], for the same reason. */
internal fun GraphShape.visibleIn(
    window: TripProfileWindow,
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
