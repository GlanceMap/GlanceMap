package com.glancemap.glancemapwearos.presentation.features.navigate.effects

import com.glancemap.glancemapwearos.core.service.location.config.resolveEffectiveWatchGpsAccuracyMeters
import com.glancemap.glancemapwearos.core.service.location.model.GpsEnvironmentWarning
import com.glancemap.glancemapwearos.presentation.features.navigate.GpsFixIndicatorState
import com.glancemap.glancemapwearos.presentation.features.navigate.isGpsFixFreshBeforeIndicatorEscalation

/** GPS fix indicator: whether the fix is fresh, getting stale or lost, and how it is shown. */
@Suppress("LongParameterList")
internal fun resolveGpsIndicatorState(
    isLocationAvailable: Boolean,
    unavailableSinceElapsedMs: Long,
    lastFixAtElapsedMs: Long,
    accuracyM: Float,
    watchGpsOnlyActive: Boolean = false,
    requiresFreshLiveFixAfterSourceChange: Boolean = false,
    nowElapsedMs: Long,
    staleThresholdMs: Long,
): GpsFixIndicatorState {
    val hasFreshUsableFix =
        isGpsFixFreshBeforeIndicatorEscalation(
            lastFixAtElapsedMs = lastFixAtElapsedMs,
            accuracyM = accuracyM,
            requiresFreshLiveFixAfterSourceChange = requiresFreshLiveFixAfterSourceChange,
            nowElapsedMs = nowElapsedMs,
            staleThresholdMs = staleThresholdMs,
        )

    return when {
        hasFreshUsableFix -> {
            val effectiveAccuracyM = effectiveGpsIndicatorAccuracy(accuracyM, watchGpsOnlyActive)
            val goodAccuracyThresholdM = gpsIndicatorGoodAccuracyThresholdM(watchGpsOnlyActive)
            if (effectiveAccuracyM <= goodAccuracyThresholdM) {
                GpsFixIndicatorState.GOOD
            } else {
                GpsFixIndicatorState.POOR
            }
        }

        !isLocationAvailable -> {
            if (unavailableSinceElapsedMs <= 0L) {
                GpsFixIndicatorState.SEARCHING
            } else {
                val outageConfirmWindowMs = computeUnavailableConfirmWindowMs(staleThresholdMs)
                val unavailableForMs = (nowElapsedMs - unavailableSinceElapsedMs).coerceAtLeast(0L)
                if (unavailableForMs >= outageConfirmWindowMs) {
                    GpsFixIndicatorState.UNAVAILABLE
                } else {
                    GpsFixIndicatorState.SEARCHING
                }
            }
        }

        else -> GpsFixIndicatorState.SEARCHING
    }
}

private fun effectiveGpsIndicatorAccuracy(
    accuracyM: Float,
    watchGpsOnlyActive: Boolean,
): Float =
    resolveEffectiveWatchGpsAccuracyMeters(
        rawAccuracyMeters = accuracyM,
        watchGpsActive = watchGpsOnlyActive,
    ) ?: accuracyM

private fun gpsIndicatorGoodAccuracyThresholdM(
    watchGpsOnlyActive: Boolean,
): Float = if (watchGpsOnlyActive) WATCH_GPS_GOOD_FIX_ACCURACY_THRESHOLD_M else GOOD_FIX_ACCURACY_THRESHOLD_M

internal fun resolveGpsIndicatorDisplayState(
    rawState: GpsFixIndicatorState,
): GpsFixIndicatorState = rawState

internal fun shouldHoldMarkerForLiveSourceHandoff(
    sourceEpoch: Long,
    requiresFreshLiveFix: Boolean,
): Boolean = sourceEpoch > 1L && requiresFreshLiveFix

internal fun resolveGpsIndicatorEscalationState(
    rawState: GpsFixIndicatorState,
    abnormalSinceElapsedMs: Long,
    nowElapsedMs: Long,
): GpsFixIndicatorState {
    if (
        rawState == GpsFixIndicatorState.GOOD ||
        rawState == GpsFixIndicatorState.POOR ||
        rawState == GpsFixIndicatorState.UNAVAILABLE
    ) {
        return rawState
    }
    if (abnormalSinceElapsedMs <= 0L) return GpsFixIndicatorState.SEARCHING

    val abnormalDurationMs = (nowElapsedMs - abnormalSinceElapsedMs).coerceAtLeast(0L)
    return when {
        abnormalDurationMs < GPS_INDICATOR_CAUTION_AFTER_MS -> GpsFixIndicatorState.SEARCHING
        abnormalDurationMs < GPS_INDICATOR_LOST_AFTER_MS -> GpsFixIndicatorState.POOR
        else -> GpsFixIndicatorState.LOST
    }
}

internal fun resolveGpsIndicatorStateForEnvironment(
    rawState: GpsFixIndicatorState,
    environmentWarning: GpsEnvironmentWarning,
): GpsFixIndicatorState =
    when (environmentWarning) {
        GpsEnvironmentWarning.LOCATION_SETTINGS_UNSATISFIED -> GpsFixIndicatorState.UNAVAILABLE
        GpsEnvironmentWarning.NONE,
        GpsEnvironmentWarning.WATCH_GPS_UNAVAILABLE,
        GpsEnvironmentWarning.AUTO_PHONE_DISCONNECTED_NO_WATCH_GPS,
        GpsEnvironmentWarning.AUTO_PHONE_DISCONNECTED_USING_WATCH_GPS,
        -> rawState
    }

internal fun shouldShowGpsIndicatorUnpinned(
    gpsIndicatorState: GpsFixIndicatorState,
    watchGpsDegradedWarning: Boolean,
): Boolean =
    gpsIndicatorState == GpsFixIndicatorState.SEARCHING ||
        gpsIndicatorState == GpsFixIndicatorState.LOST ||
        gpsIndicatorState == GpsFixIndicatorState.UNAVAILABLE ||
        watchGpsDegradedWarning

private const val GPS_INDICATOR_CAUTION_AFTER_MS = 12_000L
private const val GPS_INDICATOR_LOST_AFTER_MS = 30_000L

private fun computeUnavailableConfirmWindowMs(staleThresholdMs: Long): Long {
    val safeStaleThresholdMs = staleThresholdMs.coerceAtLeast(1_000L)
    return (safeStaleThresholdMs * 2L).coerceIn(20_000L, 60_000L)
}

private const val GOOD_FIX_ACCURACY_THRESHOLD_M = 12f
private const val WATCH_GPS_GOOD_FIX_ACCURACY_THRESHOLD_M = 20f
