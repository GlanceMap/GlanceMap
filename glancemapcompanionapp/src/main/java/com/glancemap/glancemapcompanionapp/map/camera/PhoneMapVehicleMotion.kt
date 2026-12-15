package com.glancemap.glancemapcompanionapp.map.camera

import com.glancemap.glancemapwearos.presentation.features.navigate.motion.MAX_CORRECTION_VELOCITY_MPS

/*
 * Display-only rules that let the phone marker keep moving smoothly at bike, car and train speeds.
 * Walking keeps the earlier behaviour: every rule below only differs from it at speed or when fixes
 * arrive more slowly than requested.
 */

/**
 * The fix interval the prediction should cover: the requested one, or the recent average when the
 * phone delivers more slowly, so the marker does not stop and then jump between fixes.
 */
internal fun phoneMotionEffectiveIntervalMillis(
    expectedIntervalMillis: Long,
    recentIntervalsMillis: List<Long>,
): Long {
    val expected = expectedIntervalMillis.coerceAtLeast(PHONE_MOTION_MIN_INTERVAL_MS)
    if (recentIntervalsMillis.isEmpty()) return expected
    val observed = recentIntervalsMillis.average().toLong()
    return maxOf(expected, observed).coerceAtMost(maxOf(expected, PHONE_MOTION_MAX_OBSERVED_INTERVAL_MS))
}

/** Whether an interval between two fixes is ordinary enough to describe the delivery cadence. */
internal fun isPhoneMotionCadenceInterval(interval: Long): Boolean = interval in PHONE_MOTION_CADENCE_RANGE_MS

/**
 * How far the drawn marker may be from a new fix and still glide to it. Walking keeps 50 m; at speed
 * the limit grows with the distance covered over the prediction horizon, so ordinary error at car or
 * train speed blends instead of jumping.
 */
internal fun phoneMotionBlendLimitMeters(
    speedMps: Float,
    predictionStopAtMs: Long,
): Double {
    val reach = speedMps.coerceAtLeast(0f) * predictionStopAtMs / 1_000.0 * PHONE_MOTION_BLEND_REACH_FACTOR
    return reach.coerceIn(PHONE_MOTION_MIN_BLEND_LIMIT_M, PHONE_MOTION_MAX_BLEND_LIMIT_M)
}

/** The shared trajectory's 4 m/s catch-up limit while walking, rising to the current speed above it. */
internal fun phoneMotionCatchUpVelocityMps(speedMps: Float): Float {
    val speed = speedMps.coerceAtLeast(0f)
    return maxOf(MAX_CORRECTION_VELOCITY_MPS, speed)
}

/** 1.2 s while walking; at speed, spread like the watch over 75% of the interval, 1.2 to 2.4 s. */
internal fun phoneMotionCorrectionDurationMillis(
    speedMps: Float,
    effectiveIntervalMillis: Long,
): Long =
    if (speedMps < PHONE_MOTION_FAST_SPEED_MPS) {
        PHONE_MOTION_WALKING_CORRECTION_MS
    } else {
        (effectiveIntervalMillis * PHONE_MOTION_CORRECTION_INTERVAL_FRACTION)
            .toLong()
            .coerceIn(PHONE_MOTION_WALKING_CORRECTION_MS, PHONE_MOTION_MAX_CORRECTION_MS)
    }

/** 250 ms while browsing and 100 ms while following, as before; about 30 fps while following at speed. */
internal fun phoneMotionFrameIntervalMillis(
    following: Boolean,
    speedMps: Float,
): Long =
    when {
        !following -> PHONE_MOTION_FREE_FRAME_MS
        speedMps >= PHONE_MOTION_FAST_SPEED_MPS -> PHONE_MOTION_FAST_FOLLOW_FRAME_MS
        else -> PHONE_MOTION_FOLLOW_FRAME_MS
    }

private const val PHONE_MOTION_MIN_INTERVAL_MS = 1_000L
private const val PHONE_MOTION_MAX_OBSERVED_INTERVAL_MS = 8_000L
private val PHONE_MOTION_CADENCE_RANGE_MS = 1L..15_000L
internal const val PHONE_MOTION_RECENT_INTERVALS = 4
private const val PHONE_MOTION_BLEND_REACH_FACTOR = 1.5
private const val PHONE_MOTION_MIN_BLEND_LIMIT_M = 50.0
private const val PHONE_MOTION_MAX_BLEND_LIMIT_M = 600.0

/** About 18 km/h: faster than running, so walking and hiking keep their earlier behaviour. */
internal const val PHONE_MOTION_FAST_SPEED_MPS = 5f
private const val PHONE_MOTION_WALKING_CORRECTION_MS = 1_200L
private const val PHONE_MOTION_MAX_CORRECTION_MS = 2_400L
private const val PHONE_MOTION_CORRECTION_INTERVAL_FRACTION = 0.75
private const val PHONE_MOTION_FREE_FRAME_MS = 250L
private const val PHONE_MOTION_FOLLOW_FRAME_MS = 100L
private const val PHONE_MOTION_FAST_FOLLOW_FRAME_MS = 33L
