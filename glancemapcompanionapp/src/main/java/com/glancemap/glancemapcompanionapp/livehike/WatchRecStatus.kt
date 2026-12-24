package com.glancemap.glancemapcompanionapp.livehike

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import com.glancemap.shared.transfer.ActiveHikePhase
import kotlinx.coroutines.delay

private const val WATCH_REC_STALE_AFTER_MILLIS = 60_000L
private const val STATUS_REFRESH_MILLIS = 15_000L

/** How the Live Watch menu row and screen present the latest watch update. */
internal enum class WatchRecStatus {
    /** Nothing running on the watch, or no update received. */
    NONE,

    /** The watch is recording and reported recently. */
    RECORDING,

    /** The watch session is paused or only navigating, and reported recently. */
    ACTIVE,

    /** A session was running, but the watch has stopped sending updates. */
    STALE,
}

/** Counts from when the phone received the update, so a difference between the two clocks does not matter. */
internal fun PhoneActiveHikeSnapshot?.watchRecStatus(nowEpochMillis: Long): WatchRecStatus {
    val phase = this?.snapshot?.phase
    return when {
        this == null || phase == ActiveHikePhase.IDLE || phase == ActiveHikePhase.FINISHED -> WatchRecStatus.NONE
        nowEpochMillis - receivedAtEpochMillis > WATCH_REC_STALE_AFTER_MILLIS -> WatchRecStatus.STALE
        phase == ActiveHikePhase.RECORDING -> WatchRecStatus.RECORDING
        else -> WatchRecStatus.ACTIVE
    }
}

@Composable
internal fun rememberWatchRecStatus(update: PhoneActiveHikeSnapshot?): WatchRecStatus {
    val status by produceState(update.watchRecStatus(System.currentTimeMillis()), update) {
        value = update.watchRecStatus(System.currentTimeMillis())
        // Only a running session can become stale, so nothing ticks once it has.
        while (value == WatchRecStatus.RECORDING || value == WatchRecStatus.ACTIVE) {
            delay(STATUS_REFRESH_MILLIS)
            value = update.watchRecStatus(System.currentTimeMillis())
        }
    }
    return status
}
