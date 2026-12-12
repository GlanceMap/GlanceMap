package com.glancemap.glancemapcompanionapp.routes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Route
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.library.PhoneLibraryItem
import kotlin.math.roundToInt

/** The New trip popup's Load GPX picker: tick one GPX or several, from the Library or phone storage. */
@Composable
internal fun TripGpxMultiPicker(
    choices: List<PhoneLibraryItem>,
    onUse: (List<PhoneLibraryItem>) -> Unit,
    onImport: () -> Unit,
    onDismiss: () -> Unit,
) {
    val ticked = remember { mutableStateListOf<String>() }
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
            ) { Text(stringResource(R.string.trip_use_gpx_count, ticked.size)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_action_cancel)) } },
    )
}

/** Several GPX in trip order, each with the days it covers and − / + to change them. */
@Composable
internal fun TripGpxFiles(
    gpx: TripEditorGpx,
    totalDays: Int,
    onTotalDays: (Int) -> Unit,
) {
    val days = gpx.days(totalDays)
    Surface(
        Modifier.fillMaxWidth().testTag("trip-editor-gpx-files"),
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.primaryContainer,
    ) {
        Column(Modifier.padding(start = 10.dp, bottom = 6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Route, null, Modifier.size(18.dp))
                Text(
                    stringResource(R.string.trip_gpx_files, gpx.routes.size),
                    Modifier.weight(1f).padding(horizontal = 8.dp),
                    style = MaterialTheme.typography.titleSmall,
                )
                IconButton(onClick = gpx::clear, modifier = Modifier.testTag("trip-editor-clear-gpx")) {
                    Icon(Icons.Default.Close, stringResource(R.string.trip_remove_all_gpx))
                }
            }
            var firstDay = 1
            gpx.routes.forEachIndexed { index, route ->
                TripGpxFileRow(route, firstDay, days[index], index) { onTotalDays(gpx.setDays(index, it, totalDays)) }
                firstDay += days[index]
            }
        }
    }
}

@Composable
private fun TripGpxFileRow(
    route: RouteLibraryRoute,
    firstDay: Int,
    days: Int,
    index: Int,
    onDays: (Int) -> Unit,
) {
    Row(Modifier.padding(end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(
                route.displayName,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                stringResource(
                    R.string.trip_gpx_stats,
                    route.summary.distanceMeters.toTripPlanDistance(),
                    route.summary.elevationGainMeters.roundToInt(),
                    route.summary.estimatedDurationSeconds.toTripPlanDuration(),
                ),
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        TripStepper(
            label =
                if (days == 1) {
                    stringResource(R.string.trip_gpx_day, firstDay)
                } else {
                    stringResource(R.string.trip_gpx_days, firstDay, firstDay + days - 1)
                },
            value = days,
            range = 1..TRIP_GPX_MAX_DAYS,
            decreaseLabel = stringResource(R.string.trip_fewer_days),
            increaseLabel = stringResource(R.string.trip_more_days),
            onChange = onDays,
            tag = "trip-editor-gpx-days-$index",
        )
    }
}

private const val TRIP_GPX_MAX_DAYS = 30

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
