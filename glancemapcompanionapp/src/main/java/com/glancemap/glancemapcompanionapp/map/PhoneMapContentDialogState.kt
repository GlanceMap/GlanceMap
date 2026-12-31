package com.glancemap.glancemapcompanionapp.map

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxItem
import com.glancemap.glancemapcompanionapp.map.gpx.isPhoneGpxFolderSourceId
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMap
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPoiSource
import com.glancemap.glancemapcompanionapp.map.popups.PhoneMapPopupDialog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

internal sealed interface PhoneMapManagedContent {
    val displayName: String

    data class OfflineMap(
        val map: PhoneOfflineMap,
    ) : PhoneMapManagedContent {
        override val displayName: String = map.displayName
    }

    data class Gpx(
        val item: PhoneMapGpxItem,
        /** Deleting only removes a GPX folder file from the Library; the user's file stays. */
        val keepsFile: Boolean = false,
    ) : PhoneMapManagedContent {
        override val displayName: String = item.displayName
    }

    data class Poi(
        val source: PhoneMapPoiSource,
    ) : PhoneMapManagedContent {
        override val displayName: String = source.fileName
    }
}

/**
 * This GPX when it is the user's own file: the GPX folder is read in place, so there is no copy to delete and the
 * user chooses between removing it from the Library and deleting the file. Null for maps, POIs and Library routes,
 * which are the app's copies.
 */
internal fun PhoneMapManagedContent.gpxFolderFileOrNull(): PhoneMapManagedContent.Gpx? {
    val gpx = this as? PhoneMapManagedContent.Gpx
    return gpx?.takeIf { isPhoneGpxFolderSourceId(it.item.id) }
}

private fun PhoneMapManagedContent.renameValue(): String =
    when (this) {
        is PhoneMapManagedContent.OfflineMap ->
            map.displayName.removeKnownExtension(if (map.isMbtiles) ".mbtiles" else ".map")
        is PhoneMapManagedContent.Gpx -> item.displayName.removeKnownExtension(".gpx")
        is PhoneMapManagedContent.Poi -> source.fileName.removeKnownExtension(".poi")
    }

private fun String.removeKnownExtension(extension: String): String =
    takeIf { endsWith(extension, ignoreCase = true) }
        ?.dropLast(extension.length)
        ?: this

/** Finds this file again in the lists after the screen was rebuilt. */
private fun PhoneMapManagedContent.savedId(): String =
    when (this) {
        is PhoneMapManagedContent.OfflineMap -> "map/${map.selectionIdentity}"
        is PhoneMapManagedContent.Gpx -> "gpx/${item.id}"
        is PhoneMapManagedContent.Poi -> "poi/${source.fileName}"
    }

internal class PhoneMapContentDialogState {
    var renameTarget by mutableStateOf<PhoneMapManagedContent?>(null)
    var deleteTarget by mutableStateOf<PhoneMapManagedContent?>(null)
    var name by mutableStateOf("")
    var error by mutableStateOf<String?>(null)
    var busy by mutableStateOf(false)

    /** The file whose rename was open before the screen was rebuilt, until the lists hold it again. */
    private var waitingRename: String? = null

    fun openRename(target: PhoneMapManagedContent) {
        waitingRename = null
        renameTarget = target
        name = target.renameValue()
        error = null
    }

    /** Reopens a rename with the typed name after the phone rotated or folded, once its file is listed. */
    fun restoreRename(
        maps: List<PhoneOfflineMap>,
        gpx: List<PhoneMapGpxItem>,
        pois: List<PhoneMapPoiSource>,
    ) {
        val id = waitingRename ?: return
        val contents =
            maps.asSequence().map(PhoneMapManagedContent::OfflineMap) +
                gpx.asSequence().map { PhoneMapManagedContent.Gpx(it) } +
                pois.asSequence().map(PhoneMapManagedContent::Poi)
        renameTarget = contents.firstOrNull { it.savedId() == id } ?: return
        waitingRename = null
    }

    fun openDelete(target: PhoneMapManagedContent) {
        deleteTarget = target
        error = null
    }

    companion object {
        val Saver =
            listSaver<PhoneMapContentDialogState, String>(
                save = { state ->
                    val id = state.renameTarget?.savedId() ?: state.waitingRename
                    id?.let { listOf(it, state.name) }.orEmpty()
                },
                restore = { (id, typedName) ->
                    PhoneMapContentDialogState().apply {
                        waitingRename = id
                        name = typedName
                    }
                },
            )
    }
}

@Composable
internal fun rememberPhoneMapContentDialogState(
    maps: List<PhoneOfflineMap>,
    gpx: List<PhoneMapGpxItem>,
    pois: List<PhoneMapPoiSource>,
): PhoneMapContentDialogState {
    val state = rememberSaveable(saver = PhoneMapContentDialogState.Saver) { PhoneMapContentDialogState() }
    SideEffect { state.restoreRename(maps, gpx, pois) }
    return state
}

@Composable
internal fun PhoneMapContentDialogs(
    state: PhoneMapContentDialogState,
    visible: Boolean,
    scope: CoroutineScope,
    renameContent: suspend (PhoneMapManagedContent, String) -> Unit,
    deleteContent: suspend (PhoneMapManagedContent) -> Unit,
) {
    val renameFailedMessage = stringResource(R.string.map_content_rename_failed)
    val deleteFailedMessage = stringResource(R.string.map_content_delete_failed)

    state.renameTarget?.takeIf { visible }?.let { target ->
        PhoneMapContentRenameDialog(
            state = state,
            onDismiss = {
                state.renameTarget = null
                state.error = null
            },
            onConfirm = {
                scope.launch {
                    state.busy = true
                    state.error = null
                    runCatching { renameContent(target, state.name) }
                        .onSuccess {
                            state.renameTarget = null
                            state.error = null
                        }.onFailure { error ->
                            state.error = error.message?.takeIf(String::isNotBlank) ?: renameFailedMessage
                        }
                    state.busy = false
                }
            },
        )
    }

    state.deleteTarget?.takeIf { visible }?.let { target ->
        PhoneMapContentDeleteDialog(
            target = target,
            error = state.error,
            busy = state.busy,
            onDismiss = {
                state.deleteTarget = null
                state.error = null
            },
            onConfirm = { choice ->
                scope.launch {
                    state.busy = true
                    state.error = null
                    runCatching { deleteContent(choice) }
                        .onSuccess {
                            state.deleteTarget = null
                            state.error = null
                        }.onFailure { error ->
                            state.error = error.message?.takeIf(String::isNotBlank) ?: deleteFailedMessage
                        }
                    state.busy = false
                }
            },
        )
    }
}

@Composable
internal fun PhoneMapContentRenameDialog(
    state: PhoneMapContentDialogState,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    PhoneMapPopupDialog(
        title = stringResource(R.string.map_content_rename_title),
        onDismiss = { if (!state.busy) onDismiss() },
        dismissEnabled = !state.busy,
        text = {
            Column {
                OutlinedTextField(
                    value = state.name,
                    onValueChange = {
                        state.name = it
                        state.error = null
                    },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    enabled = !state.busy,
                    isError = state.error != null,
                )
                state.error?.let { message -> Text(message) }
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm, enabled = !state.busy) {
                Text(stringResource(R.string.map_content_action_rename))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !state.busy) {
                Text(stringResource(R.string.map_poi_cancel))
            }
        },
    )
}

/** [onConfirm] gets the target, or for a GPX folder file the choice the user made about the file. */
@Composable
internal fun PhoneMapContentDeleteDialog(
    target: PhoneMapManagedContent,
    error: String?,
    busy: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (PhoneMapManagedContent) -> Unit,
) {
    val folderFile = target.gpxFolderFileOrNull()
    val title =
        if (folderFile == null) R.string.map_content_delete_title else R.string.map_gpx_folder_file_remove_title
    PhoneMapPopupDialog(
        title = stringResource(title),
        onDismiss = { if (!busy) onDismiss() },
        dismissEnabled = !busy,
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (folderFile == null) {
                    Text(stringResource(R.string.map_content_delete_message, target.displayName))
                } else {
                    PhoneGpxFolderFileRemoveText(folderFile)
                }
                error?.let { message -> Text(message) }
            }
        },
        confirmButton = {
            if (folderFile == null) {
                TextButton(onClick = { onConfirm(target) }, enabled = !busy) {
                    Text(stringResource(R.string.map_content_action_delete))
                }
            } else {
                PhoneGpxFolderFileRemoveButtons(folderFile, busy, onDismiss, onConfirm)
            }
        },
        dismissButton =
            if (folderFile == null) {
                {
                    TextButton(onClick = onDismiss, enabled = !busy) {
                        Text(stringResource(R.string.map_poi_cancel))
                    }
                }
            } else {
                null
            },
    )
}

@Composable
private fun PhoneGpxFolderFileRemoveText(file: PhoneMapManagedContent.Gpx) {
    Text(file.displayName)
    Text(stringResource(R.string.map_gpx_folder_file_remove_hint))
    if (file.item.isEditable) {
        Text(
            stringResource(R.string.map_gpx_folder_file_delete_hint),
            color = MaterialTheme.colorScheme.error,
        )
    }
}

/** Stacked, because the labels are too long for one row. A read-only folder offers no file delete. */
@Composable
private fun PhoneGpxFolderFileRemoveButtons(
    file: PhoneMapManagedContent.Gpx,
    busy: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (PhoneMapManagedContent) -> Unit,
) {
    Column(horizontalAlignment = Alignment.End) {
        TextButton(onClick = { onConfirm(file.copy(keepsFile = true)) }, enabled = !busy) {
            Text(stringResource(R.string.map_gpx_folder_file_remove))
        }
        if (file.item.isEditable) {
            TextButton(
                onClick = { onConfirm(file) },
                enabled = !busy,
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
            ) {
                Text(stringResource(R.string.map_gpx_folder_file_delete))
            }
        }
        TextButton(onClick = onDismiss, enabled = !busy) {
            Text(stringResource(R.string.map_poi_cancel))
        }
    }
}
