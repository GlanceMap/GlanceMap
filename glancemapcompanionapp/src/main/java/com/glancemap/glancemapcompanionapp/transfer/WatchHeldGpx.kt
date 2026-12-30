package com.glancemap.glancemapcompanionapp.transfer

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged

/**
 * The checksums of the GPX files each watch is known to hold, kept between app starts, so the Library can mark them
 * while the watch is out of reach. A list from a watch replaces what was known of it, and a file it sends by itself
 * is added. A watch not heard from for [FORGET_AFTER_MS] is forgotten, as when it was replaced by another one.
 */
internal class WatchHeldGpx(
    private val preferences: SharedPreferences,
    private val currentTimeMillis: () -> Long = System::currentTimeMillis,
) {
    constructor(context: Context) : this(
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE),
    )

    /** Lower-case SHA-256 of every GPX held by a watch, now and after every change. */
    val changes: Flow<Set<String>> =
        callbackFlow {
            val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> trySend(load()) }
            preferences.registerOnSharedPreferenceChangeListener(listener)
            trySend(load())
            awaitClose { preferences.unregisterOnSharedPreferenceChangeListener(listener) }
        }.distinctUntilChanged()

    fun load(): Set<String> {
        val oldest = currentTimeMillis() - FORGET_AFTER_MS
        return preferences.all.keys
            .filter { it.startsWith(HEARD_PREFIX) && preferences.getLong(it, 0L) >= oldest }
            .flatMapTo(HashSet()) { heldBy(it.removePrefix(HEARD_PREFIX)) }
    }

    /** The watch listed everything it holds. */
    fun listed(
        watchId: String,
        shas: Set<String>,
    ) = synchronized(lock) { save(watchId, shas) }

    /** The watch sent this file, so it holds it too. */
    fun received(
        watchId: String,
        sha256: String,
    ) = synchronized(lock) { save(watchId, heldBy(watchId) + sha256) }

    private fun heldBy(watch: String): Set<String> = preferences.getStringSet(HELD_PREFIX + watch, null).orEmpty()

    private fun save(
        watchId: String,
        shas: Set<String>,
    ) {
        preferences
            .edit()
            .putStringSet(HELD_PREFIX + watchId, shas.mapTo(HashSet(), String::lowercase))
            .putLong(HEARD_PREFIX + watchId, currentTimeMillis())
            .apply()
    }

    internal companion object {
        const val FORGET_AFTER_MS = 30L * 24 * 60 * 60 * 1000
        private const val PREFS = "watch_held_gpx"
        private const val HELD_PREFIX = "held:"
        private const val HEARD_PREFIX = "heard:"

        /** The Library and the service that receives files write through instances of their own. */
        private val lock = Any()
    }
}
