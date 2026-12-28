package com.glancemap.glancemapcompanionapp.library

import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxSettings
import com.glancemap.glancemapcompanionapp.map.settings.PhoneGeneralSettings
import com.glancemap.glancemapcompanionapp.routes.RouteLibraryRoute
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File

/**
 * Keeps the Library's GPX summaries for the life of the process, so going back to the Library does not
 * re-read every received GPX or re-profile every folder track. Entries are keyed by [PhoneLibrarySummaryKey],
 * so a changed or new file is still summarised; a change of settings starts again from empty.
 */
internal class PhoneLibraryGpxSummaryStore {
    private class Snapshot(
        val settings: Pair<PhoneMapGpxSettings, PhoneGeneralSettings>,
        val summaries: Map<PhoneLibrarySummaryKey, PhoneLibraryGpxSummary?>,
    )

    private val mutex = Mutex()
    private val cache = mutableMapOf<PhoneLibrarySummaryKey, PhoneLibraryGpxSummary?>()
    private var cacheSettings: Pair<PhoneMapGpxSettings, PhoneGeneralSettings>? = null

    @Volatile
    private var snapshot: Snapshot? = null

    /** The summaries already known for [keys] under these settings, to show at once without recalculating. */
    fun known(
        keys: List<PhoneLibrarySummaryKey>,
        gpxSettings: PhoneMapGpxSettings,
        generalSettings: PhoneGeneralSettings,
    ): Map<String, PhoneLibraryGpxSummary?> {
        val current = snapshot?.takeIf { it.settings == gpxSettings to generalSettings } ?: return emptyMap()
        return keys.filter(current.summaries::containsKey).associate { it.itemKey to current.summaries[it] }
    }

    /**
     * Summaries for [inputs], calculating only the ones not already known under these settings. [routeFile] finds
     * a saved route's GPX, read only for an estimate in the other activity.
     */
    suspend fun summaries(
        inputs: List<Pair<PhoneLibrarySummaryKey, PhoneLibraryItem>>,
        gpxSettings: PhoneMapGpxSettings,
        generalSettings: PhoneGeneralSettings,
        routeFile: (RouteLibraryRoute) -> File? = { null },
    ): Map<String, PhoneLibraryGpxSummary?> =
        withCache(gpxSettings, generalSettings) { settings ->
            calculatePhoneLibrarySummaries(inputs, cache, settings, routeFile)
        }

    /**
     * The summary of one item, for its card on the map. Unlike [summaries], which forgets what the Library no
     * longer lists, this keeps every other entry, so the next Library visit reads nothing again.
     */
    suspend fun summary(
        input: Pair<PhoneLibrarySummaryKey, PhoneLibraryItem>,
        gpxSettings: PhoneMapGpxSettings,
        generalSettings: PhoneGeneralSettings,
        routeFile: (RouteLibraryRoute) -> File? = { null },
    ): PhoneLibraryGpxSummary? =
        withCache(gpxSettings, generalSettings) { settings ->
            val (key, _) = input
            val own = cache.filterKeys { it == key }.toMutableMap()
            calculatePhoneLibrarySummaries(listOf(input), own, settings, routeFile)
            cache += own
            own[key]
        }

    /** Runs [calculate] alone on the cache, emptied first when the settings changed, and publishes the result. */
    private suspend fun <T> withCache(
        gpxSettings: PhoneMapGpxSettings,
        generalSettings: PhoneGeneralSettings,
        calculate: suspend (PhoneLibrarySummarySettings) -> T,
    ): T =
        mutex.withLock {
            val settings = gpxSettings to generalSettings
            if (cacheSettings != settings) {
                cache.clear()
                cacheSettings = settings
            }
            try {
                calculate(PhoneLibrarySummarySettings(gpxSettings, generalSettings))
            } finally {
                snapshot = Snapshot(settings, cache.toMap())
            }
        }

    companion object {
        val shared = PhoneLibraryGpxSummaryStore()
    }
}
