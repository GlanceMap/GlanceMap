package com.glancemap.glancemapcompanionapp.library

import androidx.annotation.StringRes
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsBike
import androidx.compose.material.icons.filled.Hiking
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.settings.phoneActivitySwitchColors

@Composable
internal fun LibraryCreateFolderDialog(
    onCreate: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by rememberSaveable { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.library_create_folder)) },
        text = {
            OutlinedTextField(
                name,
                onValueChange = { name = it.take(80) },
                label = { Text(stringResource(R.string.library_folder_name)) },
                singleLine = true,
                modifier = Modifier.testTag("library-folder-name"),
            )
        },
        confirmButton = {
            TextButton(onClick = { onCreate(name.trim()) }, enabled = name.isNotBlank()) {
                Text(stringResource(R.string.library_folder_create))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_action_cancel)) } },
    )
}

/** The Routes tab's filter chips; [tripsAvailable] adds the Trips chip, always last. */
@Composable
internal fun LibraryGpxGrouping(
    browse: PhoneLibraryBrowseState,
    onBrowse: (PhoneLibraryBrowseState) -> Unit,
    onMap: PhoneLibraryOnMapState,
    onWatchCount: Int,
    tripsAvailable: Boolean = false,
) {
    Row(
        Modifier.horizontalScroll(rememberLibraryChipScroll("gpx")),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        phoneLibraryGpxChips(tripsAvailable).forEach { chip ->
            val selected = browse.isSelected(chip)
            val onClick = { onBrowse(browse.toggled(chip)) }
            when (chip) {
                PhoneLibraryGpxChip.OnMap -> LibraryOnMapChip(onMap, selected, onClick)
                PhoneLibraryGpxChip.OnWatch -> LibraryOnWatchChip(onWatchCount, selected, onClick)
                PhoneLibraryGpxChip.Trips -> LibraryTripsChip(selected, onClick)
                is PhoneLibraryGpxChip.Kind ->
                    LibraryFilterChip(selected, chip.kind.label, "library-kind-${chip.kind.name}", onClick)
                is PhoneLibraryGpxChip.Activity ->
                    LibraryFilterChip(selected, chip.activity.label, "library-activity-${chip.activity.name}", onClick)
            }
        }
    }
}

@Composable
private fun LibraryFilterChip(
    selected: Boolean,
    @StringRes label: Int,
    tag: String,
    onClick: () -> Unit,
) {
    FilterChip(
        selected = selected,
        modifier = Modifier.testTag(tag),
        onClick = onClick,
        label = { Text(stringResource(label), modifier = Modifier.compactFilterLabel()) },
    )
}

private fun Modifier.compactFilterLabel(): Modifier =
    layout { measurable, constraints ->
        val placeable = measurable.measure(constraints)
        val inset = 4.dp.roundToPx()
        layout((placeable.width - 2 * inset).coerceAtLeast(0), placeable.height) {
            placeable.placeRelative(-inset, 0)
        }
    }

@Composable
internal fun LibraryPoiGrouping(
    checkpoints: Boolean,
    modifier: Modifier = Modifier,
    section: PhoneLibraryPoiSection? = null,
    onSection: (PhoneLibraryPoiSection?) -> Unit = {},
    onToggle: () -> Unit,
) {
    Row(
        modifier.horizontalScroll(rememberLibraryChipScroll("pois")),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        FilterChip(
            selected = checkpoints,
            modifier = Modifier.testTag("library-poi-checkpoints"),
            onClick = onToggle,
            label = { Text(stringResource(R.string.hike_checkpoints)) },
        )
        libraryPoiSectionChips.forEach { (chip, tag) ->
            FilterChip(
                selected = !checkpoints && section == chip,
                modifier = Modifier.testTag(tag),
                onClick = {
                    // From Checkpoints, a section chip leaves them and lists that section.
                    if (checkpoints) onToggle()
                    onSection(chip.takeIf { checkpoints || section != it })
                },
                label = { Text(stringResource(chip.label)) },
            )
        }
    }
}

private val libraryPoiSectionChips =
    listOf(
        PhoneLibraryPoiSection.GPX_WAYPOINTS to "library-poi-waypoints",
        PhoneLibraryPoiSection.FILES to "library-poi-files",
    )

@Composable
internal fun LibraryActivitySetting(
    item: PhoneLibraryItem,
    organization: PhoneLibraryOrganization,
    actions: PhoneLibraryOrganizationActions,
) {
    if (item.filter != PhoneLibraryFilter.GPX) return
    val current = organization.entry(item).activity ?: PhoneLibraryActivity.HIKE
    val title = stringResource(R.string.library_activity_title)
    // Hike and Bike on one row; the row is named by the Activity title it replaces.
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().semantics { contentDescription = title }) {
        PhoneLibraryActivity.entries.forEachIndexed { index, activity ->
            SegmentedButton(
                selected = current == activity,
                onClick = { actions.onActivity(item, activity) },
                enabled = actions.enabled,
                shape = SegmentedButtonDefaults.itemShape(index, PhoneLibraryActivity.entries.size),
                colors = phoneActivitySwitchColors(),
                icon = {
                    Icon(
                        activity.icon(),
                        contentDescription = null,
                        modifier = Modifier.size(SegmentedButtonDefaults.IconSize),
                    )
                },
                modifier = Modifier.testTag("library-classify-${activity.name}"),
            ) { Text(stringResource(activity.label)) }
        }
    }
}

private fun PhoneLibraryActivity.icon(): ImageVector =
    when (this) {
        PhoneLibraryActivity.HIKE -> Icons.Filled.Hiking
        PhoneLibraryActivity.BIKE -> Icons.AutoMirrored.Filled.DirectionsBike
    }

@Composable
internal fun LibraryMoveDialog(
    items: List<PhoneLibraryItem>,
    organization: PhoneLibraryOrganization,
    actions: PhoneLibraryOrganizationActions,
    onDismiss: () -> Unit,
) {
    val category = items.firstOrNull()?.filter ?: return
    val move: (String?) -> Unit = { folderId ->
        items.forEach { actions.onMoveItem(it, folderId) }
        onDismiss()
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                items.singleOrNull()?.let { stringResource(R.string.library_move_item, it.title) }
                    ?: pluralStringResource(R.plurals.library_move_items, items.size, items.size),
            )
        },
        text = {
            LazyColumn(Modifier.heightIn(max = 320.dp)) {
                item {
                    TextButton(onClick = { move(null) }, enabled = actions.enabled) {
                        Text(stringResource(R.string.library_folder_root))
                    }
                }
                val folders = organization.folders.filter { it.category == category }
                items(folders.sortedBy { organization.folderPath(it.id) }, key = { it.id }) { folder ->
                    TextButton(
                        onClick = { move(folder.id) },
                        enabled = actions.enabled,
                        modifier = Modifier.testTag("library-move-to-${folder.id}"),
                    ) { Text(organization.folderPath(folder.id)) }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_action_close)) } },
    )
}
