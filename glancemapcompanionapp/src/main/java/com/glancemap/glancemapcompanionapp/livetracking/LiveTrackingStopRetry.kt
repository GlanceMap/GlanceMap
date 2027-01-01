package com.glancemap.glancemapcompanionapp.livetracking

import android.content.Context

/**
 * How long to wait after failed attempt number [attempt] to tell the server that live tracking stopped: 30 seconds
 * at first, then twice as long each time, up to five minutes, so a server that is down for hours does not keep the
 * phone busy.
 */
internal fun liveTrackingStopRetryDelayMillis(attempt: Int): Long =
    when (val slow = attempt - STOP_RETRY_QUICK_ATTEMPTS) {
        in 1..STOP_RETRY_SLOWDOWNS -> STOP_RETRY_DELAY_MS shl slow
        else -> if (slow > 0) STOP_RETRY_MAX_DELAY_MS else STOP_RETRY_DELAY_MS
    }

/** An unreadable store counts as waiting positions, so stopping keeps it instead of failing. */
internal fun hasWaitingLiveTrackingPositions(context: Context): Boolean {
    val count = runCatching { LiveTrackingPositionQueue.count(context) }
    return count.getOrNull() != 0
}

private const val STOP_RETRY_QUICK_ATTEMPTS = 5
private const val STOP_RETRY_SLOWDOWNS = 3
private const val STOP_RETRY_DELAY_MS = 30_000L
private const val STOP_RETRY_MAX_DELAY_MS = 5 * 60_000L
