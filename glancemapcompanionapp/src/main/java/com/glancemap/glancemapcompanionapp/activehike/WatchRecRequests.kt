package com.glancemap.glancemapcompanionapp.activehike

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.glancemap.shared.transfer.ActiveHikePhase
import kotlinx.coroutines.delay

private const val REQUEST_CHECK_MILLIS = 1_000L
private const val ACTIVE_REQUEST_INTERVAL_MILLIS = 10_000L
private const val QUIET_REQUEST_INTERVAL_MILLIS = 30_000L

/** Above the watch's own five-second refresh, so a watch that already reports is not asked as well. */
private const val RECENT_UPDATE_MILLIS = 8_000L

/**
 * With Live Watch open, a watch that stops pushing (screen off, another watch screen) is asked
 * about every six seconds instead of ten, so the numbers do not sit still for long.
 */
private const val SCREEN_REQUEST_INTERVAL_MILLIS = 5_000L
private const val SCREEN_RECENT_UPDATE_MILLIS = 6_000L

/**
 * Whether to ask the watch for its state. Each request wakes the watch, so one that is idle or
 * paused is asked less often than one whose numbers are changing. Recency is when the phone
 * received the last update, so a watch clock that differs, or old turn-by-turn values, do not count.
 */
internal fun shouldRequestWatchSnapshot(
    update: PhoneActiveHikeSnapshot?,
    millisSinceRequest: Long?,
    nowEpochMillis: Long,
    screenOpen: Boolean = false,
): Boolean {
    val quiet =
        when (update?.snapshot?.phase) {
            ActiveHikePhase.IDLE,
            ActiveHikePhase.PAUSED,
            ActiveHikePhase.FINISHED,
            ActiveHikePhase.RECORDING_PAUSED,
            -> true
            else -> false
        }
    val interval =
        when {
            quiet -> QUIET_REQUEST_INTERVAL_MILLIS
            screenOpen -> SCREEN_REQUEST_INTERVAL_MILLIS
            else -> ACTIVE_REQUEST_INTERVAL_MILLIS
        }
    val recentWindow = if (screenOpen && !quiet) SCREEN_RECENT_UPDATE_MILLIS else RECENT_UPDATE_MILLIS
    val updatedRecently =
        update != null && nowEpochMillis - update.receivedAtEpochMillis in 0L until recentWindow
    return !updatedRecently && (millisSinceRequest == null || millisSinceRequest >= interval)
}

/** Asks the watch for its state only while [isActive] and the app is visible; faster while [screenOpen]. */
@Composable
internal fun WatchRecRequestEffect(
    isActive: () -> Boolean,
    screenOpen: Boolean,
    update: PhoneActiveHikeSnapshot?,
    onRequest: () -> Unit,
) {
    val active = isActive()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val latestUpdate by rememberUpdatedState(update)
    val latestScreenOpen by rememberUpdatedState(screenOpen)
    val latestOnRequest by rememberUpdatedState(onRequest)
    LaunchedEffect(active, lifecycle) {
        if (!active) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            var requestedAtMillis: Long? = null
            while (true) {
                val now = System.currentTimeMillis()
                val due =
                    shouldRequestWatchSnapshot(latestUpdate, requestedAtMillis?.let { now - it }, now, latestScreenOpen)
                if (due) {
                    latestOnRequest()
                    requestedAtMillis = now
                }
                delay(REQUEST_CHECK_MILLIS)
            }
        }
    }
}
