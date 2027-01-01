package com.glancemap.glancemapcompanionapp.map.offline.bundle

import android.content.Context
import android.content.SharedPreferences
import java.io.File
import java.util.Locale

/**
 * Elevation tiles and routing files the download servers answered 404 for. A tile missing at a source is missing
 * for every map, so the memory is shared by all maps, kept per elevation source, and also covers single maps that
 * keep no bundle record. Installed bundles still keep their own lists; both are read together.
 *
 * A file is forgotten once it is downloaded; until then it is only requested again when the user asks to retry.
 */
internal class PhoneOfflineUnavailableTiles(
    private val preferences: SharedPreferences,
    private val bundles: () -> List<PhoneInstalledBundle> = { emptyList() },
) {
    fun dem(source: PhoneOfflineDemSource): Set<String> =
        read(demKey(source)) +
            bundles()
                .filter { it.demSource == source }
                .flatMap { bundle -> bundle.unavailableDemTileIds.map { it.uppercase(Locale.ROOT) } }

    fun routing(): Set<String> =
        read(ROUTING_KEY) +
            bundles().flatMap { bundle -> bundle.unavailableRoutingFileNames.map { File(it).name } }

    /** Remembers [unavailable] tiles of [source] and forgets [available] ones. */
    fun updateDem(
        source: PhoneOfflineDemSource,
        unavailable: Collection<String>,
        available: Collection<String>,
    ) {
        update(
            demKey(source),
            unavailable.map { it.uppercase(Locale.ROOT) },
            available.map { it.uppercase(Locale.ROOT) },
        )
    }

    fun updateRouting(
        unavailable: Collection<String>,
        available: Collection<String>,
    ) {
        update(ROUTING_KEY, unavailable.map { File(it).name }, available.map { File(it).name })
    }

    @Synchronized
    private fun update(
        key: String,
        unavailable: Collection<String>,
        available: Collection<String>,
    ) {
        val current = read(key)
        val next = current + unavailable - available.toSet()
        if (next != current) preferences.edit().putStringSet(key, next).apply()
    }

    private fun read(key: String): Set<String> = preferences.getStringSet(key, emptySet()).orEmpty().toSet()

    companion object {
        private const val PREFERENCES_NAME = "phone_offline_unavailable_tiles"
        private const val ROUTING_KEY = "routing"

        private fun demKey(source: PhoneOfflineDemSource): String = "dem.${source.id}"

        fun create(
            context: Context,
            bundleStore: PhoneOfflineBundleStore = PhoneOfflineBundleStore(context),
        ): PhoneOfflineUnavailableTiles =
            PhoneOfflineUnavailableTiles(
                context.applicationContext.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE),
                bundleStore::list,
            )
    }
}

/** Tiles a run skips as unavailable: none when the user asked to try them again. */
internal fun phoneOfflineSkippedUnavailable(
    known: List<String>,
    remembered: Set<String>,
    expected: List<String>,
    available: List<String>,
    retry: Boolean,
): List<String> =
    if (retry) {
        emptyList()
    } else {
        (known + remembered.filter { it in expected && it !in available }).distinct()
    }
