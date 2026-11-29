package com.glancemap.glancemapcompanionapp.hike

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.PhoneClockFormat

internal val ArrivalColumnWidth = 56.dp
internal val DistanceColumnWidth = 68.dp
internal val BadgeColumnWidth = 34.dp

/** Arrival, distance and climb in fixed columns under the stop name, so the rows read as a table. */
@Suppress("FunctionNaming")
@Composable
internal fun StopColumns(
    arrival: String?,
    distance: String,
    climb: String?,
    extra: String?,
    color: Color,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        val style = MaterialTheme.typography.bodyMedium
        Text(arrival.orEmpty(), Modifier.width(ArrivalColumnWidth), color, style = style, maxLines = 1)
        Text(distance, Modifier.width(DistanceColumnWidth), color, style = style, maxLines = 1)
        Text(
            listOfNotNull(climb, extra).joinToString(" · "),
            Modifier.weight(1f),
            color,
            style = style,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Suppress("FunctionNaming")
@Composable
internal fun ColumnHeader() {
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    val style = MaterialTheme.typography.labelSmall
    Row(Modifier.fillMaxWidth().padding(start = BadgeColumnWidth, top = 4.dp)) {
        Text(
            stringResource(R.string.hike_stops_column_arrive),
            Modifier.width(ArrivalColumnWidth),
            color,
            style = style,
        )
        Text(
            stringResource(R.string.hike_stops_column_distance),
            Modifier.width(DistanceColumnWidth),
            color,
            style = style,
        )
        Text(stringResource(R.string.hike_stops_column_climb), color = color, style = style)
    }
}

/** The user's place among the stops: "now" with a fresh fix, else greyed with the time of the last fix. */
@Suppress("FunctionNaming")
@Composable
internal fun YouRow(
    state: PhoneHikeStopsState,
    climbs: PhoneHikeClimb?,
) {
    val progress = state.progress ?: return
    val fresh = progress.fresh
    val color = if (fresh) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
    HorizontalDivider()
    Surface(
        color = if (fresh) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
        contentColor = color,
        shape = MaterialTheme.shapes.small,
        modifier = Modifier.fillMaxWidth().testTag("hike-stops-you"),
    ) {
        Row(Modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(28.dp), contentAlignment = Alignment.Center) {
                Icon(Icons.Default.MyLocation, null, Modifier.size(18.dp))
            }
            Spacer(Modifier.width(6.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(if (fresh) R.string.hike_stops_you else R.string.hike_stops_you_last_fix),
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = if (fresh) FontWeight.Medium else null,
                    maxLines = 1,
                )
                StopColumns(
                    arrival =
                        if (fresh) {
                            stringResource(R.string.hike_stops_now)
                        } else {
                            progress.fixTime?.atZone(state.zone)?.format(PhoneClockFormat.time)
                        },
                    distance = hikeDistance(progress.position.distanceMeters, state.metric),
                    climb = climbs?.let { hikeClimb(it, state.metric) },
                    extra = null,
                    color = color,
                )
            }
        }
    }
}

/**
 * The next stop in large type: distance, walking time, gain and loss, and arrival. It always has three lines, so
 * a position that comes and goes greys it (values from the last fix, marked "~") without moving the list.
 */
@Suppress("FunctionNaming")
@Composable
internal fun NextStopCard(state: PhoneHikeStopsState) {
    val progress = state.progress
    val next = progress?.let { state.stops.getOrNull(state.stops.indexAhead(it.position.distanceMeters)) }
    val strong = progress?.fresh == true && next != null
    val colors = MaterialTheme.colorScheme
    Surface(
        color = if (strong) colors.primaryContainer else colors.surfaceVariant,
        contentColor = if (strong) colors.onPrimaryContainer else colors.onSurfaceVariant,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp).testTag("hike-next-stop"),
    ) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            Text(
                if (progress == null || progress.fresh) {
                    stringResource(R.string.hike_next_stop)
                } else {
                    stringResource(R.string.hike_next_stop_gps_weak, hikeDuration(progress.fixAgeSeconds ?: 0.0))
                },
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                when {
                    progress == null -> stringResource(R.string.hike_next_stop_waiting)
                    next == null -> stringResource(R.string.hike_next_stop_finished)
                    else -> stopName(next)
                },
                style = MaterialTheme.typography.titleLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                if (progress != null && next != null) nextStopStats(state, progress, next) else "",
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun nextStopStats(
    state: PhoneHikeStopsState,
    progress: PhoneHikeStopsProgress,
    next: PhoneHikeRouteWeatherStop,
): String {
    val here = progress.position
    val walk = next.position?.let { hikeDuration(it.elapsedSeconds - here.elapsedSeconds) }
    return listOfNotNull(
        approximate(hikeDistance(next.meters - here.distanceMeters, state.metric), progress.fresh),
        walk?.let { approximate(it, progress.fresh) },
        phoneHikeClimb(here, next.position)?.let { hikeClimb(it, state.metric) },
        state.arrival(next)?.atZone(state.zone)?.format(PhoneClockFormat.time)?.let {
            stringResource(R.string.hike_arrive_at, it)
        },
    ).joinToString("  ·  ")
}

@Composable
internal fun hikeClimb(
    climb: PhoneHikeClimb,
    metric: Boolean,
): String =
    stringResource(
        R.string.hike_stops_climb,
        hikeElevation(climb.ascentMeters, metric),
        hikeElevation(climb.descentMeters, metric),
    )

/** Values from an old fix are marked as approximate. */
@Composable
private fun approximate(
    value: String,
    fresh: Boolean,
): String = if (fresh) value else stringResource(R.string.hike_approximate, value)
