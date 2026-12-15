package com.glancemap.glancemapcompanionapp.map.recording

import java.util.EnumMap
import java.util.Locale

/** Why one fix did or did not count toward an auto-pause stop, in the order the checks run. */
internal enum class PhoneAutoPauseStopReason {
    /** A hike step arrived in the last 15 s. */
    FRESH_STEPS,
    NO_ACCURACY,
    POOR_ACCURACY,

    /** Too far from the last saved track point. */
    OUTSIDE_RADIUS,

    /** Too far from the first fix of the current hike stop window. */
    ANCHOR_DRIFT,
    MOVING_SPEED,
    STATIONARY,
}

internal data class PhoneAutoPauseStopCheck(
    val reason: PhoneAutoPauseStopReason,
    val accuracyMeters: Float? = null,
    val distanceMeters: Double? = null,
    val anchorDistanceMeters: Double? = null,
    val radiusMeters: Double? = null,
    val speedMps: Float? = null,
) {
    val stationary: Boolean get() = reason == PhoneAutoPauseStopReason.STATIONARY

    fun motion(): String =
        "accuracy_m=${accuracyMeters.formatEvidence()} distance_m=${distanceMeters.formatEvidence()} " +
            "radius_m=${radiusMeters.formatEvidence()} speed_mps=${speedMps.formatEvidence()}"
}

/**
 * The position and speed part of the stop check: within [radiusMeters] of the last saved point and of the stop
 * anchor, and no faster than [stopSpeedMps]. A missing speed does not block a stop.
 */
internal fun phoneAutoPauseStopReason(
    distanceMeters: Double,
    anchorDistanceMeters: Double,
    radiusMeters: Double,
    speedMps: Float?,
    stopSpeedMps: Float,
): PhoneAutoPauseStopReason =
    when {
        !(distanceMeters <= radiusMeters) -> PhoneAutoPauseStopReason.OUTSIDE_RADIUS
        !(anchorDistanceMeters <= radiusMeters) -> PhoneAutoPauseStopReason.ANCHOR_DRIFT
        speedMps != null && !(speedMps <= stopSpeedMps) -> PhoneAutoPauseStopReason.MOVING_SPEED
        else -> PhoneAutoPauseStopReason.STATIONARY
    }

/**
 * Aggregates stop checks into one `auto_pause_evidence` line instead of a line per fix: at most every 30 s, 10 s
 * after the last line when a running stop window restarts, and when a stop is confirmed.
 */
internal class PhoneAutoPauseStopEvidence {
    private val reasons = EnumMap<PhoneAutoPauseStopReason, Int>(PhoneAutoPauseStopReason::class.java)
    private var restarts = 0
    private var windowMillis = 0L
    private var longestWindowMillis = 0L
    private var lastReportElapsedMillis: Long? = null

    fun reset() {
        reasons.clear()
        restarts = 0
        windowMillis = 0L
        longestWindowMillis = 0L
        lastReportElapsedMillis = null
    }

    /** Returns the line to log, or null while the evidence is still being gathered. */
    fun observe(
        elapsedMillis: Long,
        check: PhoneAutoPauseStopCheck,
        stopWindowMillis: Long?,
        confirming: Boolean = false,
    ): String? {
        reasons[check.reason] = (reasons[check.reason] ?: 0) + 1
        val window = stopWindowMillis ?: 0L
        val restarted = window < windowMillis
        if (restarted) restarts++
        windowMillis = window
        longestWindowMillis = maxOf(longestWindowMillis, window)
        val lastReport = lastReportElapsedMillis
        val sinceReport = if (lastReport == null) Long.MAX_VALUE else elapsedMillis - lastReport
        val due = sinceReport >= REPORT_MILLIS || restarted && sinceReport >= RESTART_REPORT_MILLIS
        if (!confirming && !due) return null
        lastReportElapsedMillis = maxOf(lastReport ?: elapsedMillis, elapsedMillis)
        val line =
            "auto_pause_evidence reasons=${reasons.entries.joinToString(",") { "${it.key}:${it.value}" }} " +
                "restarts=$restarts window_s=${window / MILLIS_PER_SECOND} " +
                "longest_window_s=${longestWindowMillis / MILLIS_PER_SECOND} confirming=$confirming " +
                "last=${check.reason} anchor_m=${check.anchorDistanceMeters.formatEvidence()} ${check.motion()}"
        reasons.clear()
        restarts = 0
        longestWindowMillis = window
        return line
    }

    private companion object {
        const val REPORT_MILLIS = 30_000L
        const val RESTART_REPORT_MILLIS = 10_000L
        const val MILLIS_PER_SECOND = 1_000L
    }
}

private fun Number?.formatEvidence(): String = this?.let { String.format(Locale.US, "%.1f", it.toDouble()) } ?: "na"
