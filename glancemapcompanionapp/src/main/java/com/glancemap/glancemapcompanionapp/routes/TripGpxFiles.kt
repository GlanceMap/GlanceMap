package com.glancemap.glancemapcompanionapp.routes

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.Route
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.library.PhoneLibraryItem
import com.glancemap.glancemapcompanionapp.map.overlays.elevationNumber
import com.glancemap.glancemapcompanionapp.map.recording.PhoneReorderableColumn
import com.glancemap.glancemapcompanionapp.weather.WeatherUnits
import kotlin.math.roundToInt

private val tickedGpxSaver =
    listSaver<SnapshotStateList<String>, String>(save = { it.toList() }, restore = { it.toMutableStateList() })

/** The New trip popup's Load GPX picker: tick one GPX or several, from the Library or phone storage. */
@Composable
internal fun TripGpxMultiPicker(
    choices: List<PhoneLibraryItem>,
    onUse: (List<PhoneLibraryItem>) -> Unit,
    onImport: () -> Unit,
    onDismiss: () -> Unit,
) {
    val ticked = rememberSaveable(saver = tickedGpxSaver) { mutableStateListOf() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.trip_load_route)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onImport, modifier = Modifier.testTag("trip-import-gpx")) {
                    Text(stringResource(R.string.trip_import_gpx))
                }
                if (choices.isNotEmpty()) {
                    Text(stringResource(R.string.trip_library_routes), style = MaterialTheme.typography.labelMedium)
                }
                LazyColumn(Modifier.heightIn(max = 360.dp)) {
                    items(choices, key = PhoneLibraryItem::key) { item ->
                        val toggle = { if (!ticked.remove(item.key)) ticked += item.key }
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = item.key in ticked, onCheckedChange = { toggle() })
                            TripRoutePickerRow(item, onPick = toggle)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = ticked.isNotEmpty(),
                onClick = { onUse(choices.filter { it.key in ticked }) },
                modifier = Modifier.testTag("trip-use-gpx"),
            ) { Text(pluralStringResource(R.plurals.trip_use_gpx_count, ticked.size, ticked.size)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_action_cancel)) } },
    )
}

/**
 * Several GPX in trip order. Each row starts with its day, a chip whose menu sets how many days that GPX
 * covers; a long press on a row drags it to another place, and the days renumber.
 */
@Composable
internal fun TripGpxFiles(
    gpx: TripEditorGpx,
    totalDays: Int,
    onTotalDays: (Int) -> Unit,
) {
    val days = gpx.days(totalDays)
    val firstDays = days.runningFold(1, Int::plus)
    Surface(
        Modifier.fillMaxWidth().testTag("trip-editor-gpx-files"),
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.primaryContainer,
    ) {
        Column(Modifier.padding(start = 12.dp, bottom = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Route, null, Modifier.size(18.dp))
                Text(
                    pluralStringResource(R.plurals.trip_gpx_files, gpx.routes.size, gpx.routes.size),
                    Modifier.weight(1f).padding(horizontal = 8.dp),
                    style = MaterialTheme.typography.titleSmall,
                )
                IconButton(onClick = gpx::clear, modifier = Modifier.testTag("trip-editor-clear-gpx")) {
                    Icon(Icons.Default.Close, stringResource(R.string.trip_remove_all_gpx))
                }
            }
            TripGpxColumnHeader()
            Box(Modifier.padding(end = 8.dp)) {
                PhoneReorderableColumn(
                    count = gpx.routes.size,
                    onMove = { from, to -> gpx.move(from, to, totalDays) },
                    spacing = 4.dp,
                    longPress = true,
                ) { index, grip ->
                    TripGpxFileRow(
                        route = gpx.routes[index],
                        span = TripGpxDaySpan(index, firstDays[index], days[index]),
                        grip = grip,
                    ) { onTotalDays(gpx.setDays(index, it, totalDays)) }
                }
            }
        }
    }
}

@Composable
private fun TripGpxFileRow(
    route: RouteLibraryRoute,
    span: TripGpxDaySpan,
    grip: Modifier,
    onDays: (Int) -> Unit,
) {
    Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.primaryContainer,
        modifier = grip.fillMaxWidth().testTag("trip-editor-gpx-row-${span.index}"),
    ) {
        Row(
            Modifier.padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            TripGpxDayChip(span, onDays)
            Column(Modifier.weight(1f)) {
                Text(
                    route.displayName,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    stringResource(
                        R.string.trip_gpx_stats_short,
                        route.summary.distanceMeters.toTripPlanDistance(),
                        elevationNumber(route.summary.elevationGainMeters, WeatherUnits.isMetric),
                        elevationNumber(route.summary.elevationLossMeters, WeatherUnits.isMetric),
                        route.summary.estimatedDurationSeconds.toTripShortDuration(),
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(
                Icons.Filled.DragHandle,
                contentDescription = stringResource(R.string.map_tools_maps_reorder_source, route.displayName),
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

/** A GPX's place in the list and the hiking days it covers, from [firstDay] for [days] days. */
private data class TripGpxDaySpan(
    val index: Int,
    val firstDay: Int,
    val days: Int,
)

/** The day column's "Day" heading over the numbers, and the GPX column's heading with the move hint. */
@Composable
private fun TripGpxColumnHeader() {
    val hint = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = HINT_ALPHA)
    Row(
        Modifier.padding(bottom = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            stringResource(R.string.trip_gpx_day_column),
            Modifier.width(DAY_COLUMN_WIDTH),
            color = hint,
            style = MaterialTheme.typography.labelSmall,
            textAlign = TextAlign.Center,
        )
        Text(stringResource(R.string.trip_gpx_column_hint), color = hint, style = MaterialTheme.typography.labelSmall)
    }
}

/** The day number, "2" or "2–3", in the day column; its menu sets how many days the GPX covers. */
@Composable
private fun TripGpxDayChip(
    span: TripGpxDaySpan,
    onDays: (Int) -> Unit,
) {
    val (index, firstDay, days) = span
    var open by remember { mutableStateOf(false) }
    val spoken =
        if (days == 1) {
            stringResource(R.string.trip_gpx_day, firstDay)
        } else {
            stringResource(R.string.trip_gpx_days, firstDay, firstDay + days - 1)
        }
    Box {
        Surface(
            onClick = { open = true },
            shape = MaterialTheme.shapes.small,
            color = MaterialTheme.colorScheme.primaryContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier =
                Modifier
                    .width(DAY_COLUMN_WIDTH)
                    .testTag("trip-editor-gpx-days-$index")
                    .semantics(mergeDescendants = true) { contentDescription = spoken },
        ) {
            Row(
                Modifier.padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    if (days == 1) "$firstDay" else "$firstDay–${firstDay + days - 1}",
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                )
                Icon(Icons.Filled.ArrowDropDown, null, Modifier.size(16.dp))
            }
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            for (count in 1..TRIP_GPX_MAX_DAYS) {
                DropdownMenuItem(
                    text = { Text(pluralStringResource(R.plurals.trip_day_count, count, count)) },
                    leadingIcon = {
                        if (count == days) Icon(Icons.Filled.Check, null) else Spacer(Modifier.size(24.dp))
                    },
                    onClick = {
                        open = false
                        onDays(count)
                    },
                )
            }
        }
    }
}

private const val TRIP_GPX_MAX_DAYS = 30
private const val HINT_ALPHA = 0.75f
private val DAY_COLUMN_WIDTH = 56.dp

/** "6h52" or "45 min": short enough for the GPX list's one-line stats. */
private fun Double.toTripShortDuration(): String {
    val totalMinutes = (this / 60.0).roundToInt().coerceAtLeast(0)
    val hours = totalMinutes / 60
    val minutes = totalMinutes % 60
    return if (hours == 0) "$minutes min" else "${hours}h${minutes.toString().padStart(2, '0')}"
}

/** Split by Time, Distance or Climb: always for one GPX, and for several once one of them covers several days. */
@Composable
internal fun TripGpxSplitChips(
    gpx: TripEditorGpx,
    totalDays: Int,
    split: TripStageSplit,
    onSelect: (TripStageSplit) -> Unit,
) {
    when {
        !gpx.several -> TripSplitChips(split, onSelect = onSelect)
        gpx.days(totalDays).any { it > 1 } ->
            TripSplitChips(split, stringResource(R.string.trip_split_gpx_over_days_by), onSelect)
    }
}
