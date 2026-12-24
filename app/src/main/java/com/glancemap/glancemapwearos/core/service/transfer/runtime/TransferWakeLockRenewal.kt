package com.glancemap.glancemapwearos.core.service.transfer.runtime

import android.os.SystemClock

/**
 * Starts a transfer's wake lock time-out again while bytes arrive, so a large map on a slow connection does not lose it
 * half-way. A transfer that stands still still gives it up after the time-out.
 */
internal class TransferWakeLockRenewal(
    private val timeoutMs: Long,
    private val nowMs: () -> Long = SystemClock::elapsedRealtime,
    private val acquire: (Long) -> Unit,
) {
    private var acquiredAtMs = nowMs()

    fun onProgress() {
        val now = nowMs()
        if (now - acquiredAtMs < timeoutMs / 2) return
        acquiredAtMs = now
        acquire(timeoutMs)
    }
}
