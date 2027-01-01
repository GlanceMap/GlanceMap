package com.glancemap.glancemapcompanionapp.map.guidance

import com.glancemap.glancemapcompanionapp.map.offline.ageMillis
import com.glancemap.trailcore.recording.recordingStrictFreshFixMaxAgeMillis
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** How far guidance may still rely on its last fix. */
internal enum class PhoneGuidanceLocationFreshness {
    /** Recent enough to act on: new progress, turn cues and off-route alerts. */
    FRESH,

    /** Late but not lost: guidance stays on screen, and nothing new is announced from it. */
    LATE,

    /** GPS counts as unavailable. */
    LOST,
}

internal fun phoneGuidanceLocationFreshness(
    fixElapsedRealtimeMillis: Long?,
    nowElapsedRealtimeMillis: Long,
    deliveryIntervalMillis: Long,
): PhoneGuidanceLocationFreshness {
    val ageMillis =
        fixElapsedRealtimeMillis?.takeIf { it > 0L }?.let { nowElapsedRealtimeMillis - it } ?: Long.MAX_VALUE
    return when (ageMillis) {
        in 0L..recordingStrictFreshFixMaxAgeMillis(deliveryIntervalMillis) -> PhoneGuidanceLocationFreshness.FRESH
        in 0L..phoneGuidanceFixMaxAgeMillis(deliveryIntervalMillis) -> PhoneGuidanceLocationFreshness.LATE
        else -> PhoneGuidanceLocationFreshness.LOST
    }
}

/**
 * How long guidance stays on screen without a newer fix. Phones asked for a fix every 3 seconds may deliver one
 * only every 6.6 to 8.2 seconds, so short intervals get 12 seconds; above 6 seconds the shared limit is longer.
 */
internal fun phoneGuidanceFixMaxAgeMillis(deliveryIntervalMillis: Long): Long {
    val strictMaxAgeMillis = recordingStrictFreshFixMaxAgeMillis(deliveryIntervalMillis)
    return maxOf(MIN_GUIDANCE_FIX_MAX_AGE_MILLIS, strictMaxAgeMillis)
}

/** Whether guidance may act on the fix, with the shared strict limit rather than the longer display limit. */
internal fun isPhoneGuidanceFixFresh(
    fixElapsedRealtimeMillis: Long?,
    nowElapsedRealtimeMillis: Long,
    deliveryIntervalMillis: Long,
): Boolean =
    phoneGuidanceLocationFreshness(fixElapsedRealtimeMillis, nowElapsedRealtimeMillis, deliveryIntervalMillis) ==
        PhoneGuidanceLocationFreshness.FRESH

/** Expire from the fix's timestamp, so subscription changes cannot extend its lifetime. */
internal fun schedulePhoneGuidanceLocationExpiry(
    scope: CoroutineScope,
    referenceElapsedRealtimeMillis: Long,
    deliveryIntervalMillis: Long,
    nowElapsedRealtimeMillis: () -> Long,
    onExpired: suspend () -> Unit,
): Job =
    scope.launch {
        val ageMillis = (nowElapsedRealtimeMillis() - referenceElapsedRealtimeMillis).coerceAtLeast(0L)
        val maxAgeMillis = phoneGuidanceFixMaxAgeMillis(deliveryIntervalMillis)
        delay((maxAgeMillis - ageMillis + 1L).coerceAtLeast(0L))
        onExpired()
    }

private const val MIN_GUIDANCE_FIX_MAX_AGE_MILLIS = 12_000L
