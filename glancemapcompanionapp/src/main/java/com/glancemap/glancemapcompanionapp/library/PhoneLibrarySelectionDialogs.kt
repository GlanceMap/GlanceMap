package com.glancemap.glancemapcompanionapp.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneGpxAppearanceEditState
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneGpxAppearanceOverride
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneGpxAppearanceOverrideDialog
import com.glancemap.glancemapcompanionapp.map.tools.MapToolsGpxState
import com.glancemap.glancemapcompanionapp.map.tools.MapToolsPanelActions
import kotlinx.coroutines.launch

/** One look for every ticked route. It starts from the look they share, or from the general one. */
@Composable
internal fun LibrarySelectionAppearanceDialog(
    selected: PhoneLibrarySelected,
    gpx: MapToolsGpxState,
    mapActions: MapToolsPanelActions,
    onDismiss: () -> Unit,
) {
    val count = selected.items.size
    val keys = selected.items.map(PhoneLibraryItem::organizationKey)
    val shared =
        selected.items
            .map { item ->
                gpx.customization.settingsForFile(
                    item.organizationKey(),
                    gpx.settings,
                    selected.organization,
                    item.routeSortFacts(),
                )
            }.distinct()
            .singleOrNull()
    PhoneGpxAppearanceOverrideDialog(
        title = pluralStringResource(R.plurals.library_selected_count, count, count),
        state =
            PhoneGpxAppearanceEditState(
                shared ?: gpx.settings,
                PhoneGpxAppearanceOverride(),
                R.string.library_selection_appearance_hint,
            ),
        onSave = { change ->
            mapActions.onGpxCustomizationChanged(gpx.customization.withFilesChanged(keys, change))
            onDismiss()
        },
        onDismiss = onDismiss,
    )
}

/** Asks once for all, and warns when files of the user's own folder would go too. */
@Composable
internal fun LibrarySelectionDeleteDialog(
    selected: PhoneLibrarySelected,
    mapActions: MapToolsPanelActions,
    actions: PhoneLibraryActions,
    onDismiss: () -> Unit,
) {
    // The list shrinks while routes are deleted; the question stays about the ones ticked.
    val items = remember { selected.items }
    var busy by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(pluralStringResource(R.plurals.library_selection_delete_title, items.size, items.size)) },
        text = { LibrarySelectionDeleteText(items, failed) },
        confirmButton = {
            TextButton(
                enabled = !busy && !failed,
                modifier = Modifier.testTag("library-selection-delete-confirm"),
                onClick = {
                    scope.launch {
                        busy = true
                        val remaining = deletePhoneLibraryItems(items) { deleteLibraryItem(it, mapActions, actions) }
                        failed = remaining.isNotEmpty()
                        busy = false
                        if (!failed) {
                            onDismiss()
                            selected.selection.onClear()
                        }
                    }
                },
            ) { Text(stringResource(R.string.map_content_action_delete)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !busy) { Text(stringResource(R.string.common_action_cancel)) }
        },
    )
}

@Composable
private fun LibrarySelectionDeleteText(
    items: List<PhoneLibraryItem>,
    failed: Boolean,
) {
    val deviceFiles = phoneLibraryFolderDeletion(items, emptySet()).deviceFiles
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.library_selection_delete_message))
        if (deviceFiles > 0) {
            Text(
                pluralStringResource(R.plurals.library_folder_delete_device_files, deviceFiles, deviceFiles),
                color = MaterialTheme.colorScheme.error,
            )
        }
        if (failed) {
            Text(stringResource(R.string.library_selection_delete_failed), color = MaterialTheme.colorScheme.error)
        }
    }
}
