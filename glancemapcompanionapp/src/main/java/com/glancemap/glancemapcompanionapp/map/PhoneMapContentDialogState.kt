package com.glancemap.glancemapcompanionapp.map

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxItem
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
    ) : PhoneMapManagedContent {
        override val displayName: String = item.displayName
    }

    data class Poi(
        val source: PhoneMapPoiSource,
    ) : PhoneMapManagedContent {
        override val displayName: String = source.fileName
    }
}

private fun PhoneMapManagedContent.renameValue(): String =
    when (this) {
        is PhoneMapManagedContent.OfflineMap -> map.displayName.removeKnownExtension(".map")
        is PhoneMapManagedContent.Gpx -> item.displayName.removeKnownExtension(".gpx")
        is PhoneMapManagedContent.Poi -> source.fileName.removeKnownExtension(".poi")
    }

private fun String.removeKnownExtension(extension: String): String =
    takeIf { endsWith(extension, ignoreCase = true) }
        ?.dropLast(extension.length)
        ?: this

internal class PhoneMapContentDialogState {
    var renameTarget by mutableStateOf<PhoneMapManagedContent?>(null)
    var deleteTarget by mutableStateOf<PhoneMapManagedContent?>(null)
    var name by mutableStateOf("")
    var error by mutableStateOf<String?>(null)
    var busy by mutableStateOf(false)

    fun openRename(target: PhoneMapManagedContent) {
        renameTarget = target
        name = target.renameValue()
        error = null
    }

    fun openDelete(target: PhoneMapManagedContent) {
        deleteTarget = target
        error = null
    }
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
            name = target.displayName,
            error = state.error,
            busy = state.busy,
            onDismiss = {
                state.deleteTarget = null
                state.error = null
            },
            onConfirm = {
                scope.launch {
                    state.busy = true
                    state.error = null
                    runCatching { deleteContent(target) }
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

@Composable
internal fun PhoneMapContentDeleteDialog(
    name: String,
    error: String?,
    busy: Boolean,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    PhoneMapPopupDialog(
        title = stringResource(R.string.map_content_delete_title),
        onDismiss = { if (!busy) onDismiss() },
        dismissEnabled = !busy,
        text = {
            Column {
                Text(stringResource(R.string.map_content_delete_message, name))
                error?.let { message -> Text(message) }
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm, enabled = !busy) {
                Text(stringResource(R.string.map_content_action_delete))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !busy) {
                Text(stringResource(R.string.map_poi_cancel))
            }
        },
    )
}
