@file:Suppress("FunctionNaming") // Compose components intentionally use PascalCase names.

package com.glancemap.glancemapcompanionapp.gpxopen

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.WatchNode
import com.glancemap.glancemapcompanionapp.library.PhoneLibraryActivity
import com.glancemap.glancemapcompanionapp.library.PhoneLibraryFilter
import com.glancemap.glancemapcompanionapp.library.PhoneLibraryOrganization
import com.glancemap.glancemapcompanionapp.library.libraryCreateFolderDialog

/** Folder, activity and waypoints: the choices that only make sense when a track is saved. */
@Composable
internal fun PhoneGpxOpenRouteOptions(
    files: List<PhoneGpxOpenFile>,
    state: PhoneGpxOpenSheetState,
    actions: PhoneGpxOpenSheetActions,
) {
    val choices = state.choices
    FolderOption(state.organization, choices.folderId, actions.onCreateFolder) {
        actions.onChoose(choices.copy(folderId = it))
    }
    val activity = choices.activity ?: files.map { it.defaultActivity }.distinct().singleOrNull()
    ActivityOption(activity) { actions.onChoose(choices.copy(activity = it)) }
    val poiCount = files.filter(PhoneGpxOpenFile::hasTrack).sumOf(PhoneGpxOpenFile::poiCount)
    if (poiCount > 0) {
        SwitchRow(
            label = pluralStringResource(R.plurals.gpx_open_waypoints_as_pois, poiCount, poiCount),
            checked = choices.savePois,
            tag = "pois",
        ) { actions.onChoose(choices.copy(savePois = it)) }
    }
}

@Composable
internal fun PhoneGpxOpenSwitch(
    @StringRes label: Int,
    checked: Boolean,
    tag: String,
    onChange: (Boolean) -> Unit,
) = SwitchRow(stringResource(label), checked, tag, onChange)

@Composable
private fun SwitchRow(
    label: String,
    checked: Boolean,
    tag: String,
    onChange: (Boolean) -> Unit,
) {
    OptionRow(
        label,
        Modifier
            .toggleable(checked, role = Role.Switch, onValueChange = onChange)
            .testTag("gpx-open-$tag"),
    ) { Switch(checked = checked, onCheckedChange = null) }
}

@Composable
private fun OptionRow(
    label: String,
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) {
    Row(
        modifier.fillMaxWidth().heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        content()
    }
}

@Composable
private fun ActivityOption(
    activity: PhoneLibraryActivity?,
    onActivity: (PhoneLibraryActivity) -> Unit,
) {
    OptionRow(stringResource(R.string.library_activity_title)) {
        PhoneLibraryActivity.entries.forEach { option ->
            FilterChip(
                selected = option == activity,
                onClick = { onActivity(option) },
                label = { Text(stringResource(option.label)) },
                modifier = Modifier.testTag("gpx-open-activity-${option.name}"),
            )
        }
    }
}

@Composable
private fun FolderOption(
    organization: PhoneLibraryOrganization,
    folderId: String?,
    onCreate: (String) -> Unit,
    onFolder: (String?) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    var creating by rememberSaveable { mutableStateOf(false) }
    val root = stringResource(R.string.library_folder_root)
    OptionRow(stringResource(R.string.gpx_open_folder)) {
        Box {
            MenuButton(organization.folderPath(folderId).ifEmpty { root }, "folder") { expanded = true }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                val pick: (String?) -> Unit = {
                    expanded = false
                    onFolder(it)
                }
                DropdownMenuItem(text = { Text(root) }, onClick = { pick(null) })
                organization.folders.filter { it.category == PhoneLibraryFilter.GPX }.forEach { folder ->
                    DropdownMenuItem(
                        text = { Text(organization.folderPath(folder.id)) },
                        onClick = { pick(folder.id) },
                    )
                }
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.library_create_folder)) },
                    onClick = {
                        expanded = false
                        creating = true
                    },
                )
            }
        }
    }
    if (creating) {
        libraryCreateFolderDialog(
            onCreate = {
                creating = false
                onCreate(it)
            },
            onDismiss = { creating = false },
        )
    }
}

@Composable
internal fun PhoneGpxOpenWatchPicker(
    watch: PhoneGpxOpenWatch,
    onSelect: (WatchNode) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    OptionRow(stringResource(R.string.gpx_open_watch_label)) {
        Box {
            MenuButton(watch.target?.displayName.orEmpty(), "watch-picker") { expanded = true }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                watch.available.forEach { node ->
                    DropdownMenuItem(
                        text = { Text(node.displayName) },
                        onClick = {
                            expanded = false
                            onSelect(node)
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun MenuButton(
    label: String,
    tag: String,
    onClick: () -> Unit,
) {
    TextButton(onClick = onClick, modifier = Modifier.testTag("gpx-open-$tag")) {
        Text(
            label,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 180.dp),
        )
        Icon(Icons.Filled.ArrowDropDown, contentDescription = null)
    }
}
