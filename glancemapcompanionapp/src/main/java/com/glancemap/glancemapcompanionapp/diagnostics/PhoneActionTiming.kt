package com.glancemap.glancemapcompanionapp.diagnostics

import android.os.SystemClock
import kotlin.coroutines.cancellation.CancellationException

internal const val PHONE_ACTION_TAG = "PhoneAction"

/**
 * Times a user action (rename, delete, move) for the debug capture: one `event=action name=… duration_ms=…
 * result=ok|failed|cancelled` line from start to saved and refreshed. [name] is a fixed token; file and route
 * names are never logged. Without a capture it only runs [block].
 */
internal suspend inline fun <T> timedPhoneAction(
    name: String,
    crossinline block: suspend () -> T,
): T {
    if (!PhonePerformanceTelemetry.isCollecting()) return block()
    val startedAt = SystemClock.elapsedRealtime()
    var result = "failed"
    try {
        return block().also { result = "ok" }
    } catch (cancelled: CancellationException) {
        result = "cancelled"
        throw cancelled
    } finally {
        PhoneDebugCapture.log(
            PHONE_ACTION_TAG,
            "event=action name=$name duration_ms=${SystemClock.elapsedRealtime() - startedAt} result=$result",
        )
    }
}
