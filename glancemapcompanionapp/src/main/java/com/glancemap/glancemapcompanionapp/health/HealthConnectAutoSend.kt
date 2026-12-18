package com.glancemap.glancemapcompanionapp.health

import android.content.Context
import com.glancemap.glancemapcompanionapp.diagnostics.captureErrorClass
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant

private const val MAX_PENDING_SENDS = 50

/** The GPX of a stored recording and the name it has in the Library. */
internal sealed interface StoredHealthRecording {
    class Found(
        val gpx: ByteArray,
        val title: String,
    ) : StoredHealthRecording

    data object Deleted : StoredHealthRecording

    /** The Library cannot be read now, for example because its SD card is out. */
    data object Unavailable : StoredHealthRecording
}

internal interface HealthSendDestination {
    suspend fun canWrite(): Boolean

    suspend fun send(
        file: HealthActivityFile,
        title: String,
    ): HealthShareResult
}

/**
 * Sends new recordings to Health Connect while the user has the switch on. It is the only owner of the switch and
 * the pending sends, and runs apart from saving: it hears of a recording once that is stored, and reads the stored GPX.
 */
internal class HealthConnectAutoSend(
    private val store: HealthConnectAutoSendStore,
    private val recording: suspend (routeId: String) -> StoredHealthRecording,
    private val destination: HealthSendDestination,
    /** Asks for [sendPending] to run soon, also when the app is closed. */
    private val schedule: () -> Unit,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val sendLock = Mutex()
    val state: StateFlow<HealthAutoSendState> = store.state

    /** Turning on starts from now: recordings finished earlier are never sent, also after turning off and on. */
    fun setEnabled(enabled: Boolean) {
        store.update { current ->
            if (enabled == current.isEnabled) {
                current
            } else {
                HealthAutoSendState(enabledSinceMillis = now().takeIf { enabled }, asked = current.asked || enabled)
            }
        }
    }

    /** True once, for the question after the first connection. */
    fun takeQuestion(): Boolean {
        val due = state.value.run { !asked && !isEnabled }
        store.update { it.copy(asked = true) }
        return due
    }

    fun failureShown() = store.update { it.copy(failureToShow = false) }

    fun onRecordingStored(
        routeId: String,
        fromWatch: Boolean,
    ) {
        if (!state.value.isEnabled) return
        val added = PendingHealthSend(routeId, fromWatch, queuedAtMillis = now())
        store.update { current ->
            val others = current.pending.filterNot { it.routeId == routeId }
            if (current.isEnabled) current.copy(pending = (others + added).takeLast(MAX_PENDING_SENDS)) else current
        }
        schedule()
    }

    /** Called when the app opens and when access was given. */
    fun retry() {
        if (dueSends().isNotEmpty()) schedule()
    }

    suspend fun sendPending() =
        sendLock.withLock {
            val due = dueSends()
            when {
                due.isEmpty() -> Unit
                destination.canWrite() -> due.forEach { sendOne(it) }
                else -> HealthConnectDiagnostics.automatic("waiting", "reason=no_access pending=${due.size}")
            }
        }

    private fun dueSends(): List<PendingHealthSend> =
        state.value
            .takeIf { it.isEnabled }
            ?.pending
            .orEmpty()
            .filter { now() - it.lastAttemptMillis !in 0 until HEALTH_SEND_RETRY_GAP_MILLIS }

    private suspend fun sendOne(pending: PendingHealthSend) {
        val enabledSince = state.value.enabledSinceMillis
        if (enabledSince == null || pending !in state.value.pending) return
        val outcome =
            when {
                now() - pending.queuedAtMillis > HEALTH_SEND_MAX_AGE_MILLIS -> HealthSendOutcome.Skipped("expired")
                // Every earlier try ended with the app, so this file is not read again.
                pending.attempts >= HEALTH_SEND_MAX_ATTEMPTS -> HealthSendOutcome.Failed
                else -> {
                    val tried = pending.copy(attempts = pending.attempts + 1, lastAttemptMillis = now())
                    store.update { it.withPending(tried) }
                    if (pending.attempts > 0) {
                        HealthConnectDiagnostics.automatic("retried", "attempt=${pending.attempts + 1}")
                    }
                    attempt(pending, Instant.ofEpochMilli(enabledSince))
                }
            }
        if (outcome is HealthSendOutcome.Skipped) {
            HealthConnectDiagnostics.automatic("skipped", "reason=${outcome.reason}")
        }
        val left = outcome.leftAfter(pending)
        if (left == HealthSendOutcome.Failed) HealthConnectDiagnostics.automatic("gave_up")
        store.update { it.after(pending, left) }
    }

    @Suppress("TooGenericExceptionCaught") // Any failure only leaves the recording unsent; its type is logged.
    private suspend fun attempt(
        pending: PendingHealthSend,
        enabledSince: Instant,
    ): HealthSendOutcome =
        try {
            when (val stored = recording(pending.routeId)) {
                StoredHealthRecording.Deleted -> HealthSendOutcome.Skipped("deleted")
                StoredHealthRecording.Unavailable -> HealthSendOutcome.Waiting
                is StoredHealthRecording.Found -> send(stored, pending.fromWatch, enabledSince)
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            HealthConnectDiagnostics.failed(HealthSendTrigger.AUTOMATIC, captureErrorClass(error))
            HealthSendOutcome.Retry
        }

    private suspend fun send(
        stored: StoredHealthRecording.Found,
        fromWatch: Boolean,
        enabledSince: Instant,
    ): HealthSendOutcome {
        val file = readHealthActivityFile(stored.gpx)
        return when {
            file != null ->
                file.reasonToSkip(fromWatch, enabledSince)?.let(HealthSendOutcome::Skipped)
                    ?: destination.send(file, stored.title).outcome()
            // Without times a watch recording cannot be told from an old one.
            fromWatch -> HealthSendOutcome.Skipped("no_times")
            else -> HealthSendOutcome.Failed
        }
    }

    companion object {
        private const val PREFERENCES_NAME = "health_connect_auto_send"

        @Volatile
        private var instance: HealthConnectAutoSend? = null

        fun get(context: Context): HealthConnectAutoSend =
            instance ?: synchronized(this) {
                instance ?: create(context.applicationContext).also { instance = it }
            }

        private fun create(context: Context) =
            HealthConnectAutoSend(
                store =
                    HealthConnectAutoSendStore(
                        context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE),
                    ),
                recording = { routeId -> storedHealthRecording(context, routeId) },
                destination = HealthConnectDestination(context),
                schedule = { HealthConnectAutoSendWorker.enqueue(context) },
            )
    }
}
