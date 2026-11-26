package com.glancemap.glancemapcompanionapp.activehike

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.glancemap.shared.transfer.ActiveHikePhase
import com.glancemap.shared.transfer.ActiveHikeSnapshot
import kotlinx.coroutines.delay

private const val REQUEST_CHECK_MILLIS = 5_000L
private const val ACTIVE_REQUEST_INTERVAL_MILLIS = 10_000L
private const val QUIET_REQUEST_INTERVAL_MILLIS = 30_000L

/** Above the watch's own five-second refresh, so a watch that already reports is not asked as well. */
private const val RECENT_UPDATE_MILLIS = 8_000L

/**
 * Whether to ask the watch for its state. Each request wakes the watch, so one that is idle or
 * paused is asked less often than one whose numbers are changing.
 */
internal fun shouldRequestWatchSnapshot(
    snapshot: ActiveHikeSnapshot?,
    millisSinceRequest: Long?,
    nowEpochMillis: Long,
): Boolean {
    val interval =
        when (snapshot?.phase) {
            ActiveHikePhase.IDLE,
            ActiveHikePhase.PAUSED,
            ActiveHikePhase.FINISHED,
            ActiveHikePhase.RECORDING_PAUSED,
            -> QUIET_REQUEST_INTERVAL_MILLIS
            else -> ACTIVE_REQUEST_INTERVAL_MILLIS
        }
    val updatedRecently =
        snapshot != null && nowEpochMillis - snapshot.recordedAtEpochMillis in 0L until RECENT_UPDATE_MILLIS
    return !updatedRecently && (millisSinceRequest == null || millisSinceRequest >= interval)
}

/** Asks the watch for its state only while [isActive] and the app is visible. */
@Composable
internal fun watchRecRequestEffect(
    isActive: () -> Boolean,
    snapshot: ActiveHikeSnapshot?,
    onRequest: () -> Unit,
) {
    val active = isActive()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val latestSnapshot by rememberUpdatedState(snapshot)
    val latestOnRequest by rememberUpdatedState(onRequest)
    LaunchedEffect(active, lifecycle) {
        if (!active) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            var requestedAtMillis: Long? = null
            while (true) {
                val now = System.currentTimeMillis()
                if (shouldRequestWatchSnapshot(latestSnapshot, requestedAtMillis?.let { now - it }, now)) {
                    latestOnRequest()
                    requestedAtMillis = now
                }
                delay(REQUEST_CHECK_MILLIS)
            }
        }
    }
}
