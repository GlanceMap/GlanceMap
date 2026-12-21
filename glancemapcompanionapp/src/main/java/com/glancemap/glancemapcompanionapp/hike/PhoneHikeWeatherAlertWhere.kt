package com.glancemap.glancemapcompanionapp.hike

import androidx.annotation.StringRes
import com.glancemap.glancemapcompanionapp.R
import java.time.Instant

/**
 * Within this distance of the route's start or finish, a warning's stretch or moment counts as at the start or the
 * finish. The warnings sample the walk about every ten minutes (`phoneHikeWeatherSteps`), with the first and last
 * samples on the start and the finish, so this only absorbs distance rounding.
 */
internal const val PHONE_HIKE_ALERT_EDGE_METERS = 100.0

/** The walk the warnings are worded against: when it leaves, when it arrives and how far it goes. */
internal data class PhoneHikeAlertWalk(
    val departure: Instant,
    val finish: Instant,
    val totalMeters: Double,
)

/** When and where a warning applies, as the detection found it. */
internal sealed interface PhoneHikeAlertRange {
    /** A stretch of the walk, in time and distance (rain, snow). */
    data class Stretch(
        val start: Instant,
        val end: Instant,
        val startMeters: Double,
        val endMeters: Double,
    ) : PhoneHikeAlertRange

    /** A time window without a place (storms, in whole hours). */
    data class Window(
        val start: Instant,
        val end: Instant,
    ) : PhoneHikeAlertRange

    /** One moment and place (the strongest wind, the coldest feels-like). */
    data class Moment(
        val at: Instant,
        val meters: Double,
    ) : PhoneHikeAlertRange
}

/** A value the wording fills in: a clock time or a distance, formatted by the card. */
internal sealed interface PhoneHikeAlertPart {
    data class Time(
        val at: Instant,
    ) : PhoneHikeAlertPart

    data class Distance(
        val meters: Double,
    ) : PhoneHikeAlertPart
}

/** The "when and where" phrase that ends a warning line, and the values it takes, in order. */
internal data class PhoneHikeAlertWhere(
    @StringRes val text: Int,
    val parts: List<PhoneHikeAlertPart> = emptyList(),
)

/**
 * The one wording rule for every warning with a time or a place: a range only says what the start or the finish does
 * not. A stretch or window over the whole walk reads "the whole way"; one that begins at the start reads "until …",
 * one that runs to the finish "from …", and one in the middle keeps both ends. A moment at the start or the finish
 * says so with its time. Without a [walk], nothing counts as the start or the finish.
 */
internal fun phoneHikeAlertWhere(
    range: PhoneHikeAlertRange,
    walk: PhoneHikeAlertWalk?,
): PhoneHikeAlertWhere =
    when (range) {
        is PhoneHikeAlertRange.Stretch -> stretchWhere(range, walk.edgesOf(range))
        is PhoneHikeAlertRange.Window -> windowWhere(range, walk.edgesOf(range))
        is PhoneHikeAlertRange.Moment -> momentWhere(range, walk)
    }

private fun stretchWhere(
    range: PhoneHikeAlertRange.Stretch,
    edges: Edges,
): PhoneHikeAlertWhere {
    val start = PhoneHikeAlertPart.Time(range.start)
    val end = PhoneHikeAlertPart.Time(range.end)
    val from = PhoneHikeAlertPart.Distance(range.startMeters)
    val to = PhoneHikeAlertPart.Distance(range.endMeters)
    return when (edges) {
        Edges.BOTH -> PhoneHikeAlertWhere(R.string.hike_alert_where_whole_way)
        Edges.START -> PhoneHikeAlertWhere(R.string.hike_alert_where_until_from_start, listOf(end, to))
        Edges.FINISH -> PhoneHikeAlertWhere(R.string.hike_alert_where_from_to_finish, listOf(start, from))
        Edges.NONE -> PhoneHikeAlertWhere(R.string.hike_alert_where_stretch, listOf(start, end, from, to))
    }
}

private fun windowWhere(
    range: PhoneHikeAlertRange.Window,
    edges: Edges,
): PhoneHikeAlertWhere {
    val start = PhoneHikeAlertPart.Time(range.start)
    val end = PhoneHikeAlertPart.Time(range.end)
    return when (edges) {
        Edges.BOTH -> PhoneHikeAlertWhere(R.string.hike_alert_where_whole_way)
        Edges.START -> PhoneHikeAlertWhere(R.string.hike_alert_where_until, listOf(end))
        Edges.FINISH -> PhoneHikeAlertWhere(R.string.hike_alert_where_from, listOf(start))
        Edges.NONE -> PhoneHikeAlertWhere(R.string.hike_alert_where_window, listOf(start, end))
    }
}

private fun momentWhere(
    range: PhoneHikeAlertRange.Moment,
    walk: PhoneHikeAlertWalk?,
): PhoneHikeAlertWhere {
    val at = PhoneHikeAlertPart.Time(range.at)
    val place = PhoneHikeAlertPart.Distance(range.meters)
    return when {
        walk?.atStart(range.meters) == true -> PhoneHikeAlertWhere(R.string.hike_alert_where_at_start, listOf(at))
        walk?.atFinish(range.meters) == true -> PhoneHikeAlertWhere(R.string.hike_alert_where_at_finish, listOf(at))
        else -> PhoneHikeAlertWhere(R.string.hike_alert_where_moment, listOf(at, place))
    }
}

private enum class Edges { BOTH, START, FINISH, NONE }

private fun edges(
    fromStart: Boolean,
    toFinish: Boolean,
): Edges =
    when {
        fromStart && toFinish -> Edges.BOTH
        fromStart -> Edges.START
        toFinish -> Edges.FINISH
        else -> Edges.NONE
    }

private fun PhoneHikeAlertWalk?.edgesOf(stretch: PhoneHikeAlertRange.Stretch): Edges {
    if (this == null) return Edges.NONE
    return edges(atStart(stretch.startMeters), atFinish(stretch.endMeters))
}

/** Storm windows are already widened to whole hours, so they reach the start or the finish without a margin. */
private fun PhoneHikeAlertWalk?.edgesOf(window: PhoneHikeAlertRange.Window): Edges {
    if (this == null) return Edges.NONE
    return edges(!window.start.isAfter(departure), !window.end.isBefore(finish))
}

private fun PhoneHikeAlertWalk.atStart(meters: Double): Boolean = meters <= PHONE_HIKE_ALERT_EDGE_METERS

private fun PhoneHikeAlertWalk.atFinish(meters: Double): Boolean = meters >= totalMeters - PHONE_HIKE_ALERT_EDGE_METERS
