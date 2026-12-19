package com.glancemap.glancemapcompanionapp.map.gpx

import com.glancemap.trailcore.geo.GeoPoint
import kotlin.math.sqrt

/**
 * The parts of [this] route that carry direction arrows: every drawn run except the gaps, or none when
 * arrows are off.
 *
 * GPX direction arrows are white chevrons of a fixed on-screen size, drawn inside the coloured track
 * like road arrows. They are placed by screen distance, so their density stays the same at every
 * zoom, and run along the whole track. Online the map's symbol layer places them; offline
 * [forEachPhoneGpxArrow] walks the projected track.
 */
internal fun List<PhoneMapRouteSegment>.phoneGpxDirectionArrowRuns(
    settings: PhoneMapGpxSettings,
): List<List<GeoPoint>> =
    if (!settings.directionArrowsEnabled) {
        emptyList()
    } else {
        filter { segment -> !segment.isGap && segment.points.size >= 2 }.map(PhoneMapRouteSegment::points)
    }

/**
 * Chevron size in dp for a track drawn [lineWidthDp] wide. The chevron grows a little with the line and
 * its ink stays within the line's width, except on lines thinner than [PHONE_GPX_ARROW_MIN_WIDTH_DP],
 * where a readable chevron needs more room than the line has.
 */
internal data class PhoneGpxArrowStyle(
    /** Across the line, outside edge to outside edge of the stroke. */
    val widthDp: Float,
    /** Along the line, from the arm ends to the tip. */
    val depthDp: Float,
    val strokeDp: Float,
) {
    /** Distance from the centre line to the middle of an arm's stroke at its end. */
    val armHalfSpanDp: Float get() = (widthDp - strokeDp) / 2f
}

internal fun phoneGpxArrowStyle(lineWidthDp: Float): PhoneGpxArrowStyle {
    val width = lineWidthDp.coerceIn(PHONE_GPX_ARROW_MIN_WIDTH_DP, PHONE_GPX_ARROW_MAX_WIDTH_DP)
    return PhoneGpxArrowStyle(
        widthDp = width,
        depthDp = width * ARROW_DEPTH_PER_WIDTH,
        strokeDp = width * ARROW_STROKE_PER_WIDTH,
    )
}

/** Where arrows go along one projected run, in screen pixels. */
internal data class PhoneGpxArrowPlacement(
    val spacingPx: Double,
    /** Distance from the run's start to the first arrow; half the spacing, so arrows sit between ends. */
    val firstOffsetPx: Double = spacingPx / 2.0,
    /** No arrow closer than this to the run's end, so its tip stays on the line. */
    val endMarginPx: Double = 0.0,
)

/**
 * Calls [action] with the position and unit direction (in the run's order) of every arrow along the
 * polyline held in the first [count] entries of [xs] and [ys], in screen pixels. A run too short on
 * screen to reach the first arrow gets none; there is no cap on a long run. Allocates nothing.
 */
internal inline fun forEachPhoneGpxArrow(
    xs: DoubleArray,
    ys: DoubleArray,
    count: Int,
    placement: PhoneGpxArrowPlacement,
    action: (x: Double, y: Double, unitX: Double, unitY: Double) -> Unit,
) {
    if (count < 2 || placement.spacingPx <= 0.0) return
    var total = 0.0
    for (index in 1 until count) {
        val dx = xs[index] - xs[index - 1]
        val dy = ys[index] - ys[index - 1]
        total += sqrt(dx * dx + dy * dy)
    }
    val lastArrow = total - placement.endMarginPx
    var next = placement.firstOffsetPx
    var walked = 0.0
    var index = 1
    while (index < count && next <= lastArrow) {
        val dx = xs[index] - xs[index - 1]
        val dy = ys[index] - ys[index - 1]
        val length = sqrt(dx * dx + dy * dy)
        while (length > 0.0 && next <= walked + length && next <= lastArrow) {
            val fraction = (next - walked) / length
            action(xs[index - 1] + dx * fraction, ys[index - 1] + dy * fraction, dx / length, dy / length)
            next += placement.spacingPx
        }
        walked += length
        index++
    }
}

/**
 * Drops points closer than [minStepPx] to the previous kept point, in place, and returns the new count.
 * The last point is always kept. Zoomed out, many GPS points fall within a pixel or two and their short
 * steps point anywhere; arrows placed on the kept points follow the track's real direction.
 */
internal fun compactPhoneGpxScreenRun(
    xs: DoubleArray,
    ys: DoubleArray,
    count: Int,
    minStepPx: Double,
): Int {
    if (count <= 2) return count
    val minStepSquared = minStepPx * minStepPx
    var kept = 1
    for (index in 1 until count) {
        val dx = xs[index] - xs[kept - 1]
        val dy = ys[index] - ys[kept - 1]
        val isLast = index == count - 1
        if (isLast || dx * dx + dy * dy >= minStepSquared) {
            if (isLast && kept > 1 && dx * dx + dy * dy < minStepSquared) kept--
            xs[kept] = xs[index]
            ys[kept] = ys[index]
            kept++
        }
    }
    return kept
}

internal const val PHONE_GPX_ARROW_MIN_WIDTH_DP = 7f
internal const val PHONE_GPX_ARROW_MAX_WIDTH_DP = 13f

/** Online arrows: one about every 90 dp, as the map draws them. */
internal const val PHONE_GPX_ARROW_ONLINE_SPACING_DP = 90f

/**
 * Offline arrows are placed on the rendered zoom level, which the map shows stretched up to twice its
 * size between levels, so they appear every 64 to 128 dp and stay still while pinching.
 */
internal const val PHONE_GPX_ARROW_OFFLINE_SPACING_DP = 64f

/** Projected points closer than this are merged before placing arrows offline. */
internal const val PHONE_GPX_ARROW_MIN_STEP_DP = 3f

private const val ARROW_DEPTH_PER_WIDTH = 0.5f
private const val ARROW_STROKE_PER_WIDTH = 0.22f
