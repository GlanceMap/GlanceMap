package com.glancemap.glancemapcompanionapp.library

import android.text.format.Formatter
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.PhoneGeneralSettings
import com.glancemap.glancemapcompanionapp.map.PhoneMapGpxSettings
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
            mutableMapOf<PhoneLibraryItem, PhoneLibraryGpxSummary?>()
        }
    val summaryInputs = remember(sourceItems) { sourceItems.mapNotNull(::phoneLibrarySummarySource) }
    val summaryMutex = remember(gpxSettings, generalSettings) { Mutex() }
    val summaries by produceState(
        initialValue = emptyMap<String, PhoneLibraryGpxSummary?>(),
        summaryInputs,
        gpxSettings,
        generalSettings,
    ) {
        value = emptyMap()
        value =
            withContext(Dispatchers.IO) {
                summaryMutex.withLock {
                    calculatePhoneLibrarySummaries(
                        summaryInputs,
                        summaryCache,
                        gpxSettings,
                        generalSettings,
                    ) { key, summary ->
                        withContext(Dispatchers.Main.immediate) {
                            value = value + (key to summary)
                        }
                    }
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

internal suspend fun calculatePhoneLibrarySummaries(
    inputs: List<PhoneLibraryItem>,
    cache: MutableMap<PhoneLibraryItem, PhoneLibraryGpxSummary?>,
    gpxSettings: PhoneMapGpxSettings,
    generalSettings: PhoneGeneralSettings,
    onSummary: suspend (String, PhoneLibraryGpxSummary?) -> Unit = { _, _ -> },
): Map<String, PhoneLibraryGpxSummary?> {
    val keys = inputs
    cache.keys.retainAll(keys.toSet())
    keys.forEach { source ->
        coroutineContext.ensureActive()
        if (!cache.containsKey(source)) {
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
            cache[source] =
                parsed?.let {
                    phoneLibraryGpxSummary(it, gpxSettings, generalSettings)
                }
        }
        onSummary(source.key, cache[source])
    }
    return keys.associate { it.key to cache[it] }
}

private fun phoneLibrarySummarySource(item: PhoneLibraryItem): PhoneLibraryItem? =
    when (item) {
        is PhoneLibraryItem.FolderGpx -> item.copy(item = item.item.copy(enabled = false), summary = null)
        is PhoneLibraryItem.ReceivedGpx -> item.copy(summary = null)
        else -> null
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
