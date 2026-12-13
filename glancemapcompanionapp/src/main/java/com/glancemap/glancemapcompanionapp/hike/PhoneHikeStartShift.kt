package com.glancemap.glancemapcompanionapp.hike

import java.time.Instant
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import kotlin.math.abs
import kotlin.math.roundToLong

internal const val PHONE_HIKE_DEFAULT_BREAK_MINUTES = 15

internal val HIKE_TIME_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

/** Moving the start on the graph snaps to quarter hours. */
private const val SHIFT_STEP_SECONDS = 15L * 60L

/** One press-and-slide moves the start by at most a day either way. */
internal const val MAX_SHIFT_SECONDS = 24.0 * 3_600.0

/** Callbacks for moving the planned start by pressing and sliding on the timeline graph. */
internal class PhoneHikeStartShift(
    /** Called while sliding with the planned-time offset from where the press started. */
    val onMove: (Double) -> Unit,
    /** Called when the finger lifts (true) or the gesture is cancelled (false). */
    val onEnd: (Boolean) -> Unit,
)

/**
 * The start after sliding [deltaSeconds] on the graph: clamped to a day and snapped to a quarter hour.
 * Movements under half a step keep the original start, even if it is not on a quarter hour.
 */
internal fun phoneHikeShiftedDeparture(
    base: Instant,
    deltaSeconds: Double,
): Instant {
    val delta = deltaSeconds.coerceIn(-MAX_SHIFT_SECONDS, MAX_SHIFT_SECONDS)
    if (abs(delta) < SHIFT_STEP_SECONDS / 2.0) return base
    val target = base.epochSecond + delta.roundToLong()
    val snapped = Math.floorDiv(target + SHIFT_STEP_SECONDS / 2, SHIFT_STEP_SECONDS) * SHIFT_STEP_SECONDS
    return Instant.ofEpochSecond(snapped)
}

/** Local start that reaches the finish at [arrival] after the planned walking time, stops included. */
internal fun phoneHikeStartForArrival(
    arrival: LocalDateTime,
    durationSeconds: Double,
): LocalDateTime = arrival.minusSeconds(durationSeconds.coerceAtLeast(0.0).roundToLong())

/** Local finish for a [start] after the planned walking time, stops included. */
internal fun phoneHikeArrivalForStart(
    start: LocalDateTime,
    durationSeconds: Double,
): LocalDateTime = start.plusSeconds(durationSeconds.coerceAtLeast(0.0).roundToLong())
