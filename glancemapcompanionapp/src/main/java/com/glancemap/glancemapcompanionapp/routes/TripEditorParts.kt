package com.glancemap.glancemapcompanionapp.routes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Route
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.tools.rememberPhoneHoldRepeat
import com.glancemap.glancemapcompanionapp.weather.weatherHeight

/** Load GPX, or the loaded GPX with its numbers and a button to take it away again. */
@Composable
internal fun TripGpxRow(
    route: RouteLibraryRoute?,
    importing: Boolean,
    onLoad: () -> Unit,
    onClear: () -> Unit,
) {
    if (route == null) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            OutlinedButton(
                onClick = onLoad,
                enabled = !importing,
                modifier = Modifier.fillMaxWidth().testTag("trip-editor-load-gpx"),
            ) {
                if (importing) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Default.Route, null, Modifier.size(18.dp))
                }
                Text(stringResource(R.string.trip_load_route), Modifier.padding(start = 8.dp))
            }
            Text(
                stringResource(R.string.trip_load_gpx_hint),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        return
    }
    Surface(
        Modifier.fillMaxWidth().testTag("trip-editor-gpx"),
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.primaryContainer,
    ) {
        Row(Modifier.padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Route, null, Modifier.size(18.dp))
            Column(Modifier.weight(1f).padding(8.dp)) {
                Text(
                    route.displayName,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    stringResource(
                        R.string.trip_gpx_stats,
                        route.summary.distanceMeters.toTripPlanDistance(),
                        weatherHeight(route.summary.elevationGainMeters),
                        route.summary.estimatedDurationSeconds.toTripPlanDuration(),
                    ),
                    style = MaterialTheme.typography.labelSmall,
                )
            }
            IconButton(onClick = onClear, modifier = Modifier.testTag("trip-editor-clear-gpx")) {
                Icon(Icons.Default.Close, stringResource(R.string.trip_remove_gpx))
            }
        }
    }
}

/** Start and end dates with the number of days beside them; each one moves the others. */
@Suppress("LongParameterList") // Three linked values and the three ways to change them.
@Composable
internal fun TripDatesRow(
    start: String,
    end: String,
    days: Int,
    dayRange: IntRange,
    onPickStart: () -> Unit,
    onPickEnd: () -> Unit,
    onDays: (Int) -> Unit,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.Bottom) {
        TripEditorDateField(stringResource(R.string.trip_start_date), start, onPickStart)
        TripEditorDateField(stringResource(R.string.trip_end_date), end, onPickEnd)
        TripStepper(
            label = stringResource(R.string.trip_days),
            value = days,
            range = dayRange,
            decreaseLabel = stringResource(R.string.trip_fewer_days),
            increaseLabel = stringResource(R.string.trip_more_days),
            onChange = onDays,
            tag = "trip-editor-days",
        )
    }
}

@Composable
private fun RowScope.TripEditorDateField(
    label: String,
    date: String,
    onClick: () -> Unit,
) {
    Column(Modifier.weight(1f)) {
        Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1)
        OutlinedButton(onClick = onClick, modifier = Modifier.fillMaxWidth(), contentPadding = COMPACT_PADDING) {
            Text(date.tripPlanDateLabel() ?: date, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** A small − value + counter with its label above. */
@Suppress("LongParameterList") // Label, bounds and both buttons' spoken names.
@Composable
internal fun TripStepper(
    label: String,
    value: Int,
    range: IntRange,
    decreaseLabel: String,
    increaseLabel: String,
    onChange: (Int) -> Unit,
    tag: String,
) {
    Column {
        Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1)
        Row(verticalAlignment = Alignment.CenterVertically) {
            TripStepButton(Icons.Default.Remove, decreaseLabel, value > range.first, "$tag-minus") { steps ->
                onChange(tripStepped(value, -steps, range))
            }
            Text(
                value.toString(),
                Modifier.testTag("$tag-value"),
                style = MaterialTheme.typography.titleMedium,
            )
            TripStepButton(Icons.Default.Add, increaseLabel, value < range.last, "$tag-plus") { steps ->
                onChange(tripStepped(value, steps, range))
            }
        }
    }
}

/** One − or +: a tap is one step, holding repeats like the settings steppers. */
@Composable
private fun TripStepButton(
    icon: ImageVector,
    description: String,
    enabled: Boolean,
    tag: String,
    onStep: (Int) -> Unit,
) {
    val hold = rememberPhoneHoldRepeat(enabled, onStep)
    IconButton(
        onClick = hold::onClick,
        enabled = enabled,
        modifier = Modifier.size(36.dp).testTag(tag),
        interactionSource = hold.interactionSource,
    ) { Icon(icon, description) }
}

/** [value] moved by [steps], kept inside [range]. */
internal fun tripStepped(
    value: Int,
    steps: Int,
    range: IntRange,
): Int = (value + steps).coerceIn(range)

/** "Split equally by" Time, Distance or Climb, once a GPX is loaded; [label] names what is split. */
@Composable
internal fun TripSplitChips(
    split: TripStageSplit,
    label: String = stringResource(R.string.trip_split_equally_by),
    onSelect: (TripStageSplit) -> Unit,
) {
    Column {
        Text(label, style = MaterialTheme.typography.labelSmall)
        // One line in most languages; a longer one wraps instead of cutting a label.
        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            TripStageSplit.entries.forEach { option ->
                FilterChip(
                    selected = option == split,
                    onClick = { onSelect(option) },
                    label = { Text(stringResource(option.shortLabelRes())) },
                    modifier = Modifier.testTag("trip-split-${option.name.lowercase()}"),
                )
            }
        }
    }
}

private fun TripStageSplit.shortLabelRes(): Int =
    when (this) {
        TripStageSplit.WALKING_TIME -> R.string.trip_split_time
        TripStageSplit.DISTANCE -> R.string.trip_stage_split_distance
        TripStageSplit.ELEVATION_GAIN -> R.string.trip_split_climb
    }

/** Hikers, the usual start time and the daily breaks, each a small field on one row. */
@Suppress("LongParameterList") // Three values and how each one is changed.
@Composable
internal fun TripDailyRow(
    people: Int,
    startTime: String,
    breakMinutes: Int,
    onPeople: (Int) -> Unit,
    onPickStartTime: () -> Unit,
    onPickBreaks: () -> Unit,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.Bottom) {
        TripStepper(
            label = stringResource(R.string.trip_people),
            value = people,
            range = 1..MAX_HIKERS,
            decreaseLabel = stringResource(R.string.trip_fewer_hikers),
            increaseLabel = stringResource(R.string.trip_more_hikers),
            onChange = onPeople,
            tag = "trip-editor-hikers",
        )
        Column(Modifier.weight(1f)) {
            Text(
                stringResource(R.string.trip_daily_start),
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            OutlinedButton(
                onClick = onPickStartTime,
                modifier = Modifier.fillMaxWidth(),
                contentPadding = COMPACT_PADDING,
            ) {
                Text(startTime)
            }
        }
        Column(Modifier.weight(1f)) {
            Text(
                stringResource(R.string.trip_breaks_per_day),
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            OutlinedButton(
                onClick = onPickBreaks,
                modifier = Modifier.fillMaxWidth().testTag("trip-editor-breaks"),
                contentPadding = COMPACT_PADDING,
            ) { Text(breakMinutes.toBreakText(), maxLines = 1) }
        }
    }
}

private const val MAX_HIKERS = 99

/** Narrow buttons so three fields fit on one dialog row. */
private val COMPACT_PADDING = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
