package com.glancemap.glancemapcompanionapp.map.diagnostics

import com.glancemap.glancemapcompanionapp.diagnostics.PhoneDebugCapture
import com.glancemap.glancemapcompanionapp.map.location.PhoneMapLocation
import org.mapsforge.core.model.LatLong
import kotlin.math.max

/** Why the phone's visual motion would not move the marker ahead on its own after this fix. */
internal enum class PhoneMarkerMotionBlock(
    val label: String,
) {
    ACCURACY("accuracy"),
    STALE("stale"),
    NO_SPEED("no_speed"),
    SLOW("slow"),
    TOO_FAST("too_fast"),
    NO_BEARING("no_bearing"),
    SPEED_ACCURACY("speed_accuracy"),
    BEARING_ACCURACY("bearing_accuracy"),
}

/**
 * The phone's own prediction gate, in the order it is checked; null means the marker may move ahead.
 * [accuracyTrusted] and [fresh] are the two halves of the visual motion's trust check.
 */
internal fun phoneMarkerMotionBlock(
    fix: PhoneMapLocation,
    accuracyTrusted: Boolean,
    fresh: Boolean,
): PhoneMarkerMotionBlock? {
    val speed = fix.speedMetersPerSecond?.takeIf { it.isFinite() }
    val bearing = fix.bearingDegrees?.takeIf { it.isFinite() }
    val speedAccuracy = fix.speedAccuracyMetersPerSecond
    val bearingAccuracy = fix.bearingAccuracyDegrees
    return when {
        !accuracyTrusted -> PhoneMarkerMotionBlock.ACCURACY
        !fresh -> PhoneMarkerMotionBlock.STALE
        speed == null -> PhoneMarkerMotionBlock.NO_SPEED
        speed < PHONE_MOTION_MIN_SPEED_MPS -> PhoneMarkerMotionBlock.SLOW
        speed > PHONE_MOTION_MAX_SPEED_MPS -> PhoneMarkerMotionBlock.TOO_FAST
        bearing == null -> PhoneMarkerMotionBlock.NO_BEARING
        // Written as negations so a NaN accuracy blocks, as the original comparisons did.
        speedAccuracy != null && !(speedAccuracy < speed) -> PhoneMarkerMotionBlock.SPEED_ACCURACY
        bearingAccuracy != null && !(bearingAccuracy <= PHONE_MOTION_MAX_BEARING_ACCURACY_DEG) ->
            PhoneMarkerMotionBlock.BEARING_ACCURACY
        else -> null
    }
}

/**
 * An approximation of the watch marker controller's decision for the same fix, for comparison only.
 * The watch keeps a raw speed unless its accuracy is worse than max(1.5 m/s, 75% of the speed), otherwise
 * derives a walking speed (0.25-2.4 m/s, capped at 1.8) from the previous fix, and takes the GPS bearing or
 * the bearing between the two fixes. Its stop detection, outlier rejection and bearing carry-over are left out.
 */
internal fun watchWouldPredictPhoneFix(
    fix: PhoneMapLocation,
    previous: PhoneMapLocation?,
): Boolean {
    val accuracy = fix.accuracyMeters?.takeIf { it.isFinite() }
    val derived = previous?.let { derivedPhoneMotion(it, fix) }
    val speed = watchResolvedSpeedMps(fix, derived)
    return accuracy != null &&
        accuracy <= WATCH_MOTION_MAX_PREDICTION_ACCURACY_M &&
        speed >= PHONE_MOTION_MIN_SPEED_MPS &&
        watchHasUsableBearing(fix, speed, derived)
}

/** The watch keeps a GPS speed unless its accuracy is poor, then falls back to a derived walking speed. */
private fun watchResolvedSpeedMps(
    fix: PhoneMapLocation,
    derived: PhoneDerivedMotion?,
): Float {
    val rawSpeed = fix.rawSpeedMps()
    val rawSpeedLimit =
        max(WATCH_MOTION_MAX_TRUSTED_SPEED_ACCURACY_MPS, (rawSpeed ?: 0f) * WATCH_MOTION_SPEED_ACCURACY_RATIO)
    val rawSpeedPoor = fix.speedAccuracyMetersPerSecond?.takeIf { it.isFinite() }?.let { it > rawSpeedLimit } == true
    val derivedWalkingSpeed =
        derived
            ?.speedMps
            ?.takeIf { it in WATCH_MOTION_DERIVED_MIN_MPS..WATCH_MOTION_DERIVED_MAX_MPS }
            ?.coerceAtMost(WATCH_MOTION_DERIVED_CAP_MPS)
    return rawSpeed.takeUnless { rawSpeedPoor } ?: derivedWalkingSpeed ?: 0f
}

/** The GPS bearing when good enough at this speed, otherwise the bearing between the two fixes. */
private fun watchHasUsableBearing(
    fix: PhoneMapLocation,
    speed: Float,
    derived: PhoneDerivedMotion?,
): Boolean {
    val bearingAccuracy = fix.bearingAccuracyDegrees?.takeIf { it.isFinite() }
    val rawBearingUsable =
        fix.bearingDegrees?.isFinite() == true &&
            (bearingAccuracy == null || bearingAccuracy <= WATCH_MOTION_MAX_BEARING_ACCURACY_DEG) &&
            max(fix.rawSpeedMps() ?: 0f, speed) >= WATCH_MOTION_GPS_BEARING_MIN_SPEED_MPS
    val derivedBearingUsable = derived != null && max(derived.speedMps, speed) >= PHONE_MOTION_MIN_SPEED_MPS
    return rawBearingUsable || derivedBearingUsable
}

private fun PhoneMapLocation.rawSpeedMps(): Float? = speedMetersPerSecond?.takeIf { it.isFinite() }?.coerceAtLeast(0f)

internal data class PhoneDerivedMotion(
    val speedMps: Float,
)

internal fun derivedPhoneMotion(
    previous: PhoneMapLocation,
    fix: PhoneMapLocation,
): PhoneDerivedMotion? {
    val dtMs = fix.fixElapsedRealtimeMillis - previous.fixElapsedRealtimeMillis
    if (dtMs < WATCH_MOTION_DERIVED_MIN_WINDOW_MS) return null
    val from = LatLong(previous.latitude, previous.longitude)
    val distance = from.sphericalDistance(LatLong(fix.latitude, fix.longitude))
    return PhoneDerivedMotion((distance / (dtMs / 1_000.0)).toFloat())
}

/** One accepted fix as the phone's visual motion handled it. */
internal data class PhoneMarkerMotionSample(
    val fix: PhoneMapLocation,
    val previous: PhoneMapLocation?,
    val block: PhoneMarkerMotionBlock?,
    /** True when the displayed marker blended into the fix; false when it was placed there directly. */
    val blended: Boolean,
    /** How far the displayed marker was from the new fix when it arrived. */
    val offsetMeters: Double?,
    /** The marker had already stopped moving ahead when this fix arrived. */
    val horizonExpired: Boolean = false,
    val effectiveIntervalMillis: Long? = null,
)

/** Counts for one capture window; reported as a single line so a walk costs a few lines a minute. */
internal class PhoneMarkerMotionWindow {
    private val blocks = IntArray(PhoneMarkerMotionBlock.entries.size)
    private var fixes = 0
    private var moving = 0
    private var watchWouldPredict = 0
    private var blended = 0
    private var jumps = 0
    private var maxJumpM = 0.0
    private var maxBlendM = 0.0
    private var intervals = 0
    private var horizonExpired = 0
    private var effectiveIntervalSumMs = 0L
    private var effectiveIntervals = 0
    private var intervalSumMs = 0L
    private var intervalMaxMs = 0L
    private var speedSum = 0.0
    private var speeds = 0
    private var speedAccuracySum = 0.0
    private var speedAccuracies = 0
    private var bearingAccuracySum = 0.0
    private var bearingAccuracies = 0
    private var accuracySum = 0.0
    private var accuracies = 0

    val isEmpty: Boolean
        get() = fixes == 0

    fun record(sample: PhoneMarkerMotionSample) {
        fixes += 1
        val fix = sample.fix
        sample.block?.let { blocks[it.ordinal] += 1 } ?: run { moving += 1 }
        if (watchWouldPredictPhoneFix(fix, sample.previous)) watchWouldPredict += 1
        val offset = sample.offsetMeters
        if (sample.blended) {
            blended += 1
            if (offset != null) maxBlendM = max(maxBlendM, offset)
        } else if (offset != null) {
            jumps += 1
            maxJumpM = max(maxJumpM, offset)
        }
        if (sample.horizonExpired) horizonExpired += 1
        sample.effectiveIntervalMillis?.let {
            effectiveIntervalSumMs += it
            effectiveIntervals += 1
        }
        sample.previous?.let { previous ->
            val interval = fix.fixElapsedRealtimeMillis - previous.fixElapsedRealtimeMillis
            if (interval > 0L) {
                intervals += 1
                intervalSumMs += interval
                intervalMaxMs = max(intervalMaxMs, interval)
            }
        }
        recordQuality(fix)
    }

    private fun recordQuality(fix: PhoneMapLocation) {
        fix.speedMetersPerSecond?.takeIf { it.isFinite() }?.let {
            speedSum += it
            speeds += 1
        }
        fix.speedAccuracyMetersPerSecond?.takeIf { it.isFinite() }?.let {
            speedAccuracySum += it
            speedAccuracies += 1
        }
        fix.bearingAccuracyDegrees?.takeIf { it.isFinite() }?.let {
            bearingAccuracySum += it
            bearingAccuracies += 1
        }
        fix.accuracyMeters?.takeIf { it.isFinite() }?.let {
            accuracySum += it
            accuracies += 1
        }
    }

    fun line(windowMs: Long): String =
        buildString {
            append("event=marker_motion_summary window_ms=").append(windowMs.coerceAtLeast(0L))
            append(" fixes=").append(fixes)
            append(" moving=").append(moving)
            append(" watch_would_predict=").append(watchWouldPredict)
            PhoneMarkerMotionBlock.entries.forEach { block ->
                append(" blocked_").append(block.label).append('=').append(blocks[block.ordinal])
            }
            append(" blended=").append(blended)
            append(" jumps=").append(jumps)
            append(" max_jump_m=").append(maxJumpM.toInt())
            append(" max_blend_m=").append(maxBlendM.toInt())
            append(" fix_interval_avg_ms=").append(average(intervalSumMs.toDouble(), intervals))
            append(" fix_interval_max_ms=").append(if (intervals > 0) intervalMaxMs.toString() else "na")
            append(" horizon_expired=").append(horizonExpired)
            append(" effective_interval_avg_ms=").append(average(effectiveIntervalSumMs.toDouble(), effectiveIntervals))
            append(" speed_avg=").append(average(speedSum, speeds, decimals = true))
            append(" speed_acc_avg=").append(average(speedAccuracySum, speedAccuracies, decimals = true))
            append(" bearing_acc_avg=").append(average(bearingAccuracySum, bearingAccuracies))
            append(" accuracy_avg=").append(average(accuracySum, accuracies))
        }

    private fun average(
        sum: Double,
        count: Int,
        decimals: Boolean = false,
    ): String =
        when {
            count == 0 -> "na"
            decimals -> "%.2f".format(java.util.Locale.ROOT, sum / count)
            else -> (sum / count).toInt().toString()
        }
}

/** Collects marker motion only while a phone debug capture runs; nothing is kept otherwise. */
internal object PhoneMarkerMotionTelemetry {
    private var window = PhoneMarkerMotionWindow()
    private var windowStartedAtMs: Long? = null
    private var stopListenerRegistered = false

    fun record(
        sample: PhoneMarkerMotionSample,
        nowElapsedRealtimeMillis: Long,
    ) {
        if (!PhoneDebugCapture.isActive()) return
        if (!stopListenerRegistered) {
            PhoneDebugCapture.addBeforeStopListener { flush(android.os.SystemClock.elapsedRealtime()) }
            stopListenerRegistered = true
        }
        val started = windowStartedAtMs ?: nowElapsedRealtimeMillis.also { windowStartedAtMs = it }
        window.record(sample)
        if (nowElapsedRealtimeMillis - started >= PHONE_MOTION_SUMMARY_INTERVAL_MS) flush(nowElapsedRealtimeMillis)
    }

    private fun flush(nowElapsedRealtimeMillis: Long) {
        val started = windowStartedAtMs
        if (started != null && !window.isEmpty) {
            PhoneDebugCapture.log("PhoneMapMotion", window.line(nowElapsedRealtimeMillis - started))
        }
        window = PhoneMarkerMotionWindow()
        windowStartedAtMs = null
    }
}

private const val PHONE_MOTION_SUMMARY_INTERVAL_MS = 10_000L
internal const val PHONE_MOTION_MIN_SPEED_MPS = 0.35f

/** About 300 km/h, so high-speed trains still predict; was 25 m/s (90 km/h). */
internal const val PHONE_MOTION_MAX_SPEED_MPS = 85f
internal const val PHONE_MOTION_MAX_BEARING_ACCURACY_DEG = 45f

// The watch marker controller's values, copied for the comparison only.
private const val WATCH_MOTION_MAX_PREDICTION_ACCURACY_M = 35f
private const val WATCH_MOTION_MAX_TRUSTED_SPEED_ACCURACY_MPS = 1.5f
private const val WATCH_MOTION_SPEED_ACCURACY_RATIO = 0.75f
private const val WATCH_MOTION_MAX_BEARING_ACCURACY_DEG = 45f
private const val WATCH_MOTION_GPS_BEARING_MIN_SPEED_MPS = 0.45f
private const val WATCH_MOTION_DERIVED_MIN_WINDOW_MS = 900L
private const val WATCH_MOTION_DERIVED_MIN_MPS = 0.25f
private const val WATCH_MOTION_DERIVED_MAX_MPS = 2.4f
private const val WATCH_MOTION_DERIVED_CAP_MPS = 1.8f
