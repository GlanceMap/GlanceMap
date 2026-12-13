package com.glancemap.glancemapwearos.presentation.features.recording

import com.glancemap.glancemapwearos.core.service.diagnostics.DebugTelemetry
import com.glancemap.glancemapwearos.core.service.diagnostics.RecordingScreenOffActivity
import com.glancemap.glancemapwearos.core.service.diagnostics.RecordingScreenOffDiagnostics
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal const val RECORDING_DRAFT_PERSIST_INTERVAL_MS = 60_000L

/**
 * Owns when the crash-recovery draft is written: immediately on lifecycle events, at most once per
 * [RECORDING_DRAFT_PERSIST_INTERVAL_MS] for new points, and under one lock shared with draft clears
 * so a late write can never resurrect a draft that save or discard already removed.
 */
internal class RecordingDraftPersistScheduler(
    private val scope: CoroutineScope,
    private val draftStore: TraceRecordingDraftStore,
    private val elapsedRealtimeMillis: () -> Long,
    private val currentState: () -> TraceRecordingUiState,
    private val lastUiAction: () -> String?,
) {
    private val mutex = Mutex()
    private var pendingJob: Job? = null
    private var lastPersistElapsedMs = Long.MIN_VALUE

    /** Writes the current state now, replacing any throttled write still waiting. */
    fun persistNow(reason: String) {
        cancelPending()
        val state = currentState()
        lastPersistElapsedMs = elapsedRealtimeMillis()
        scope.launch {
            persist(state = state, reason = reason)
        }
    }

    /** Writes the latest state once the throttle interval since the last write has passed. */
    fun schedulePointBatch() {
        if (pendingJob?.isActive == true) return
        val nowElapsedMs = elapsedRealtimeMillis()
        val elapsedSincePersist =
            if (lastPersistElapsedMs == Long.MIN_VALUE) {
                RECORDING_DRAFT_PERSIST_INTERVAL_MS
            } else {
                (nowElapsedMs - lastPersistElapsedMs).coerceAtLeast(0L)
            }
        val delayMillis = (RECORDING_DRAFT_PERSIST_INTERVAL_MS - elapsedSincePersist).coerceAtLeast(0L)
        pendingJob =
            scope.launch {
                delay(delayMillis)
                val latestState = currentState()
                lastPersistElapsedMs = elapsedRealtimeMillis()
                persist(state = latestState, reason = "point_batch")
                pendingJob = null
            }
    }

    fun cancelPending() {
        pendingJob?.cancel()
        pendingJob = null
    }

    /** Forgets the throttle so the first point batch of a new session writes at once. */
    fun reset() {
        cancelPending()
        lastPersistElapsedMs = Long.MIN_VALUE
    }

    fun clearAsync(reason: String) {
        cancelPending()
        scope.launch {
            mutex.withLock {
                runCatching { draftStore.clear() }
                    .onFailure { error ->
                        DebugTelemetry.log(
                            "TraceRecording",
                            "event=draft_clear_failure reason=$reason error=${sanitizeTelemetryValue(
                                error.javaClass.simpleName,
                            )}",
                        )
                    }
            }
        }
    }

    /** Clears after a successful GPX save; a failure propagates to the caller as before. */
    suspend fun clearAfterSave() {
        mutex.withLock { draftStore.clear() }
    }

    private suspend fun persist(
        state: TraceRecordingUiState,
        reason: String,
    ) {
        if (!state.active || state.saving) return
        mutex.withLock {
            val draftPersistStartedAtElapsedMs =
                RecordingScreenOffDiagnostics.start()
            runCatching {
                draftStore.save(
                    state = state,
                    lastUiAction = lastUiAction(),
                )
            }.onSuccess { stats ->
                RecordingScreenOffDiagnostics.recordDraftPersist(
                    jsonBytesWritten = stats.jsonBytesWritten.toLong(),
                    gpxBytesWritten = stats.gpxBytesWritten.toLong(),
                    pointCount = stats.pointCount,
                )
            }.onFailure { error ->
                DebugTelemetry.log(
                    "TraceRecording",
                    "event=draft_failure reason=$reason error=${sanitizeTelemetryValue(error.javaClass.simpleName)}",
                )
            }
            RecordingScreenOffDiagnostics.stop(
                activity = RecordingScreenOffActivity.DRAFT_PERSIST,
                startedAtElapsedMs = draftPersistStartedAtElapsedMs,
            )
        }
    }
}
