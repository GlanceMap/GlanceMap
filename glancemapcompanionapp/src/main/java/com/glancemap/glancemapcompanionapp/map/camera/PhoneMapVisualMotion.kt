package com.glancemap.glancemapcompanionapp.map.camera

import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import com.glancemap.glancemapcompanionapp.map.diagnostics.PHONE_MOTION_MAX_SPEED_MPS
import com.glancemap.glancemapcompanionapp.map.diagnostics.PhoneMarkerMotionSample
import com.glancemap.glancemapcompanionapp.map.diagnostics.PhoneMarkerMotionTelemetry
import com.glancemap.glancemapcompanionapp.map.diagnostics.derivedPhoneMotion
import com.glancemap.glancemapcompanionapp.map.diagnostics.phoneMarkerMotionBlock
import com.glancemap.glancemapcompanionapp.map.location.PhoneMapLocation
import com.glancemap.glancemapwearos.presentation.features.navigate.motion.MarkerPredictionCadence
import com.glancemap.glancemapwearos.presentation.features.navigate.motion.MarkerPredictionWindow
import com.glancemap.glancemapwearos.presentation.features.navigate.motion.MarkerVisualAnchor
import com.glancemap.glancemapwearos.presentation.features.navigate.motion.MarkerVisualCorrectionPlan
import com.glancemap.glancemapwearos.presentation.features.navigate.motion.MarkerVisualTrajectory
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withTimeoutOrNull
import org.mapsforge.core.model.LatLong

/** A display-only copy of a fix; the actual location never leaves the recording pipeline. */
internal class PhoneMapVisualMotion {
    private val trajectory = MarkerVisualTrajectory()
    private var current: PhoneMapLocation? = null
    private var window: MarkerPredictionWindow? = null
    private var canPredict = false
    private var predictedSpeedMps = 0f
    private val recentIntervals = ArrayDeque<Long>()

    /** The speed the marker is currently moved ahead at, or 0 when it is not predicting. */
    val currentSpeedMps: Float
        get() = if (canPredict) predictedSpeedMps else 0f

    fun reset() {
        trajectory.reset()
        current = null
        window = null
        canPredict = false
        predictedSpeedMps = 0f
        recentIntervals.clear()
    }

    private fun recordInterval(
        previous: PhoneMapLocation?,
        fix: PhoneMapLocation,
    ) {
        val interval = previous?.let { fix.fixElapsedRealtimeMillis - it.fixElapsedRealtimeMillis } ?: return
        if (!isPhoneMotionCadenceInterval(interval)) return
        recentIntervals.addLast(interval)
        while (recentIntervals.size > PHONE_MOTION_RECENT_INTERVALS) recentIntervals.removeFirst()
    }

    @Suppress("ReturnCount") // Keeps the existing early exits unchanged.
    fun update(
        fix: PhoneMapLocation,
        now: Long,
        expectedInterval: Long,
    ): PhoneMapLocation? {
        val previous = current
        if (previous != null && fix.fixElapsedRealtimeMillis < previous.fixElapsedRealtimeMillis) return sample(now)
        if (fix.latitude !in -90.0..90.0 || fix.longitude !in -180.0..180.0) {
            reset()
            current = fix
            return fix
        }
        recordInterval(previous, fix)
        val effectiveInterval = phoneMotionEffectiveIntervalMillis(expectedInterval, recentIntervals.toList())
        val newWindow = MarkerPredictionCadence(effectiveInterval).predictionWindow(12_000L, 12_000L, 50L)
        val accuracy = fix.accuracyMeters
        val accuracyTrusted = accuracy != null && accuracy.isFinite() && accuracy in 0f..35f
        val fresh =
            fix.fixElapsedRealtimeMillis > 0 &&
                fix.fixElapsedRealtimeMillis <= now + 1_000 &&
                now - fix.fixElapsedRealtimeMillis <= newWindow.stopAtMs
        val trustworthy = accuracyTrusted && fresh
        val block = phoneMarkerMotionBlock(fix, accuracyTrusted, fresh)
        val moving = block == null
        val anchor = fix.visualAnchor(moving)
        val blend = blendDecision(fix, anchor, newWindow, trustworthy, now)
        PhoneMarkerMotionTelemetry.record(
            PhoneMarkerMotionSample(
                fix = fix,
                previous = previous,
                block = block,
                blended = blend.target != null,
                offsetMeters = blend.distanceMeters,
                horizonExpired = blend.horizonExpired,
                effectiveIntervalMillis = effectiveInterval,
            ),
            now,
        )
        if (blend.target != null) {
            trajectory.rebase(
                anchor,
                blend.target,
                now,
                newWindow,
                MarkerVisualCorrectionPlan(
                    durationMs = phoneMotionCorrectionDurationMillis(anchor.speedMps, effectiveInterval),
                    bypassRemovalRateLimit = !moving,
                    maxCorrectionVelocityMps = phoneMotionCatchUpVelocityMps(anchor.speedMps),
                ),
            )
        } else {
            trajectory.seed(anchor)
        }
        current = fix
        window = newWindow
        canPredict = moving
        predictedSpeedMps = anchor.speedMps
        return sample(now)
    }

    /**
     * Where the drawn marker glides from, or a null target when it is placed on the fix directly. The speed
     * is the reported one when used, otherwise the speed between the two fixes, so a fast fix whose speed
     * was not trusted can still glide rather than jump.
     */
    private fun blendDecision(
        fix: PhoneMapLocation,
        anchor: MarkerVisualAnchor,
        newWindow: MarkerPredictionWindow,
        trustworthy: Boolean,
        now: Long,
    ): PhoneMotionBlend {
        val previous = current
        val previousWindow = window
        if (previous == null || previousWindow == null) return PhoneMotionBlend()
        val drawn = sample(now)?.let { LatLong(it.latitude, it.longitude) }
        val previousFresh = now - previous.fixElapsedRealtimeMillis <= previousWindow.stopAtMs
        val distance = drawn?.sphericalDistance(anchor.latLong)
        val derivedSpeed = derivedPhoneMotion(previous, fix)?.speedMps ?: 0f
        val travelSpeed = maxOf(anchor.speedMps, derivedSpeed).coerceAtMost(PHONE_MOTION_MAX_SPEED_MPS)
        val withinReach = distance != null && distance <= phoneMotionBlendLimitMeters(travelSpeed, newWindow.stopAtMs)
        return PhoneMotionBlend(
            target = drawn.takeIf { trustworthy && previousFresh && withinReach },
            distanceMeters = distance,
            horizonExpired = !previousFresh,
        )
    }

    @Suppress("ReturnCount") // Keeps the existing early exits unchanged.
    fun sample(now: Long): PhoneMapLocation? {
        val fix = current ?: return null
        val currentWindow = window ?: return fix
        val point = trajectory.sample(now, currentWindow)?.latLong ?: return fix
        return fix.copy(latitude = point.latitude, longitude = point.longitude)
    }

    @Suppress("ReturnCount") // Keeps the existing early exits unchanged.
    fun needsFrames(now: Long): Boolean {
        val fix = current ?: return false
        val currentWindow = window ?: return false
        return now - fix.fixElapsedRealtimeMillis < currentWindow.stopAtMs &&
            (canPredict || trajectory.hasActiveCorrection(now, currentWindow))
    }
}

@Composable
internal fun rememberPhoneMapVisualLocation(
    rawLocation: PhoneMapLocation?,
    enabled: Boolean,
    sourceKey: Boolean,
    following: Boolean,
    expectedIntervalMillis: Long,
): State<PhoneMapLocation?> {
    val motion = remember(enabled, sourceKey) { PhoneMapVisualMotion() }
    val wake = remember(motion) { Channel<Unit>(Channel.CONFLATED) }
    val display = remember { mutableStateOf(rawLocation) }
    LaunchedEffect(motion, rawLocation, expectedIntervalMillis) {
        display.value =
            if (enabled && rawLocation != null) {
                motion.update(rawLocation, SystemClock.elapsedRealtime(), expectedIntervalMillis)
            } else {
                motion.reset()
                rawLocation
            }
        wake.trySend(Unit)
    }
    LaunchedEffect(motion, following) {
        if (!enabled) return@LaunchedEffect
        while (isActive) {
            val now = SystemClock.elapsedRealtime()
            if (motion.needsFrames(now)) {
                withTimeoutOrNull(phoneMotionFrameIntervalMillis(following, motion.currentSpeedMps)) { wake.receive() }
                display.value = motion.sample(SystemClock.elapsedRealtime())
            } else {
                wake.receive()
            }
        }
    }
    return display
}

/** Only a fix the motion trusts carries its speed and bearing into the trajectory. */
private fun PhoneMapLocation.visualAnchor(moving: Boolean): MarkerVisualAnchor =
    MarkerVisualAnchor(
        latLong = LatLong(latitude, longitude),
        fixElapsedMs = fixElapsedRealtimeMillis,
        accuracyM = accuracyMeters ?: 0f,
        speedMps = if (moving) speedMetersPerSecond ?: 0f else 0f,
        bearingDeg = if (moving) bearingDegrees else null,
    )

private data class PhoneMotionBlend(
    val target: LatLong? = null,
    val distanceMeters: Double? = null,
    val horizonExpired: Boolean = false,
)
