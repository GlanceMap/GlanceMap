package com.glancemap.glancemapcompanionapp.library

import android.text.format.Formatter
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxSettings
import com.glancemap.glancemapcompanionapp.map.settings.PhoneGeneralSettings
import com.glancemap.glancemapcompanionapp.routes.CompanionGpxRouteParser
import com.glancemap.glancemapcompanionapp.routes.ParsedCompanionRoute
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext
import kotlin.math.roundToInt

@Composable
internal fun rememberPhoneLibraryGpxSummaries(
    sourceItems: List<PhoneLibraryItem>,
    gpxSettings: PhoneMapGpxSettings,
    generalSettings: PhoneGeneralSettings,
): List<PhoneLibraryItem> {
    val summaryCache =
        remember(gpxSettings, generalSettings) {
            mutableMapOf<PhoneLibrarySummaryKey, PhoneLibraryGpxSummary?>()
        }
    // Small keys keep comparisons cheap however long the tracks are, and ignore map visibility.
    val summarySources = sourceItems.mapNotNull { item -> item.summaryKey()?.let { key -> key to item } }
    val summaryKeys = summarySources.map { (key, _) -> key }
    val summaryMutex = remember(gpxSettings, generalSettings) { Mutex() }
    val summaries by produceState(
        initialValue = emptyMap<String, PhoneLibraryGpxSummary?>(),
        summaryKeys,
        gpxSettings,
        generalSettings,
    ) {
        // Keep the summaries already shown while recalculating, so rows do not flash their fallback.
        val shownKeys = summaryKeys.mapTo(HashSet(), PhoneLibrarySummaryKey::itemKey)
        value = value.filterKeys { it in shownKeys }
        // One update, so a distance or ascent sort reorders once instead of per file.
        value =
            withContext(Dispatchers.IO) {
                summaryMutex.withLock {
                    calculatePhoneLibrarySummaries(summarySources, summaryCache, gpxSettings, generalSettings)
                }
            }
    }
    val items =
        remember(sourceItems, summaries) {
            sourceItems.map { item ->
                val summary = summaries[item.key]
                when (item) {
                    is PhoneLibraryItem.FolderGpx -> item.copy(summary = summary)
                    is PhoneLibraryItem.ReceivedGpx -> item.copy(summary = summary)
                    else -> item
                }
            }
        }
    return items
}

/**
 * Identifies a summary source without its points: a folder GPX by point count, end points and recording
 * statistics, a received file by name, size and modification time.
 */
internal data class PhoneLibrarySummaryKey(
    val itemKey: String,
    val fingerprint: String,
)

internal fun PhoneLibraryItem.summaryKey(): PhoneLibrarySummaryKey? =
    when (this) {
        is PhoneLibraryItem.FolderGpx -> {
            val points = item.track.points
            val ends = "${points.firstOrNull().hashCode()}:${points.lastOrNull().hashCode()}"
            PhoneLibrarySummaryKey(key, "${points.size}:$ends:${item.activityStatistics.hashCode()}")
        }
        is PhoneLibraryItem.ReceivedGpx -> PhoneLibrarySummaryKey(key, exportId)
        else -> null
    }

internal suspend fun calculatePhoneLibrarySummaries(
    inputs: List<Pair<PhoneLibrarySummaryKey, PhoneLibraryItem>>,
    cache: MutableMap<PhoneLibrarySummaryKey, PhoneLibraryGpxSummary?>,
    gpxSettings: PhoneMapGpxSettings,
    generalSettings: PhoneGeneralSettings,
    onSummary: suspend (String, PhoneLibraryGpxSummary?) -> Unit = { _, _ -> },
): Map<String, PhoneLibraryGpxSummary?> {
    cache.keys.retainAll(inputs.mapTo(HashSet()) { (key, _) -> key })
    inputs.forEach { (key, source) ->
        coroutineContext.ensureActive()
        if (!cache.containsKey(key)) {
            val parsed =
                when (source) {
                    is PhoneLibraryItem.FolderGpx ->
                        ParsedCompanionRoute(
                            null,
                            source.item.track.points,
                            emptyList(),
                            source.item.activityStatistics,
                        )
                    is PhoneLibraryItem.ReceivedGpx ->
                        runCatching {
                            source.file.inputStream().use(CompanionGpxRouteParser::parse)
                        }.getOrNull()
                    else -> null
                }
            cache[key] =
                parsed?.let {
                    phoneLibraryGpxSummary(it, gpxSettings, generalSettings)
                }
        }
        onSummary(key.itemKey, cache[key])
    }
    return inputs.associate { (key, _) -> key.itemKey to cache[key] }
}

@Composable
internal fun libraryFolderSummary(item: PhoneLibraryItem.FolderGpx): String =
    item.summary?.let { libraryCalculatedSummary(it) }
        ?: stringResource(R.string.library_folder_gpx_summary, item.item.track.points.size)

@Composable
internal fun libraryReceivedSummary(item: PhoneLibraryItem.ReceivedGpx): String =
    item.summary?.let { libraryCalculatedSummary(it) }
        ?: stringResource(
            R.string.library_received_summary,
            Formatter.formatShortFileSize(LocalContext.current, item.sizeBytes),
        )

@Composable
internal fun libraryCalculatedSummary(summary: PhoneLibraryGpxSummary): String {
    val distance =
        stringResource(
            R.string.library_route_summary_optional_elevation,
            summary.distanceMeters / 1000.0,
            summary.ascentMeters?.roundToInt()?.toString() ?: "—",
            summary.descentMeters?.roundToInt()?.toString() ?: "—",
        )
    val time =
        summary.durationSeconds?.let { duration ->
            if (summary.estimated) {
                stringResource(R.string.library_route_estimated_time, libraryCompactDuration(duration))
            } else {
                libraryCompactDuration(duration)
            }
        } ?: "—"
    return stringResource(R.string.library_kind_summary, distance, time)
}
