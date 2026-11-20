package com.glancemap.glancemapcompanionapp.livetracking

import android.content.Context
import java.io.File

internal const val LIVE_TRACKING_POSITION_QUEUE_MAX_SIZE = 500

internal data class LiveTrackingPositionQueueAppendResult(
    val updates: List<ArkluzLocationUpdate>,
    val droppedOldestCount: Int,
) {
    val queueSize: Int get() = updates.size
}

internal fun appendLiveTrackingPosition(
    queuedUpdates: List<ArkluzLocationUpdate>,
    update: ArkluzLocationUpdate,
): LiveTrackingPositionQueueAppendResult {
    val combined = queuedUpdates + update.asStoredGpsPoint()
    val droppedOldestCount = (combined.size - LIVE_TRACKING_POSITION_QUEUE_MAX_SIZE).coerceAtLeast(0)
    return LiveTrackingPositionQueueAppendResult(
        updates = combined.takeLast(LIVE_TRACKING_POSITION_QUEUE_MAX_SIZE),
        droppedOldestCount = droppedOldestCount,
    )
}

internal object LiveTrackingPositionQueue {
    private const val PREFS_NAME = "arkluz_live_tracking_position_queue"
    private val lock = Any()
    private var currentFile: File? = null
    private var currentStore: LiveTrackingPositionJournal? = null

    fun enqueue(
        context: Context,
        update: ArkluzLocationUpdate,
    ): Int = synchronized(lock) { store(context).enqueue(update.asStoredGpsPoint()) }

    fun load(context: Context): List<ArkluzLocationUpdate> = synchronized(lock) { store(context).load() }

    fun count(context: Context): Int = synchronized(lock) { store(context).validCount() }

    fun findById(
        context: Context,
        id: String,
    ): ArkluzLocationUpdate? = synchronized(lock) { store(context).findById(id) }

    fun findSameFix(
        context: Context,
        update: ArkluzLocationUpdate,
    ): ArkluzLocationUpdate? = synchronized(lock) { store(context).findSameFix(update) }

    fun firstMatching(
        context: Context,
        predicate: (ArkluzLocationUpdate) -> Boolean,
    ): ArkluzLocationUpdate? = synchronized(lock) { store(context).firstMatching(predicate) }

    fun acknowledge(
        context: Context,
        update: ArkluzLocationUpdate,
    ): Int = synchronized(lock) { store(context).acknowledge(update) }

    fun markTransmissionFailed(
        context: Context,
        update: ArkluzLocationUpdate,
    ) = synchronized(lock) { store(context).markTransmissionFailed(update) }

    private fun store(context: Context): LiveTrackingPositionJournal {
        val app = context.applicationContext
        val file = File(app.filesDir, "live-tracking/position-queue.journal")
        if (currentFile != file || currentStore == null) {
            currentFile = file
            currentStore =
                LiveTrackingPositionJournal(file) {
                    app.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getString("queue", "[]").orEmpty()
                }
        }
        return requireNotNull(currentStore)
    }
}
