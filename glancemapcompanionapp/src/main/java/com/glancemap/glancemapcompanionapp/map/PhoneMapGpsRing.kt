package com.glancemap.glancemapcompanionapp.map

import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay

/** GPS state shown as a ring around the map mode button, using the watch's recenter button rules. */
internal enum class PhoneGpsRingState {
    GOOD,
    SEARCHING,
    CAUTION,
    LOST,
    UNAVAILABLE,
}

/** The watch's raw indicator state before a long search is escalated. */
internal enum class PhoneGpsRawState {
    GOOD,
    POOR,
    SEARCHING,
    UNAVAILABLE,
}

/** Like the watch indicator: a fix is late after the expected interval plus half of it, at least three seconds. */
internal fun phoneGpsIndicatorStaleThresholdMillis(expectedIntervalMillis: Long): Long {
    val interval = expectedIntervalMillis.coerceAtLeast(PHONE_GPS_MIN_INTERVAL_MS)
    return maxOf(PHONE_GPS_STALE_MIN_AGE_MS, interval + maxOf(PHONE_GPS_STALE_MIN_GRACE_MS, interval / 2L))
}

internal data class PhoneGpsRingInput(
    val locationOff: Boolean,
    val hasLocationPermission: Boolean,
    val fixElapsedRealtimeMillis: Long?,
    val accuracyMeters: Float?,
    val expectedIntervalMillis: Long,
)

/**
 * Location off shows no ring, as the watch's offline mode does. A missing permission is a hard restriction,
 * like the watch's unsatisfied location settings, so it shows as unavailable at once.
 */
internal fun resolvePhoneGpsRawState(
    input: PhoneGpsRingInput,
    nowElapsedRealtimeMillis: Long,
): PhoneGpsRawState {
    val fixAt = input.fixElapsedRealtimeMillis?.takeIf { it > 0L }
    val accuracy = input.accuracyMeters?.takeIf { it.isFinite() }
    val late =
        fixAt == null ||
            accuracy == null ||
            nowElapsedRealtimeMillis - fixAt > phoneGpsIndicatorStaleThresholdMillis(input.expectedIntervalMillis)
    return when {
        input.locationOff -> PhoneGpsRawState.GOOD
        !input.hasLocationPermission -> PhoneGpsRawState.UNAVAILABLE
        late -> PhoneGpsRawState.SEARCHING
        accuracy != null && accuracy <= PHONE_GPS_GOOD_ACCURACY_M -> PhoneGpsRawState.GOOD
        else -> PhoneGpsRawState.POOR
    }
}

/** The watch starts timing a problem whenever the raw state is neither good nor unavailable. */
internal fun isPhoneGpsRawStateAbnormal(raw: PhoneGpsRawState): Boolean {
    val settled = raw == PhoneGpsRawState.GOOD || raw == PhoneGpsRawState.UNAVAILABLE
    return !settled
}

/** A search turns into caution after 12 seconds and lost after 30, as on the watch. */
internal fun resolvePhoneGpsRingState(
    raw: PhoneGpsRawState,
    abnormalSinceElapsedRealtimeMillis: Long,
    nowElapsedRealtimeMillis: Long,
): PhoneGpsRingState {
    val searchingFor =
        (nowElapsedRealtimeMillis - abnormalSinceElapsedRealtimeMillis)
            .coerceAtLeast(0L)
            .takeIf { abnormalSinceElapsedRealtimeMillis > 0L } ?: 0L
    return when (raw) {
        PhoneGpsRawState.GOOD -> PhoneGpsRingState.GOOD
        PhoneGpsRawState.POOR -> PhoneGpsRingState.CAUTION
        PhoneGpsRawState.UNAVAILABLE -> PhoneGpsRingState.UNAVAILABLE
        PhoneGpsRawState.SEARCHING ->
            when {
                searchingFor < PHONE_GPS_CAUTION_AFTER_MS -> PhoneGpsRingState.SEARCHING
                searchingFor < PHONE_GPS_LOST_AFTER_MS -> PhoneGpsRingState.CAUTION
                else -> PhoneGpsRingState.LOST
            }
    }
}

/** The next moment the ring can change without a new fix, or null when only a new input can change it. */
internal fun nextPhoneGpsRingChangeAtMillis(
    input: PhoneGpsRingInput,
    abnormalSinceElapsedRealtimeMillis: Long,
    nowElapsedRealtimeMillis: Long,
): Long? =
    listOfNotNull(
        input.fixElapsedRealtimeMillis
            ?.takeIf { it > 0L && !input.locationOff && input.hasLocationPermission }
            ?.plus(phoneGpsIndicatorStaleThresholdMillis(input.expectedIntervalMillis) + 1L),
        abnormalSinceElapsedRealtimeMillis.takeIf { it > 0L }?.plus(PHONE_GPS_CAUTION_AFTER_MS),
        abnormalSinceElapsedRealtimeMillis.takeIf { it > 0L }?.plus(PHONE_GPS_LOST_AFTER_MS),
    ).filter { it > nowElapsedRealtimeMillis }.minOrNull()

/** Re-evaluates at each boundary, so the ring escalates while no fix arrives. */
@Composable
internal fun rememberPhoneGpsRingState(input: PhoneGpsRingInput): PhoneGpsRingState {
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    var abnormalSince by remember { mutableLongStateOf(0L) }
    var ringState by remember { mutableStateOf(PhoneGpsRingState.GOOD) }
    LaunchedEffect(input) {
        while (true) {
            now = SystemClock.elapsedRealtime()
            val raw = resolvePhoneGpsRawState(input, now)
            abnormalSince =
                when {
                    !isPhoneGpsRawStateAbnormal(raw) -> 0L
                    abnormalSince <= 0L -> now
                    else -> abnormalSince
                }
            ringState = resolvePhoneGpsRingState(raw, abnormalSince, now)
            val next = nextPhoneGpsRingChangeAtMillis(input, abnormalSince, now) ?: break
            delay((next - now).coerceAtLeast(1L))
        }
    }
    return ringState
}

private const val PHONE_GPS_MIN_INTERVAL_MS = 1_000L
private const val PHONE_GPS_STALE_MIN_AGE_MS = 3_000L
private const val PHONE_GPS_STALE_MIN_GRACE_MS = 500L

/** The watch's threshold for phone-sourced fixes; the watch's own GPS uses a looser one. */
private const val PHONE_GPS_GOOD_ACCURACY_M = 12f
private const val PHONE_GPS_CAUTION_AFTER_MS = 12_000L
private const val PHONE_GPS_LOST_AFTER_MS = 30_000L
