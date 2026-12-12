package com.glancemap.glancemapcompanionapp.routes

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Terrain
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R

/** Row actions; a null [onOpenOnMap] hides that item where the map is not available. */
internal class TripListActions(
    val onOpen: (Trip) -> Unit,
    val onOpenOnMap: ((Trip) -> Unit)?,
    val onEdit: (Trip) -> Unit,
    val onDuplicate: (Trip) -> Unit,
    val onShare: (Set<String>) -> Unit,
    val onDelete: (Trip) -> Unit,
)

/** Which trips are ticked; null while not selecting. */
internal class TripSelection(
    val ids: Set<String>?,
    val onChange: (Set<String>?) -> Unit,
)

/**
 * The trips as flat rows with a ⋮ menu each, long-press to select several, and one "New trip"
 * button at the bottom right (hidden while selecting).
 */
@Composable
internal fun ColumnScope.TripList(
    uiState: TripPlanUiState,
    pendingRouteWaiting: Boolean,
    selection: TripSelection,
    actions: TripListActions,
    onNew: () -> Unit,
) {
    Box(Modifier.weight(1f).fillMaxWidth()) {
        if (uiState.trips.isEmpty()) {
            TripEmptyState(Modifier.align(Alignment.Center))
        }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 88.dp)) {
            if (pendingRouteWaiting) {
                item {
                    Text(
                        stringResource(R.string.trip_route_waiting),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(vertical = 8.dp),
                    )
                }
            }
            items(uiState.trips, key = Trip::id) { trip ->
                TripRow(
                    trip,
                    uiState.tripInfo[trip.id] ?: TripListInfo(),
                    selection,
                    actions,
                )
                HorizontalDivider()
            }
        }
        if (selection.ids == null) {
            ExtendedFloatingActionButton(
                onClick = onNew,
                icon = { Icon(Icons.Default.Add, contentDescription = null) },
                text = { Text(stringResource(R.string.trip_new)) },
                modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp).testTag("trip-new"),
            )
        }
    }
}

/** Replaces the screen's title row while trips are ticked. */
@Composable
internal fun TripSelectionBar(
    selected: Set<String>,
    onClose: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onClose) { Icon(Icons.Default.Close, stringResource(R.string.trip_selection_close)) }
        Text(
            pluralStringResource(R.plurals.trip_selected_count, selected.size, selected.size),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.weight(1f).testTag("trip-selected-count"),
        )
        IconButton(onClick = onShare, modifier = Modifier.testTag("trip-share-selected")) {
            Icon(Icons.Default.Share, stringResource(R.string.trip_share))
        }
        IconButton(onClick = onDelete, modifier = Modifier.testTag("trip-delete-selected")) {
            Icon(
                Icons.Default.Delete,
                stringResource(R.string.trip_delete),
                tint = MaterialTheme.colorScheme.error,
            )
        }
    }
}

@Composable
internal fun TripDeleteTripsDialog(
    count: Int,
    onDismiss: () -> Unit,
    onDelete: () -> Unit,
    tripIds: Set<String> = emptySet(),
) {
    val libraryChoices = rememberTripLibraryDeleteChoices(tripIds)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(pluralStringResource(R.plurals.trip_delete_many_title, count, count)) },
        text = {
            Column {
                Text(stringResource(R.string.trip_delete_many_message))
                TripLibraryDeleteOptions(libraryChoices)
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    libraryChoices.confirm()
                    onDelete()
                },
                modifier = Modifier.testTag("trip-delete-many-confirm"),
            ) {
                Text(stringResource(R.string.trip_delete), color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_action_cancel)) } },
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TripRow(
    trip: Trip,
    info: TripListInfo,
    selection: TripSelection,
    actions: TripListActions,
) {
    val selected = selection.ids
    val ticked = selected != null && trip.id in selected
    val toggle = {
        val current = selected.orEmpty()
        val next = if (trip.id in current) current - trip.id else current + trip.id
        selection.onChange(next.takeIf { it.isNotEmpty() })
    }
    Row(
        Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = { if (selected != null) toggle() else actions.onOpen(trip) },
                onLongClick = { if (selected == null) selection.onChange(setOf(trip.id)) else toggle() },
            ).padding(vertical = 10.dp)
            .testTag("trip-row-${trip.id}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (selected != null) {
            Checkbox(checked = ticked, onCheckedChange = { toggle() })
        } else {
            Icon(
                Icons.Default.Terrain,
                contentDescription = null,
                tint =
                    if (info.daysWithRoute > 0) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                modifier = Modifier.padding(start = 4.dp),
            )
        }
        TripRowText(trip, info, Modifier.weight(1f))
        if (selected == null) TripRowMenu(trip, selection, actions)
    }
}

@Composable
private fun TripRowText(
    trip: Trip,
    info: TripListInfo,
    modifier: Modifier,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            trip.name,
            style = MaterialTheme.typography.titleMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            tripListSchedule(trip, info),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            tripListStatus(info),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
        if (info.doneDays > 0 && info.hikingDays > 0) {
            LinearProgressIndicator(
                progress = { info.doneDays.toFloat() / info.hikingDays },
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            )
        }
    }
}

@Composable
private fun tripListSchedule(
    trip: Trip,
    info: TripListInfo,
): String =
    listOfNotNull(
        listOfNotNull(trip.startDate?.tripPlanDateLabel(), trip.endDate?.tripPlanDateLabel())
            .joinToString(" – ")
            .takeIf(String::isNotEmpty),
        info.totalDays.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.trip_list_days, it, it) },
        stringResource(R.string.trip_people_count, trip.people),
    ).joinToString(" · ")

@Composable
private fun tripListStatus(info: TripListInfo): String =
    if (info.daysWithRoute == 0) {
        stringResource(R.string.trip_list_no_gpx)
    } else {
        listOfNotNull(
            pluralStringResource(R.plurals.trip_list_hiking, info.hikingDays, info.hikingDays),
            info.doneDays.takeIf { it > 0 }?.let {
                stringResource(R.string.trip_list_done, it, info.hikingDays)
            },
        ).joinToString(" · ")
    }

@Composable
private fun TripRowMenu(
    trip: Trip,
    selection: TripSelection,
    actions: TripListActions,
) {
    var open by remember { mutableStateOf(false) }
    val item: @Composable (Int, ImageVector, String, () -> Unit) -> Unit = { label, icon, tag, action ->
        DropdownMenuItem(
            text = { Text(stringResource(label)) },
            leadingIcon = { Icon(icon, contentDescription = null) },
            onClick = {
                open = false
                action()
            },
            modifier = Modifier.testTag(tag),
        )
    }
    Box {
        IconButton(onClick = { open = true }, modifier = Modifier.testTag("trip-menu-${trip.id}")) {
            Icon(Icons.Default.MoreVert, stringResource(R.string.trip_actions_for, trip.name))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            actions.onOpenOnMap?.let { onMap ->
                item(R.string.trip_open_on_map, Icons.Default.Map, "trip-open-map") { onMap(trip) }
            }
            item(R.string.trip_edit_details, Icons.Default.Edit, "trip-edit") { actions.onEdit(trip) }
            item(R.string.trip_duplicate, Icons.Default.ContentCopy, "trip-duplicate") {
                actions.onDuplicate(trip)
            }
            item(R.string.trip_share, Icons.Default.Share, "trip-share") {
                actions.onShare(setOf(trip.id))
            }
            item(R.string.trip_select, Icons.Default.CheckBox, "trip-select") {
                selection.onChange(setOf(trip.id))
            }
            DropdownMenuItem(
                text = { Text(stringResource(R.string.trip_delete), color = MaterialTheme.colorScheme.error) },
                leadingIcon = {
                    Icon(Icons.Default.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                },
                onClick = {
                    open = false
                    actions.onDelete(trip)
                },
                modifier = Modifier.testTag("trip-delete"),
            )
        }
    }
}

@Composable
private fun TripEmptyState(modifier: Modifier) {
    Column(
        modifier.padding(horizontal = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(Icons.Default.Terrain, null, Modifier.size(32.dp), tint = MaterialTheme.colorScheme.primary)
        Text(stringResource(R.string.trip_empty_title), style = MaterialTheme.typography.titleMedium)
        Text(
            stringResource(R.string.trip_empty),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}
