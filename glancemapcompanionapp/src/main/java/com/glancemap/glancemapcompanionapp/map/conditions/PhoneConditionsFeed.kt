package com.glancemap.glancemapcompanionapp.map.conditions

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/**
 * The newest image time one provider offers, and when to ask for it again. Times come from
 * [elapsedMillis], which only moves forward.
 */
internal class PhoneConditionsFeed<T : Any>(
    private val refreshMillis: Long,
    private val elapsedMillis: () -> Long,
    private val download: suspend () -> T?,
) {
    /** The last successful answer. A later failure keeps it; its own age limit still applies. */
    var latest: T? = null
        private set
    var failed = false
        private set
    private var dueAtMillis: Long? = null

    val millisUntilDue: Long
        get() = dueAtMillis?.let { (it - elapsedMillis()).coerceAtLeast(0L) } ?: 0L

    /** The next time is set after the download, so one that is cancelled stays due. */
    suspend fun refreshIfDue() {
        if (millisUntilDue > 0L) return
        val answer = download()
        currentCoroutineContext().ensureActive()
        if (answer != null) latest = answer
        failed = answer == null
        dueAtMillis = elapsedMillis() + if (failed) CONDITIONS_RETRY_MILLIS else refreshMillis
    }
}

/** The National Weather Service asks clients to wait at least a minute before trying again. */
internal const val CONDITIONS_RETRY_MILLIS = 60_000L
