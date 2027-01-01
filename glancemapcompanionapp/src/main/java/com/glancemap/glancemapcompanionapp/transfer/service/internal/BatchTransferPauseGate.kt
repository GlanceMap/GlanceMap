package com.glancemap.glancemapcompanionapp.transfer.service.internal

import com.glancemap.glancemapcompanionapp.power.PhoneWorkLocks
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first

/** Holds a batch while the user pauses it. The phone may sleep during a pause, so nothing here polls. */
internal class BatchTransferPauseGate {
    private val paused = MutableStateFlow(false)
    private var workLocks: PhoneWorkLocks? = null

    /** Keeps the phone awake with [locks] while the batch works, from now until [releaseLocks]. */
    @Synchronized
    fun holdWhileWorking(locks: PhoneWorkLocks) {
        workLocks = locks
        if (!paused.value) locks.acquire()
    }

    @Synchronized
    fun releaseLocks() {
        workLocks?.release()
        workLocks = null
    }

    @Synchronized
    fun setPaused(value: Boolean) {
        if (paused.value == value) return
        paused.value = value
        if (value) workLocks?.release() else workLocks?.acquire()
    }

    suspend fun awaitWhilePaused() {
        paused.first { isPaused -> !isPaused }
    }
}
