package com.glancemap.glancemapcompanionapp.health

import android.content.SharedPreferences
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** A stored recording that still has to be sent. */
internal data class PendingHealthSend(
    val routeId: String,
    /** A watch recording can arrive long after it was made, so its own times decide whether it is new. */
    val fromWatch: Boolean,
    val queuedAtMillis: Long,
    val attempts: Int = 0,
    val lastAttemptMillis: Long = 0L,
)

internal data class HealthAutoSendState(
    /** When the switch was last turned on; null while it is off. */
    val enabledSinceMillis: Long? = null,
    val pending: List<PendingHealthSend> = emptyList(),
    /** What the last recording sent has that Health Connect does not allow. */
    val notSent: List<HealthDataType> = emptyList(),
    /** The last recording tried could not be sent. */
    val lastFailed: Boolean = false,
    /** A failure the user has not been told about yet. */
    val failureToShow: Boolean = false,
    /** The question after the first connection was shown. */
    val asked: Boolean = false,
) {
    val isEnabled: Boolean
        get() = enabledSinceMillis != null
}

/** Keeps the switch and the pending sends. It holds Library ids only: no places, times of an activity or titles. */
internal class HealthConnectAutoSendStore(
    private val preferences: SharedPreferences,
) {
    private val lock = Any()
    private val mutableState = MutableStateFlow(read())
    val state: StateFlow<HealthAutoSendState> = mutableState.asStateFlow()

    fun update(change: (HealthAutoSendState) -> HealthAutoSendState) {
        synchronized(lock) {
            val next = change(mutableState.value)
            if (next == mutableState.value) return
            write(next)
            mutableState.value = next
        }
    }

    private fun read(): HealthAutoSendState {
        val notSent = preferences.getStringSet(KEY_NOT_SENT, null).orEmpty()
        return HealthAutoSendState(
            enabledSinceMillis =
                preferences.getLong(KEY_ENABLED_SINCE, 0L).takeIf { preferences.contains(KEY_ENABLED_SINCE) },
            pending =
                preferences
                    .getString(KEY_PENDING, null)
                    .orEmpty()
                    .lines()
                    .mapNotNull(::pendingFrom),
            notSent = HealthDataType.entries.filter { it.name in notSent },
            lastFailed = preferences.getBoolean(KEY_LAST_FAILED, false),
            failureToShow = preferences.getBoolean(KEY_FAILURE_TO_SHOW, false),
            asked = preferences.getBoolean(KEY_ASKED, false),
        )
    }

    private fun write(state: HealthAutoSendState) {
        preferences.edit {
            val enabledSince = state.enabledSinceMillis
            if (enabledSince == null) {
                remove(KEY_ENABLED_SINCE)
            } else {
                putLong(KEY_ENABLED_SINCE, enabledSince)
            }
            putString(KEY_PENDING, state.pending.joinToString("\n") { it.toLine() })
            putStringSet(KEY_NOT_SENT, state.notSent.mapTo(mutableSetOf()) { it.name })
            putBoolean(KEY_LAST_FAILED, state.lastFailed)
            putBoolean(KEY_FAILURE_TO_SHOW, state.failureToShow)
            putBoolean(KEY_ASKED, state.asked)
        }
    }

    private fun PendingHealthSend.toLine(): String {
        val fields = listOf(queuedAtMillis, attempts, lastAttemptMillis, fromWatch, routeId)
        return fields.joinToString(SEPARATOR)
    }

    /** Null for a line that is not complete; that send is then forgotten. */
    private fun pendingFrom(line: String): PendingHealthSend? {
        val parts = line.split(SEPARATOR, limit = FIELD_COUNT)
        val numbers = parts.take(NUMBER_COUNT).mapNotNull(String::toLongOrNull)
        if (parts.size != FIELD_COUNT || numbers.size != NUMBER_COUNT) return null
        val (queuedAt, attempts, lastAttempt) = numbers
        return PendingHealthSend(
            routeId = parts.last(),
            fromWatch = parts[NUMBER_COUNT].toBoolean(),
            queuedAtMillis = queuedAt,
            attempts = attempts.toInt(),
            lastAttemptMillis = lastAttempt,
        )
    }

    private companion object {
        const val SEPARATOR = "|"
        const val NUMBER_COUNT = 3
        const val FIELD_COUNT = 5
        const val KEY_ENABLED_SINCE = "enabled_since"
        const val KEY_PENDING = "pending"
        const val KEY_NOT_SENT = "not_sent"
        const val KEY_LAST_FAILED = "last_failed"
        const val KEY_FAILURE_TO_SHOW = "failure_to_show"
        const val KEY_ASKED = "asked"
    }
}
