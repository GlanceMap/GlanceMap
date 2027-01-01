package com.glancemap.glancemapcompanionapp.library

import android.widget.Toast
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPoi

/** Confirms a delete; the POI then leaves the list at once and comes back with a message if it fails. */
@Composable
internal fun LibraryUserPoiDeleteDialog(
    poi: PhoneMapPoi,
    actions: PhoneLibraryActions,
    points: PhoneLibraryPoiPoints,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.map_content_delete_title)) },
        text = { Text(stringResource(R.string.map_content_delete_message, poi.label.orEmpty())) },
        confirmButton = {
            TextButton(
                onClick = {
                    onDismiss()
                    // Gone from the list now; the file is rewritten in the background. This row leaves
                    // composition at once, so the delete must not run in its scope.
                    points.setRemoved(poi.id, true)
                    actions.onDeleteUserPoi(poi) {
                        points.setRemoved(poi.id, false)
                        Toast.makeText(context, R.string.library_poi_delete_failed, Toast.LENGTH_LONG).show()
                    }
                },
                modifier = Modifier.testTag("library-poi-point-delete-confirm"),
            ) { Text(stringResource(R.string.map_content_action_delete)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_action_cancel)) }
        },
    )
}

@Composable
internal fun LibraryRenameTextDialog(
    initial: String,
    onDismiss: () -> Unit,
    onRename: (String) -> Unit,
) {
    var name by rememberSaveable { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.map_content_rename_title)) },
        text = {
            OutlinedTextField(
                name,
                onValueChange = { name = it.take(80) },
                singleLine = true,
                modifier = Modifier.testTag("library-poi-point-rename-name"),
            )
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onRename(name.trim())
                    onDismiss()
                },
                enabled = name.isNotBlank(),
            ) { Text(stringResource(R.string.common_action_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_action_cancel)) } },
    )
}
