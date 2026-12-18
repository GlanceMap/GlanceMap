package com.glancemap.glancemapwearos.presentation.features.navigate.effects

import com.glancemap.glancemapwearos.core.service.location.model.LocationScreenState
import com.glancemap.glancemapwearos.core.service.location.model.isNonInteractive

/** Whether an interactive screen should ask for a fresh fix because the shown position went stale. */
internal data class InteractiveStaleRefreshDecision(
    val shouldRequest: Boolean,
    val reason: String,
    val stateLabel: String,
    val fixAgeMs: Long? = null,
    val visualAgeMs: Long? = null,
    val motionIdleMs: Long? = null,
)

internal data class InteractiveStaleRefreshInput(
    val shouldTrackLocation: Boolean,
    val screenState: LocationScreenState,
    val holdMarkerUntilFreshFix: Boolean,
    val postWakePredictionHoldActive: Boolean,
    val activeWakeSessionId: Long,
    val lastFixAtElapsedMs: Long,
    val lastFixFreshMaxAgeMs: Long,
    val lastVisualUpdateAtElapsedMs: Long,
    val lastMotionAdvanceAtElapsedMs: Long,
    val lastRefreshRequestAtElapsedMs: Long,
    val fixLatenessThresholdMs: Long,
    val nowElapsedMs: Long,
)

private data class InteractiveStaleRefreshAges(
    val fixAgeMs: Long,
    val visualAgeMs: Long,
    val motionIdleMs: Long,
)

internal fun resolveInteractiveStaleRefreshDecision(
    input: InteractiveStaleRefreshInput,
): InteractiveStaleRefreshDecision {
    val ages = resolveInteractiveStaleRefreshAges(input)
    val reason = resolveInteractiveStaleRefreshReason(input = input, ages = ages)
    return interactiveStaleRefreshDecision(
        reason = reason,
        ages = ages,
    )
}

private fun resolveInteractiveStaleRefreshAges(
    input: InteractiveStaleRefreshInput,
): InteractiveStaleRefreshAges {
    val fixAgeMs = resolveElapsedAgeMs(anchorElapsedMs = input.lastFixAtElapsedMs, nowElapsedMs = input.nowElapsedMs)
    val visualAgeMs =
        resolveElapsedAgeMs(
            anchorElapsedMs = input.lastVisualUpdateAtElapsedMs,
            nowElapsedMs = input.nowElapsedMs,
            fallbackAgeMs = fixAgeMs,
        )
    val motionIdleMs =
        resolveElapsedAgeMs(
            anchorElapsedMs = input.lastMotionAdvanceAtElapsedMs,
            nowElapsedMs = input.nowElapsedMs,
            fallbackAgeMs = visualAgeMs,
        )
    return InteractiveStaleRefreshAges(
        fixAgeMs = fixAgeMs,
        visualAgeMs = visualAgeMs,
        motionIdleMs = motionIdleMs,
    )
}

private fun resolveInteractiveStaleRefreshReason(
    input: InteractiveStaleRefreshInput,
    ages: InteractiveStaleRefreshAges,
): String {
    val interactiveTrackingInactive = !input.shouldTrackLocation || input.screenState.isNonInteractive
    val wakeRecoveryActive =
        input.holdMarkerUntilFreshFix ||
            input.postWakePredictionHoldActive ||
            input.activeWakeSessionId > 0L
    val noKnownFix = ages.fixAgeMs == Long.MAX_VALUE
    val fixRecoveryThresholdMs =
        resolveInteractiveStaleRefreshFixRecoveryThresholdMs(
            lastFixFreshMaxAgeMs = input.lastFixFreshMaxAgeMs,
            fixLatenessThresholdMs = input.fixLatenessThresholdMs,
        )
    val refreshCooldownActive =
        input.lastRefreshRequestAtElapsedMs != Long.MIN_VALUE &&
            (input.nowElapsedMs - input.lastRefreshRequestAtElapsedMs).coerceAtLeast(0L) <
            INTERACTIVE_STALE_REFRESH_COOLDOWN_MS
    return when {
        interactiveTrackingInactive -> "tracking_inactive"
        wakeRecoveryActive -> "wake_recovery_active"
        noKnownFix -> "no_fix"
        ages.fixAgeMs < fixRecoveryThresholdMs -> "prediction_active"
        ages.motionIdleMs < INTERACTIVE_STALE_REFRESH_MIN_MOTION_IDLE_MS -> "motion_recent"
        refreshCooldownActive -> "cooldown"
        else -> "motion_stalled"
    }
}

private fun resolveInteractiveStaleRefreshFixRecoveryThresholdMs(
    lastFixFreshMaxAgeMs: Long,
    fixLatenessThresholdMs: Long,
): Long {
    val effectivePredictionFreshnessMaxAgeMs =
        when {
            lastFixFreshMaxAgeMs > 0L && fixLatenessThresholdMs > 0L ->
                minOf(lastFixFreshMaxAgeMs, fixLatenessThresholdMs)
            lastFixFreshMaxAgeMs > 0L -> lastFixFreshMaxAgeMs
            else -> fixLatenessThresholdMs
        }
    return maxOf(
        INTERACTIVE_STALE_REFRESH_MIN_FIX_AGE_MS,
        effectivePredictionFreshnessMaxAgeMs + INTERACTIVE_STALE_REFRESH_AFTER_PREDICTION_STALL_MS,
    )
}

private fun interactiveStaleRefreshDecision(
    reason: String,
    ages: InteractiveStaleRefreshAges,
): InteractiveStaleRefreshDecision =
    InteractiveStaleRefreshDecision(
        shouldRequest = reason == "motion_stalled",
        reason = reason,
        stateLabel =
            if (reason == "motion_stalled") {
                "request:$reason"
            } else {
                "blocked:$reason"
            },
        fixAgeMs = ages.fixAgeMs.takeUnless { it == Long.MAX_VALUE },
        visualAgeMs = ages.visualAgeMs.takeUnless { it == Long.MAX_VALUE },
        motionIdleMs = ages.motionIdleMs.takeUnless { it == Long.MAX_VALUE },
    )

private fun resolveElapsedAgeMs(
    anchorElapsedMs: Long,
    nowElapsedMs: Long,
    fallbackAgeMs: Long = Long.MAX_VALUE,
): Long =
    if (anchorElapsedMs > 0L) {
        (nowElapsedMs - anchorElapsedMs).coerceAtLeast(0L)
    } else {
        fallbackAgeMs
    }

private const val INTERACTIVE_STALE_REFRESH_MIN_FIX_AGE_MS = 2_500L
private const val INTERACTIVE_STALE_REFRESH_AFTER_PREDICTION_STALL_MS = 1_250L
private const val INTERACTIVE_STALE_REFRESH_MIN_MOTION_IDLE_MS = 1_250L
private const val INTERACTIVE_STALE_REFRESH_COOLDOWN_MS = 12_000L
