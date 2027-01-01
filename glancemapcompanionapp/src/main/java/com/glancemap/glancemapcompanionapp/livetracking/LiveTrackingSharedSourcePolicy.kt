package com.glancemap.glancemapcompanionapp.livetracking

import android.location.Location
import com.glancemap.glancemapcompanionapp.map.location.PhoneSharedLocation

internal fun shouldUseSharedLocation(
    active: Boolean,
    sourceIntervalMillis: Long,
    trackingIntervalMillis: Long,
    ageMillis: Long,
    accuracyMeters: Float,
): Boolean =
    active &&
        sourceIntervalMillis in 1L..trackingIntervalMillis &&
        ageMillis in 0L..minOf(trackingIntervalMillis, sourceIntervalMillis * 2L + 2_000L) &&
        accuracyMeters.isFinite() &&
        accuracyMeters in 0f..50f

/**
 * Whether recording or guidance makes slowing live tracking's own request pointless: it already
 * requests GPS at least as often, or it just delivered a fix that shows the signal is back.
 * The fix does not need to be good enough to be shared.
 */
internal fun sharedSourcePreventsBackoff(
    sourceIntervalMillis: Long,
    trackingIntervalMillis: Long,
    ageMillis: Long?,
    accuracyMeters: Float?,
): Boolean {
    val requestsOftenEnough = sourceIntervalMillis in 1L..trackingIntervalMillis
    val recentFix = ageMillis != null && ageMillis in 0L..sourceIntervalMillis * 2L + 2_000L
    val signalIsBack = accuracyMeters != null && accuracyMeters >= 0f && accuracyMeters < HOPELESS_ACCURACY_METERS
    return requestsOftenEnough || (recentFix && signalIsBack)
}

internal fun PhoneSharedLocation?.preventsBackoff(
    trackingIntervalMillis: Long,
    nowElapsedMillis: Long,
): Boolean =
    this != null &&
        sharedSourcePreventsBackoff(
            sourceIntervalMillis = intervalMillis,
            trackingIntervalMillis = trackingIntervalMillis,
            ageMillis = location?.let { nowElapsedMillis - it.elapsedRealtimeNanos / 1_000_000L },
            accuracyMeters = location?.reportedAccuracyMeters(),
        )

internal fun List<Location>.bestAccuracyMeters(): Float? = mapNotNull { it.reportedAccuracyMeters() }.minOrNull()

private fun Location.reportedAccuracyMeters(): Float? = accuracy.takeIf { hasAccuracy() && it.isFinite() }
