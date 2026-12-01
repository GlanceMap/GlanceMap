@file:Suppress("FunctionNaming")

package com.glancemap.glancemapcompanionapp.routes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import kotlin.math.roundToInt

/** Load GPX, or the loaded GPX with its numbers and a button to take it away again. */
@Composable
internal fun MissionAdventureGpxRow(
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
                modifier = Modifier.fillMaxWidth().testTag("adventure-editor-load-gpx"),
            ) {
                if (importing) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Default.Route, null, Modifier.size(18.dp))
                }
                Text(stringResource(R.string.adventure_load_route), Modifier.padding(start = 8.dp))
            }
            Text(
                stringResource(R.string.adventure_load_gpx_hint),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        return
    }
    Surface(
        Modifier.fillMaxWidth().testTag("adventure-editor-gpx"),
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.primaryContainer,
    ) {
        Row(Modifier.padding(start = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Route, null, Modifier.size(18.dp))
            Column(Modifier.weight(1f).padding(horizontal = 8.dp, vertical = 6.dp)) {
                Text(
                    route.displayName,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    stringResource(
                        R.string.adventure_gpx_stats,
                        route.summary.distanceMeters.toMissionPlanDistance(),
                        route.summary.elevationGainMeters.roundToInt(),
                        route.summary.estimatedDurationSeconds.toMissionPlanDuration(),
                    ),
                    style = MaterialTheme.typography.labelSmall,
                )
            }
            IconButton(onClick = onClear, modifier = Modifier.testTag("adventure-editor-clear-gpx")) {
                Icon(Icons.Default.Close, stringResource(R.string.adventure_remove_gpx))
            }
        }
    }
}

/** Start and end dates with the number of days beside them; each one moves the others. */
@Suppress("LongParameterList") // Three linked values and the three ways to change them.
@Composable
internal fun MissionAdventureDatesRow(
    start: String,
    end: String,
    days: Int,
    dayRange: IntRange,
    onPickStart: () -> Unit,
    onPickEnd: () -> Unit,
    onDays: (Int) -> Unit,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Bottom) {
        MissionEditorDateField(stringResource(R.string.adventure_start_date), start, onPickStart)
        MissionEditorDateField(stringResource(R.string.adventure_end_date), end, onPickEnd)
        MissionStepper(
            label = stringResource(R.string.adventure_days),
            value = days,
            range = dayRange,
            decreaseLabel = stringResource(R.string.adventure_fewer_days),
            increaseLabel = stringResource(R.string.adventure_more_days),
            onChange = onDays,
            tag = "adventure-editor-days",
        )
    }
}

@Composable
private fun RowScope.MissionEditorDateField(
    label: String,
    date: String,
    onClick: () -> Unit,
) {
    Column(Modifier.weight(1f)) {
        Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1)
        OutlinedButton(onClick = onClick, modifier = Modifier.fillMaxWidth(), contentPadding = COMPACT_PADDING) {
            Text(date.missionPlanDateLabel() ?: date, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** A small − value + counter with its label above. */
@Suppress("LongParameterList") // Label, bounds and both buttons' spoken names.
@Composable
internal fun MissionStepper(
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
            IconButton(
                onClick = { onChange(value - 1) },
                enabled = value > range.first,
                modifier = Modifier.size(36.dp).testTag("$tag-minus"),
            ) { Icon(Icons.Default.Remove, decreaseLabel) }
            Text(
                value.toString(),
                Modifier.testTag("$tag-value"),
                style = MaterialTheme.typography.titleMedium,
            )
            IconButton(
                onClick = { onChange(value + 1) },
                enabled = value < range.last,
                modifier = Modifier.size(36.dp).testTag("$tag-plus"),
            ) { Icon(Icons.Default.Add, increaseLabel) }
        }
    }
}

/** "Split equally by" Time, Distance or Climb, once a GPX is loaded. */
@Composable
internal fun MissionSplitChips(
    split: MissionStageSplit,
    onSelect: (MissionStageSplit) -> Unit,
) {
    Column {
        Text(stringResource(R.string.adventure_split_equally_by), style = MaterialTheme.typography.labelSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            MissionStageSplit.entries.forEach { option ->
                FilterChip(
                    selected = option == split,
                    onClick = { onSelect(option) },
                    label = { Text(stringResource(option.shortLabelRes())) },
                    modifier = Modifier.testTag("adventure-split-${option.name.lowercase()}"),
                )
            }
        }
    }
}

private fun MissionStageSplit.shortLabelRes(): Int =
    when (this) {
        MissionStageSplit.WALKING_TIME -> R.string.adventure_split_time
        MissionStageSplit.DISTANCE -> R.string.adventure_stage_split_distance
        MissionStageSplit.ELEVATION_GAIN -> R.string.adventure_split_climb
    }

/** Hikers, the usual start time and the daily breaks, each a small field on one row. */
@Suppress("LongParameterList") // Three values and how each one is changed.
@Composable
internal fun MissionAdventureDailyRow(
    people: Int,
    startTime: String,
    breakMinutes: Int,
    onPeople: (Int) -> Unit,
    onPickStartTime: () -> Unit,
    onPickBreaks: () -> Unit,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Bottom) {
        MissionStepper(
            label = stringResource(R.string.adventure_people),
            value = people,
            range = 1..MAX_HIKERS,
            decreaseLabel = stringResource(R.string.adventure_fewer_hikers),
            increaseLabel = stringResource(R.string.adventure_more_hikers),
            onChange = onPeople,
            tag = "adventure-editor-hikers",
        )
        Column(Modifier.weight(1f)) {
            Text(
                stringResource(R.string.adventure_daily_start),
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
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
                stringResource(R.string.adventure_breaks_per_day),
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            OutlinedButton(
                onClick = onPickBreaks,
                modifier = Modifier.fillMaxWidth().testTag("adventure-editor-breaks"),
                contentPadding = COMPACT_PADDING,
            ) { Text(breakMinutes.toBreakText(), maxLines = 1) }
        }
    }
}

private const val MAX_HIKERS = 99

/** Narrow buttons so three fields fit on one dialog row. */
private val COMPACT_PADDING = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
