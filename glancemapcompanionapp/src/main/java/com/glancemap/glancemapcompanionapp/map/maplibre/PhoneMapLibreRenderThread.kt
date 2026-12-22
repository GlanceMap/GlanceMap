package com.glancemap.glancemapcompanionapp.map.maplibre

import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull
import org.maplibre.android.maps.MapView

/**
 * Tells whether MapLibre's render thread is free. Reading a source and tearing a map view down both make the UI
 * thread wait for that thread, which a heavy style can hold for 10 seconds or more. [post] puts a task on the
 * render thread's queue, so its answer shows that the thread got through its work. Used on the UI thread only.
 */
internal class PhoneMapLibreRenderThread(
    private val post: (Runnable) -> Unit,
) {
    private var pending: CompletableDeferred<Unit>? = null

    /** False when the thread has not answered within [timeoutMs]; the same question then stays open. */
    suspend fun awaitIdle(timeoutMs: Long): Boolean {
        val answer = pending?.takeUnless { it.isCompleted } ?: ask() ?: return false
        return withTimeoutOrNull(timeoutMs) { answer.await() } != null
    }

    private fun ask(): CompletableDeferred<Unit>? {
        val answer = CompletableDeferred<Unit>()
        if (runCatching { post(Runnable { answer.complete(Unit) }) }.isFailure) return null
        pending = answer
        return answer
    }
}

internal fun MapView.phoneMapLibreRenderThread(): PhoneMapLibreRenderThread {
    val main = Handler(Looper.getMainLooper())
    return PhoneMapLibreRenderThread { answer ->
        check(!isDestroyed) { "The map view is destroyed" }
        queueEvent { main.post(answer) }
    }
}
