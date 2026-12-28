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
import com.glancemap.glancemapcompanionapp.map.settings.PhoneActivityProfile
import com.glancemap.glancemapcompanionapp.map.settings.PhoneGeneralSettings
import com.glancemap.glancemapcompanionapp.routes.CompanionGpxRouteParser
import com.glancemap.glancemapcompanionapp.routes.ParsedCompanionRoute
import com.glancemap.glancemapcompanionapp.routes.climbAndDescent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.coroutineContext

@Composable
internal fun rememberPhoneLibraryGpxSummaries(
    sourceItems: List<PhoneLibraryItem>,
    gpxSettings: PhoneMapGpxSettings,
    generalSettings: PhoneGeneralSettings,
    organization: PhoneLibraryOrganization = PhoneLibraryOrganization(),
): List<PhoneLibraryItem> {
    // Small keys keep comparisons cheap however long the tracks are, and ignore map visibility.
    val summarySources =
        sourceItems.mapNotNull { item ->
            item.summaryKey(organization)?.let { key -> key to item }
        }
    val summaryKeys = summarySources.map { (key, _) -> key }
    val store = PhoneLibraryGpxSummaryStore.shared
    // Summaries from an earlier visit show at once, so going back to the Library re-reads nothing.
    val known = remember { store.known(summaryKeys, gpxSettings, generalSettings) }
    val summaries by produceState(
        initialValue = known,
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
                store.summaries(summarySources, gpxSettings, generalSettings)
            }
    }
    val items =
        remember(sourceItems, summaries, organization, gpxSettings) {
            sourceItems.map { item ->
                item.withSummary(summaries[item.key]).withSavedRouteEstimate(organization, gpxSettings)
            }
        }
    return items
}

/** The item with the figures read for it; a saved route has its own (see [withSavedRouteEstimate]). */
internal fun PhoneLibraryItem.withSummary(summary: PhoneLibraryGpxSummary?): PhoneLibraryItem =
    when (this) {
        is PhoneLibraryItem.FolderGpx -> copy(summary = summary)
        is PhoneLibraryItem.ReceivedGpx -> copy(summary = summary)
        else -> this
    }

/** What must be read to show the item's figures in its own Hike | Bike; null when its saved ones are enough. */
internal fun PhoneLibraryItem.summaryKey(organization: PhoneLibraryOrganization): PhoneLibrarySummaryKey? {
    val activity = estimateActivity(organization)
    return summaryKey(activity)
}

/**
 * Identifies a summary source without its points: a folder GPX by point count, end points and recording
 * statistics, a received file by name, size and modification time.
 */
internal data class PhoneLibrarySummaryKey(
    val itemKey: String,
    val fingerprint: String,
    /** Hike or bike pacing for the estimate; null follows the general settings. */
    val activity: PhoneActivityProfile? = null,
)

/** Null for a saved route, whose saved totals are enough, and for what is not a route. */
internal fun PhoneLibraryItem.summaryKey(activity: PhoneActivityProfile? = null): PhoneLibrarySummaryKey? =
    when (this) {
        is PhoneLibraryItem.FolderGpx -> {
            val points = item.track.points
            val ends = "${points.firstOrNull().hashCode()}:${points.lastOrNull().hashCode()}"
            PhoneLibrarySummaryKey(key, "${points.size}:$ends:${item.activityStatistics.hashCode()}", activity)
        }
        is PhoneLibraryItem.ReceivedGpx -> PhoneLibrarySummaryKey(key, exportId, activity)
        else -> null
    }

/** The settings every Library GPX summary is calculated with. */
internal data class PhoneLibrarySummarySettings(
    val gpx: PhoneMapGpxSettings,
    val general: PhoneGeneralSettings,
)

internal suspend fun calculatePhoneLibrarySummaries(
    inputs: List<Pair<PhoneLibrarySummaryKey, PhoneLibraryItem>>,
    cache: MutableMap<PhoneLibrarySummaryKey, PhoneLibraryGpxSummary?>,
    settings: PhoneLibrarySummarySettings,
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
                    is PhoneLibraryItem.ReceivedGpx -> parseOrNull(source.file)
                    else -> null
                }
            val general = settings.general
            val pacing = key.activity?.let { general.copy(activityProfile = it) } ?: general
            cache[key] =
                parsed?.let {
                    phoneLibraryGpxSummary(it, settings.gpx, pacing)
                }
        }
        onSummary(key.itemKey, cache[key])
    }
    return inputs.associate { (key, _) -> key.itemKey to cache[key] }
}

private fun parseOrNull(file: File): ParsedCompanionRoute? {
    val parsed = runCatching { file.inputStream().use(CompanionGpxRouteParser::parse) }
    return parsed.getOrNull()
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
            R.string.library_route_summary,
            libraryDistance(summary.distanceMeters),
            climbAndDescent(summary.ascentMeters, summary.descentMeters),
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
