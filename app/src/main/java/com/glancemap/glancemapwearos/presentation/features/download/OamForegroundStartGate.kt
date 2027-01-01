package com.glancemap.glancemapwearos.presentation.features.download

/**
 * Orders a stop behind the foreground starts that [OamDownloadForegroundService] has not handled yet. Android closes
 * the app when a service is stopped after `startForegroundService` but before it called `startForeground`, which a
 * bundle refresh that ends or is paused right after it started could cause.
 */
internal class OamForegroundStartGate {
    private var pendingStarts = 0
    private var waitingStop: (() -> Unit)? = null

    /** A new start replaces a stop that is still waiting: the service is wanted again. */
    @Synchronized
    fun startRequested() {
        pendingStarts++
        waitingStop = null
    }

    /** Android refused the request itself, so the service will never see it. */
    @Synchronized
    fun startNotSent() {
        if (pendingStarts > 0) pendingStarts--
    }

    /** True when the service may be stopped now; otherwise [afterStop] is kept until the last start was handled. */
    @Synchronized
    fun mayStopNow(afterStop: () -> Unit): Boolean {
        if (pendingStarts == 0) return true
        waitingStop = afterStop
        return false
    }

    /** The service handled one start. Returns what to run after stopping, or null to keep running. */
    @Synchronized
    fun startHandled(): (() -> Unit)? {
        if (pendingStarts > 0) pendingStarts--
        return if (pendingStarts == 0) takeWaitingStop() else null
    }

    /** A destroyed service handles no more of its starts, so a later stop must not wait for them. */
    @Synchronized
    fun serviceDestroyed(): (() -> Unit)? {
        pendingStarts = 0
        return takeWaitingStop()
    }

    private fun takeWaitingStop(): (() -> Unit)? = waitingStop.also { waitingStop = null }
}
