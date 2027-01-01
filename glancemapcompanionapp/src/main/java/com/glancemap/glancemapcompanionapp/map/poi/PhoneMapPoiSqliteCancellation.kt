package com.glancemap.glancemapcompanionapp.map.poi

import android.os.CancellationSignal
import kotlinx.coroutines.suspendCancellableCoroutine

/**
 * Runs the blocking SQLite [block] on the calling thread and cancels its [CancellationSignal] as soon as the
 * coroutine is cancelled. Without it a superseded viewport query kept reading the current file for seconds
 * after a pan replaced it, competing with the query that replaced it.
 */
internal suspend fun <T> withSqliteCancellation(block: (CancellationSignal) -> T): T =
    suspendCancellableCoroutine { continuation ->
        val cancellation = CancellationSignal()
        continuation.invokeOnCancellation { cancellation.cancel() }
        continuation.resumeWith(runCatching { block(cancellation) })
    }
