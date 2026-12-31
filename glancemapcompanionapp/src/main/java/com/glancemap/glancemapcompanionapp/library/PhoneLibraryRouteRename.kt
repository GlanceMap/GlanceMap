package com.glancemap.glancemapcompanionapp.library

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.glancemap.glancemapcompanionapp.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/**
 * The saved route being renamed. Kept above the list, not in the route's row: after the phone rotates or folds that
 * row may be off screen, and the pop-up must stay open with the typed name.
 */
@Stable
internal class PhoneLibraryRouteRename(
    private val key: MutableState<String?>,
) {
    fun open(item: PhoneLibraryItem) {
        key.value = item.key
    }

    fun close() {
        key.value = null
    }

    fun route(items: List<PhoneLibraryItem>): PhoneLibraryItem.Gpx? {
        val renamed = items.firstOrNull { it.key == key.value }
        return renamed as? PhoneLibraryItem.Gpx
    }
}

@Composable
internal fun rememberPhoneLibraryRouteRename(): PhoneLibraryRouteRename {
    val key = rememberSaveable { mutableStateOf<String?>(null) }
    return remember(key) { PhoneLibraryRouteRename(key) }
}

/** The rename pop-up while [rename] is open for one of [items]. */
@Composable
internal fun LibraryRouteRenameDialog(
    rename: PhoneLibraryRouteRename,
    items: List<PhoneLibraryItem>,
    onRenameRoute: suspend (String, String) -> Unit,
) {
    rename.route(items)?.let { LibraryGpxRenameDialog(it, onRenameRoute, rename::close) }
}

@Composable
private fun LibraryGpxRenameDialog(
    item: PhoneLibraryItem.Gpx,
    onRenameRoute: suspend (String, String) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by rememberSaveable(item.route.id) { mutableStateOf(item.route.displayName) }
    var busy by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val failureMessage = stringResource(R.string.map_content_rename_failed)

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(stringResource(R.string.map_content_rename_title)) },
        text = {
            Column {
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        failed = false
                    },
                    label = { Text(stringResource(R.string.map_poi_name_hint)) },
                    singleLine = true,
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth().testTag("library-gpx-rename-name"),
                )
                if (failed) Text(failureMessage)
            }
        },
        confirmButton = {
            TextButton(
                enabled = !busy && name.isNotBlank(),
                modifier = Modifier.testTag("library-gpx-rename-confirm"),
                onClick = {
                    scope.launch {
                        busy = true
                        failed = false
                        try {
                            onRenameRoute(item.route.id, name.trim())
                            onDismiss()
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                            failed = true
                        } finally {
                            busy = false
                        }
                    }
                },
            ) { Text(stringResource(R.string.common_action_save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !busy) {
                Text(stringResource(R.string.common_action_cancel))
            }
        },
    )
}
