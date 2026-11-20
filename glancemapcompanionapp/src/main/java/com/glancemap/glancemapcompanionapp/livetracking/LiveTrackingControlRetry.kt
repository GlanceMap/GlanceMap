package com.glancemap.glancemapcompanionapp.livetracking

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.ReceiveChannel
import kotlinx.coroutines.delay

// Retry ordinary failures without swallowing cancellation.
@Suppress("TooGenericExceptionCaught", "NestedBlockDepth")
internal suspend fun runLiveTrackingControlRetry(
    signals: ReceiveChannel<Unit>,
    retryDelayMillis: Long,
    hasPending: () -> Boolean,
    retry: suspend () -> Unit,
    onFailure: (Exception) -> Unit = {},
) {
    while (!signals.receiveCatching().isClosed) {
        while (pendingControlsSafely(hasPending, onFailure)) {
            delay(retryDelayMillis)
            if (!pendingControlsSafely(hasPending, onFailure)) break
            try {
                retry()
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                onFailure(error)
            }
        }
    }
}

@Suppress("TooGenericExceptionCaught") // An unreadable pending queue must remain eligible for retry.
private fun pendingControlsSafely(
    hasPending: () -> Boolean,
    onFailure: (Exception) -> Unit,
): Boolean =
    try {
        hasPending()
    } catch (error: CancellationException) {
        throw error
    } catch (error: Exception) {
        onFailure(error)
        true
    }
