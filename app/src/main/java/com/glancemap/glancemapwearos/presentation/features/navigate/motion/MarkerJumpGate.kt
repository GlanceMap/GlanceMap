package com.glancemap.glancemapwearos.presentation.features.navigate.motion

import com.glancemap.glancemapwearos.core.service.location.policy.LocationSourceMode
import org.mapsforge.core.model.LatLong
import kotlin.math.max

/** A GPS position reduced to what the marker motion rules need. */
internal data class MotionFix(
    val latLong: LatLong,
    val fixElapsedMs: Long,
    val accuracyM: Float,
    val speedMps: Float,
    val bearingDeg: Float?,
    val sourceMode: LocationSourceMode,
)

internal data class MarkerJump(
    val jumpMeters: Float,
    val impliedSpeedMps: Float,
    val dtSec: Float,
)

internal sealed interface MarkerJumpVerdict {
    data object Plausible : MarkerJumpVerdict

    data class Rejected(
        val jump: MarkerJump,
    ) : MarkerJumpVerdict

    /** The user really is somewhere else; [confirmedBy] is the earlier rejected position that agrees. */
    data class Relocated(
        val confirmedBy: MotionFix,
    ) : MarkerJumpVerdict
}

/**
 * Ignores a GPS position that is implausibly far from the last accepted one, without letting that
 * old position block a real trip for good.
 *
 * Only accepted positions move the reference. After a stop followed by a drive averaging more than
 * [MAX_OUTLIER_SPEED_MPS], every later position was therefore rejected too and the marker froze
 * (car journey, OnePlus, 2026-12-25). A rejected position is now kept as pending, and the next one
 * that agrees with it confirms the relocation. While the last accepted position is recent, both
 * must also report vehicle speed: a walker's wild positions can come in agreeing groups, but not at
 * more than 50 km/h.
 */
internal class MarkerJumpGate {
    private var pendingFix: MotionFix? = null

    fun clear() {
        pendingFix = null
    }

    fun judge(
        lastAccepted: MotionFix,
        candidate: MotionFix,
    ): MarkerJumpVerdict {
        val jump =
            lastAccepted.implausibleJumpTo(candidate, referenceSpeedMps = lastAccepted.speedMps)
                ?: return MarkerJumpVerdict.Plausible
        val pending = pendingFix
        // The same position is often delivered twice. It is not a second opinion.
        val isRepeat = pending != null && pending.millisUntil(candidate) < OUTLIER_MIN_WINDOW_MS
        return when {
            isRepeat -> MarkerJumpVerdict.Rejected(jump)
            pending != null && confirmsRelocation(lastAccepted, pending, candidate) ->
                MarkerJumpVerdict.Relocated(confirmedBy = pending)
            else -> {
                pendingFix = candidate
                MarkerJumpVerdict.Rejected(jump)
            }
        }
    }

    private fun confirmsRelocation(
        lastAccepted: MotionFix,
        pending: MotionFix,
        candidate: MotionFix,
    ): Boolean {
        val lastAcceptedIsTooOldToJudge = lastAccepted.millisUntil(candidate) >= MAX_JUDGING_FIX_AGE_MS
        val bothAtVehicleSpeed = minOf(pending.speedMps, candidate.speedMps) >= MAX_OUTLIER_SPEED_MPS
        return (lastAcceptedIsTooOldToJudge || bothAtVehicleSpeed) && pending.agreesWith(candidate)
    }

    private fun MotionFix.agreesWith(candidate: MotionFix): Boolean =
        millisUntil(candidate) < MAX_JUDGING_FIX_AGE_MS &&
            implausibleJumpTo(candidate, referenceSpeedMps = max(speedMps, candidate.speedMps)) == null
}

private fun MotionFix.millisUntil(later: MotionFix): Long = (later.fixElapsedMs - fixElapsedMs).coerceAtLeast(0L)

private fun MotionFix.implausibleJumpTo(
    candidate: MotionFix,
    referenceSpeedMps: Float,
): MarkerJump? {
    val dtMs = millisUntil(candidate)
    if (dtMs < OUTLIER_MIN_WINDOW_MS) return null
    val dtSec = dtMs / 1000f

    val jumpMeters = MarkerMotionGeometry.distanceMeters(latLong, candidate.latLong)
    val impliedSpeedMps = jumpMeters / dtSec
    val allowedJumpMeters =
        max(
            MIN_OUTLIER_JUMP_M,
            accuracyM + candidate.accuracyM + OUTLIER_JUMP_MARGIN_M,
        )
    val allowedSpeedMps =
        max(
            MAX_OUTLIER_SPEED_MPS,
            referenceSpeedMps * OUTLIER_SPEED_MULTIPLIER + OUTLIER_SPEED_MARGIN_M,
        )
    return if (jumpMeters > allowedJumpMeters && impliedSpeedMps > allowedSpeedMps) {
        MarkerJump(
            jumpMeters = jumpMeters,
            impliedSpeedMps = impliedSpeedMps,
            dtSec = dtSec,
        )
    } else {
        null
    }
}

private const val OUTLIER_MIN_WINDOW_MS = 1_000L
private const val MIN_OUTLIER_JUMP_M = 24f
private const val OUTLIER_JUMP_MARGIN_M = 10f
private const val MAX_OUTLIER_SPEED_MPS = 14f
private const val OUTLIER_SPEED_MULTIPLIER = 2.5f
private const val OUTLIER_SPEED_MARGIN_M = 5f

/**
 * From this age a position can neither reject nor confirm on its own terms. A jump questioned after
 * 60 s is already over 840 m; the wild jumps in earlier walking captures were 50-211 m within 8 s.
 */
private const val MAX_JUDGING_FIX_AGE_MS = 60_000L
