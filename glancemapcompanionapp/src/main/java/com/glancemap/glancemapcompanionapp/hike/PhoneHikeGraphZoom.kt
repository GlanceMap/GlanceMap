package com.glancemap.glancemapcompanionapp.hike

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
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
import kotlin.math.abs

/**
 * The Activity graph's zoom and cursor slide, on its distance axis in metres ([PhoneHikeGraphAxis]), like the trip
 * profile's zoom. The axis is the walk, widened by [setAxis] to the loaded forecast around it (in time, at the walk's
 * average speed), so zooming out past the walk reads the weather before and after it; the cursor stays on the walk.
 * A slide moves the cursor with the finger, 1:1 at the current zoom; holding the finger near an edge keeps the
 * cursor going that way ([ProfileEdgeAutoScroll]), so it reaches the end without lifting. The view follows the
 * cursor when zoomed in. The cursor itself is a planned time: [onInspect] and [reveal] speak in seconds.
 */
@Stable
internal class PhoneHikeGraphZoom(
    axis: PhoneHikeGraphAxis,
) {
    /** The timeline the axis maps; a new pace or new stops change it while the window keeps its distances. */
    var axis: PhoneHikeGraphAxis = axis
        set(value) {
            if (value === field) return
            field = value
            window = window.copy(minimumLength = minimumLength(value))
        }

    private val totalMeters get() = axis.totalMeters

    var window by mutableStateOf(TripProfileWindow.whole(axis.totalMeters, minimumLength(axis)))
        internal set

    /** Where the axis starts, in metres from the start (0 or before), and how long it is. */
    private var axisStart = 0.0
    private var axisLength = axis.totalMeters
    val edge = ProfileEdgeAutoScroll().also { it.onScroll = ::autoScroll }
    var onInspect: (Double) -> Unit = {}
    private var scrubMeters: Double? = null

    /**
     * Whether a zoom can change the view at all: the axis is longer than the narrowest window. A pinch and the screen
     * reader's zoom actions follow the same rule, so a short walk has both or neither.
     */
    val zoomable: Boolean get() = axisLength > minimumLength(axis) + EPSILON_METERS

    /** Anything but the default view, the whole walk filling the width: zoomed in, or out past the walk. */
    val isZoomed: Boolean
        get() =
            abs(window.startMeters) > EPSILON_METERS || abs(window.lengthMeters - totalMeters) > EPSILON_METERS

    /** The view can still widen, up to the whole axis with the forecast around the walk. */
    val canZoomOut: Boolean get() = window.lengthMeters < axisLength - EPSILON_METERS

    /**
     * Widens the axis to [seconds] from departure, kept around the walk; the view stays where it is as far as the new
     * axis allows.
     */
    fun setAxis(seconds: ClosedFloatingPointRange<Double>) {
        val start = minOf(axis.metersAt(seconds.start), 0.0)
        val length = maxOf(axis.metersAt(seconds.endInclusive), totalMeters) - start
        if (start == axisStart && length == axisLength) return
        axisStart = start
        axisLength = length
        window = window.onAxis(axisStart) { it.zoomedBy(1.0, it.startMeters, axisLength) }
    }

    /** The screen reader's zoom goes around the cursor when it is on screen, else around the middle of the view. */
    fun zoomBy(
        factor: Double,
        cursorSeconds: Double,
    ) {
        val cursor = axis.metersAt(cursorSeconds)
        val focus = cursor.takeIf(::isVisibleMeters) ?: (window.startMeters + window.lengthMeters / 2.0)
        window = window.onAxis(axisStart) { it.zoomedBy(factor, focus - axisStart, axisLength) }
    }

    /** A pinch ends any slide, so the second finger zooms without also moving the cursor. */
    fun pinch(
        fraction: Float,
        zoom: Double,
    ) {
        if (scrubMeters != null) scrubEnd()
        val focus = window.metersAt(fraction) - axisStart
        window = window.onAxis(axisStart) { it.zoomedBy(zoom, focus, axisLength) }
    }

    /** A cursor moved from elsewhere (the map, the stops) slides into view at the current zoom. */
    fun reveal(seconds: Double) {
        if (scrubMeters == null) {
            val meters = axis.metersAt(seconds.coerceIn(0.0, axis.totalSeconds))
            window = window.showingOnAxis(meters, axisStart, axisLength)
        }
    }

    /** A slide starts with the cursor under the finger at [fraction] of the plot. */
    fun scrubStart(fraction: Float) {
        scrubTo(window.metersAt(fraction))
    }

    /** The finger moved by [fraction] of the plot and now rests at [fingerFraction]. */
    fun scrubBy(
        fraction: Float,
        fingerFraction: Float,
    ) {
        val current = scrubMeters ?: return
        scrubTo(current + fraction * window.lengthMeters)
        edge.track(fingerFraction)
    }

    fun scrubEnd() {
        scrubMeters = null
        edge.stop()
    }

    private fun autoScroll(windows: Double) {
        scrubMeters?.let { scrubTo(it + windows * window.lengthMeters) }
    }

    private fun scrubTo(meters: Double) {
        val target = meters.coerceIn(0.0, totalMeters)
        scrubMeters = target
        window = window.showingOnAxis(target, axisStart, axisLength)
        onInspect(axis.secondsAt(target))
    }
}

/** The planned time at [fraction] of the plot, kept on the walk. */
internal fun PhoneHikeGraphZoom.secondsAt(fraction: Float): Double {
    val meters = window.metersAt(fraction).coerceIn(0.0, axis.totalMeters)
    return axis.secondsAt(meters)
}

internal fun PhoneHikeGraphZoom.isVisibleMeters(meters: Double): Boolean {
    val view = window
    return meters in view.startMeters..view.endMeters
}

/** Zoomed in, the graph still shows at least 10 minutes of the walk at its average speed. */
private fun minimumLength(axis: PhoneHikeGraphAxis) = MIN_WINDOW_SECONDS * axis.metersPerSecond

internal fun PhoneHikeGraphZoom.isVisible(seconds: Double): Boolean = isVisibleMeters(axis.metersAt(seconds))

/** [change] works on the window counted from [axisStart], the way [TripProfileWindow] keeps it inside its axis. */
private fun TripProfileWindow.onAxis(
    axisStart: Double,
    change: (TripProfileWindow) -> TripProfileWindow,
): TripProfileWindow {
    val moved = change(copy(startMeters = startMeters - axisStart))
    return moved.copy(startMeters = moved.startMeters + axisStart)
}

/** The same zoom, slid just enough to show [meters] on the axis. */
private fun TripProfileWindow.showingOnAxis(
    meters: Double,
    axisStart: Double,
    axisLength: Double,
) = onAxis(axisStart) { it.showing(meters - axisStart, meters - axisStart, axisLength) }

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
            // A second finger already down makes this a pinch, not a slide.
            if (slop != null && currentEvent.changes.count { it.pressed } < 2) {
                var lastX = down.position.x
                val follow = { x: Float ->
                    zoom.scrubBy((x - lastX) / plotWidth(), fractionAt(x))
                    lastX = x
                }
                try {
                    zoom.scrubStart(fractionAt(down.position.x))
                    follow(slop.position.x)
                    followUntilPinch(slop.id) { change ->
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

/** Kept while the route's length stays, so a new pace or stop keeps the zoom; the axis follows the timeline. */

@Composable
internal fun rememberPhoneHikeGraphZoom(axis: PhoneHikeGraphAxis): PhoneHikeGraphZoom {
    val zoom = remember(axis.totalMeters) { PhoneHikeGraphZoom(axis) }
    zoom.axis = axis
    return zoom
}

/** Zoomed in, the graph still shows at least 10 minutes at the walk's pace. */
private const val MIN_WINDOW_SECONDS = 600.0
private const val EPSILON_METERS = 1.0

/**
 * Zoomed in, only the hour marks inside [window]; the others would pile up against the plot's edges. With the
 * forecast [around] the walk, its sky and rain join the walk's, and once the view reaches past the walk the icon
 * row takes its hours from every loaded hour, thinned to fit ([phoneHikeThinnedMarks]).
 */
internal fun PhoneHikeGraphInputs.visibleIn(
    window: TripProfileWindow,
    axis: PhoneHikeGraphAxis,
    around: PhoneHikeForecastAround? = null,
): PhoneHikeGraphInputs {
    val range = window.startMeters..window.endMeters
    val inView = { mark: PhoneHikeHourMark -> axis.metersAt(mark.seconds) in range }
    if (around == null) return copy(marks = marks.filter(inView))
    val edge = WALK_EDGE_SECONDS * axis.metersPerSecond
    val pastWalk = window.startMeters < -edge || window.endMeters > axis.totalMeters + edge
    val shown =
        if (pastWalk) {
            phoneHikeThinnedMarks(around.marks.filter(inView), zone)
        } else {
            marks.filter(inView)
        }
    return copy(bands = around.bands, weather = around.chart, marks = shown)
}

/** How far past the walk the view must reach before the icon row switches to the hours around it. */
private const val WALK_EDGE_SECONDS = 60.0

/** Zoomed in, only the checkpoints inside [window], for the same reason. */
internal fun GraphShape.visibleIn(window: TripProfileWindow): GraphShape {
    val range = window.startMeters..window.endMeters
    val shown = checkpoints.indices.filter { checkpoints[it].second.distanceMeters in range }
    return GraphShape(
        runs = runs,
        elevations = elevations,
        checkpoints = shown.map(checkpoints::get),
        checkpointLabels = shown.map(checkpointLabels::get),
    )
}
