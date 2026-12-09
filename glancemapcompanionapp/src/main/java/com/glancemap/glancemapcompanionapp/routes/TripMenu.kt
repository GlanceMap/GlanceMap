package com.glancemap.glancemapcompanionapp.routes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R

/**
 * Trip-level actions live once in the top bar instead of on every day. Reset food and nights asks first; the
 * menu owns that question.
 */
@Composable
internal fun TripMenu(
    onEdit: () -> Unit,
    onLoadRoute: () -> Unit,
    onDuplicate: () -> Unit,
    onResetFoodAndNights: () -> Unit,
    onDelete: () -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    var confirmReset by rememberSaveable { mutableStateOf(false) }
    val choose: (() -> Unit) -> Unit = { action ->
        open = false
        action()
    }
    Box {
        IconButton(onClick = { open = true }) {
            Icon(Icons.Default.MoreVert, stringResource(R.string.trip_menu))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(text = { Text(stringResource(R.string.trip_edit)) }, onClick = { choose(onEdit) })
            DropdownMenuItem(
                text = { Text(stringResource(R.string.trip_load_route_all_days)) },
                onClick = { choose(onLoadRoute) },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.trip_duplicate)) },
                onClick = { choose(onDuplicate) },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.trip_reset_food_nights)) },
                onClick = { choose { confirmReset = true } },
                modifier = Modifier.testTag("trip-reset-food-nights"),
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.trip_delete), color = MaterialTheme.colorScheme.error) },
                onClick = { choose(onDelete) },
            )
        }
    }
    if (confirmReset) {
        TripResetFoodAndNightsDialog(
            onDismiss = { confirmReset = false },
            onReset = {
                confirmReset = false
                onResetFoodAndNights()
            },
        )
    }
}

@Composable
internal fun TripDuplicateTripDialog(
    trip: Trip,
    onDismiss: () -> Unit,
    onDuplicate: (TripDuplicate) -> Unit,
) {
    val defaultName = stringResource(R.string.trip_duplicate_default_name, trip.name)
    var name by rememberSaveable(trip.id) { mutableStateOf(defaultName) }
    var keepLogistics by rememberSaveable(trip.id) { mutableStateOf(true) }
    var keepNotes by rememberSaveable(trip.id) { mutableStateOf(true) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.trip_duplicate_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.trip_duplicate_message, trip.name))
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.trip_duplicate_name)) },
                    singleLine = true,
                    isError = name.isBlank(),
                    modifier = Modifier.fillMaxWidth(),
                )
                TripCheckRow(stringResource(R.string.trip_duplicate_keep_logistics), keepLogistics) {
                    keepLogistics = it
                }
                TripCheckRow(stringResource(R.string.trip_duplicate_keep_notes), keepNotes) { keepNotes = it }
                Text(
                    stringResource(R.string.trip_duplicate_gpx_shared),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onDuplicate(TripDuplicate(name, keepLogistics, keepNotes)) },
                enabled = name.isNotBlank(),
            ) { Text(stringResource(R.string.trip_duplicate_confirm)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_action_cancel)) }
        },
    )
}

@Composable
internal fun TripDeleteTripDialog(
    trip: Trip,
    onDismiss: () -> Unit,
    onDelete: () -> Unit,
) {
    val libraryChoices = rememberTripLibraryDeleteChoices(setOf(trip.id))
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.trip_delete_title, trip.name)) },
        text = {
            Column {
                Text(stringResource(R.string.trip_delete_message))
                TripLibraryDeleteOptions(libraryChoices)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                libraryChoices.confirm()
                onDelete()
            }) {
                Text(stringResource(R.string.trip_delete), color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_action_cancel)) }
        },
    )
}

@Composable
private fun TripCheckRow(
    label: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(value = checked, role = Role.Checkbox, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = checked, onCheckedChange = null)
        Text(label, Modifier.padding(start = 8.dp))
    }
}
