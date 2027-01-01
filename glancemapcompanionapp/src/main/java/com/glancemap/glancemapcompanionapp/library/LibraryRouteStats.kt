package com.glancemap.glancemapcompanionapp.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingDown
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.hike.hikeDistance
import com.glancemap.glancemapcompanionapp.map.overlays.checkpointElevation
import com.glancemap.glancemapcompanionapp.weather.WeatherUnits
import kotlin.math.roundToInt

/**
 * A route's stats for the two fixed Library lines: distance and time, then ascent and descent. Each value
 * keeps its slot, so the time is always in the same place whatever the route's length.
 */
internal data class LibraryRouteStats(
    val distanceMeters: Double,
    val ascentMeters: Int?,
    val descentMeters: Int?,
    val durationSeconds: Double?,
    /** Planned routes show an estimate (~); recordings their recorded time. */
    val estimated: Boolean,
)

/** The stats of a routed item, or null for items that are not routes or have no summary yet. */
internal fun PhoneLibraryItem.libraryRouteStats(): LibraryRouteStats? =
    when (this) {
        is PhoneLibraryItem.Gpx -> {
            val stats = route.summary
            LibraryRouteStats(
                distanceMeters = stats.distanceMeters,
                ascentMeters = stats.elevationGainMeters.roundToInt(),
                descentMeters = stats.elevationLossMeters.roundToInt(),
                durationSeconds =
                    if (route.isRecording) {
                        stats.recordedDurationSeconds
                    } else {
                        activityEstimateSeconds ?: stats.estimatedDurationSeconds
                    },
                estimated = !route.isRecording,
            )
        }
        is PhoneLibraryItem.FolderGpx -> summary?.toLibraryRouteStats()
        is PhoneLibraryItem.ReceivedGpx -> summary?.toLibraryRouteStats()
        else -> null
    }?.let { it.copy(durationSeconds = it.durationSeconds?.takeIf { seconds -> seconds > 0.0 }) }

private fun PhoneLibraryGpxSummary.toLibraryRouteStats() =
    LibraryRouteStats(
        distanceMeters = distanceMeters,
        ascentMeters = ascentMeters?.roundToInt(),
        descentMeters = descentMeters?.roundToInt(),
        durationSeconds = durationSeconds,
        estimated = estimated,
    )

/** Distance and time on the first line, ascent and descent below; read aloud as the one-line summary. */
@Composable
internal fun LibraryRouteStatsLines(
    stats: LibraryRouteStats,
    activityIcon: ImageVector?,
    spokenSummary: String,
    modifier: Modifier = Modifier,
) {
    val time =
        stats.durationSeconds?.let { seconds ->
            val compact = libraryCompactDuration(seconds)
            if (stats.estimated) stringResource(R.string.library_route_estimated_time, compact) else compact
        } ?: "—"
    Column(modifier.clearAndSetSemantics { contentDescription = spokenSummary }) {
        LibraryRouteStatsLine(
            first =
                LibraryRouteStat(
                    activityIcon,
                    libraryDistance(stats.distanceMeters),
                ),
            second = LibraryRouteStat(Icons.Filled.Schedule, time),
            primary = true,
        )
        LibraryRouteStatsLine(
            first = LibraryRouteStat(Icons.AutoMirrored.Filled.TrendingUp, libraryElevation(stats.ascentMeters)),
            second = LibraryRouteStat(Icons.AutoMirrored.Filled.TrendingDown, libraryElevation(stats.descentMeters)),
            primary = false,
        )
    }
}

private data class LibraryRouteStat(
    val icon: ImageVector?,
    val text: String,
)

@Composable
private fun libraryElevation(meters: Int?): String {
    if (meters == null) return "—"
    return checkpointElevation(meters.toDouble(), WeatherUnits.isMetric)
}

/** "12.3 km" or "7.6 mi", one decimal at any length so that rows line up. */
@Composable
internal fun libraryDistance(meters: Double): String = hikeDistance(meters, WeatherUnits.isMetric)

@Composable
private fun LibraryRouteStatsLine(
    first: LibraryRouteStat,
    second: LibraryRouteStat,
    primary: Boolean,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        LibraryRouteStatCell(first, primary, Modifier.widthIn(min = FIRST_SLOT_WIDTH))
        LibraryRouteStatCell(second, primary, Modifier)
    }
}

@Composable
private fun LibraryRouteStatCell(
    stat: LibraryRouteStat,
    primary: Boolean,
    modifier: Modifier,
) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        stat.icon?.let {
            Icon(
                it,
                contentDescription = null,
                tint = if (primary) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(ICON_SIZE),
            )
        }
        Text(
            stat.text,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = if (primary) FontWeight.Medium else null,
            color = if (primary) Color.Unspecified else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private val FIRST_SLOT_WIDTH = 84.dp
private val ICON_SIZE = 14.dp
