package com.glancemap.glancemapcompanionapp.library

import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Download
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.MapLibraryAction

/** One way to add to a Library tab: always in the tab's list menu, and below the list unless switched off there. */
internal enum class LibraryAddEntry(
    val filter: PhoneLibraryFilter,
    @StringRes val label: Int,
    val icon: ImageVector,
    val tag: String,
) {
    ROUTE(PhoneLibraryFilter.GPX, R.string.library_add_gpx, Icons.Filled.Add, "library-add"),
    ROUTE_FOLDER(
        PhoneLibraryFilter.GPX,
        R.string.library_create_folder,
        Icons.Filled.CreateNewFolder,
        "library-new-folder",
    ),
    POI(PhoneLibraryFilter.POIS, R.string.map_tool_shortcut_add_poi, Icons.Filled.Add, "library-add"),
    POI_DOWNLOAD(
        PhoneLibraryFilter.POIS,
        R.string.library_download_pois,
        Icons.Filled.Download,
        "library-download-pois",
    ),
    POI_FOLDER(
        PhoneLibraryFilter.POIS,
        R.string.library_create_folder,
        Icons.Filled.CreateNewFolder,
        "library-new-folder",
    ),
    MAP_IMPORT(PhoneLibraryFilter.MAPS, R.string.library_import_map, Icons.Filled.Add, "library-import-map"),

    /**
     * Opens the region download. That dialog names its map source and lists the other map websites, whose maps
     * arrive as files the user then adds with Import map.
     */
    MAP_DOWNLOAD(
        PhoneLibraryFilter.MAPS,
        R.string.library_download_map,
        Icons.Filled.Download,
        "library-download-map",
    ),
}

/** The open tab's entries, and which of them also show as buttons below the list. */
internal class LibraryAddButtons(
    val entries: List<LibraryAddEntry>,
    val shown: Set<LibraryAddEntry>,
    val enabled: (LibraryAddEntry) -> Boolean,
    val onAdd: (LibraryAddEntry) -> Unit,
    val onShown: (LibraryAddEntry, Boolean) -> Unit,
)

/** Every button shows until it is switched off, so a new user finds them. */
internal class LibraryAddButtonPreferences(
    context: Context,
) {
    private val preferences = context.getSharedPreferences("phone_library_add_buttons", Context.MODE_PRIVATE)

    fun load(): Set<LibraryAddEntry> = LibraryAddEntry.entries.filter { preferences.getBoolean(it.name, true) }.toSet()

    fun save(
        entry: LibraryAddEntry,
        shown: Boolean,
    ) {
        preferences.edit().putBoolean(entry.name, shown).apply()
    }
}

/** Held by the panel, not the menu, so the file picker and the folder dialog outlast the menu. */
@Composable
internal fun rememberLibraryAddButtons(
    state: PhoneLibraryListState,
    actions: PhoneLibraryActions,
    folderId: String?,
): LibraryAddButtons {
    val context = LocalContext.current
    val preferences = remember(context) { LibraryAddButtonPreferences(context.applicationContext) }
    var shown by remember(preferences) { mutableStateOf(preferences.load()) }
    val gpxPicker =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) actions.onImportGpx(uri, false, null)
        }
    var creating by rememberSaveable { mutableStateOf(false) }
    if (creating) {
        LibraryCreateFolderDialog(
            onCreate = { name ->
                actions.organization.onCreateFolder(folderId, name, state.filter)
                creating = false
            },
            onDismiss = { creating = false },
        )
    }
    return LibraryAddButtons(
        entries = LibraryAddEntry.entries.filter { it.filter == state.filter },
        shown = shown,
        // The offline data rescan can take a while; adding files does not depend on it.
        enabled = { if (it.createsFolder) actions.organization.enabled else !state.isImporting },
        onAdd = { entry ->
            when (entry) {
                LibraryAddEntry.ROUTE -> gpxPicker.launch(arrayOf("*/*"))
                LibraryAddEntry.ROUTE_FOLDER, LibraryAddEntry.POI_FOLDER -> creating = true
                LibraryAddEntry.POI -> actions.onMapAction(MapLibraryAction.ADD_POI)
                LibraryAddEntry.POI_DOWNLOAD -> actions.onMapAction(MapLibraryAction.DOWNLOAD_POI)
                LibraryAddEntry.MAP_IMPORT -> actions.onMapAction(MapLibraryAction.IMPORT_MAP)
                LibraryAddEntry.MAP_DOWNLOAD -> actions.onMapAction(MapLibraryAction.DOWNLOAD_BUNDLE)
            }
        },
        onShown = { entry, show ->
            shown = if (show) shown + entry else shown - entry
            preferences.save(entry, show)
        },
    )
}

private val LibraryAddEntry.createsFolder: Boolean
    get() = this == LibraryAddEntry.ROUTE_FOLDER || this == LibraryAddEntry.POI_FOLDER

/** Each entry with the switch of its button; the menu stays open on a switch, so the button is seen to come and go. */
@Composable
internal fun LibraryAddMenuItems(
    adding: LibraryAddButtons,
    close: (() -> Unit) -> () -> Unit,
) {
    adding.entries.forEach { entry ->
        DropdownMenuItem(
            text = { Text(stringResource(entry.label)) },
            leadingIcon = { Icon(entry.icon, contentDescription = null) },
            trailingIcon = {
                val description = stringResource(R.string.library_add_button_shown, stringResource(entry.label))
                Switch(
                    checked = entry in adding.shown,
                    onCheckedChange = { adding.onShown(entry, it) },
                    modifier =
                        Modifier
                            .testTag("${entry.tag}-shown")
                            .semantics { contentDescription = description },
                )
            },
            onClick = close { adding.onAdd(entry) },
            enabled = adding.enabled(entry),
            modifier = Modifier.testTag(entry.tag),
        )
    }
    HorizontalDivider()
}

/** The open tab's buttons that are switched on; no bar once all are off. */
@Composable
internal fun LibraryAddBar(adding: LibraryAddButtons) {
    val shown = adding.entries.filter { it in adding.shown }
    if (shown.isEmpty()) return
    LibrarySlimBar(librarySlimBarHeight()) {
        shown.forEachIndexed { index, entry ->
            if (index > 0) LibrarySlimBarDivider()
            val label = stringResource(entry.label)
            val modifier = Modifier.weight(1f).testTag("${entry.tag}-button")
            if (shown.size > 2) {
                LibrarySlimBarCompactAction(entry.icon, label, adding.enabled(entry), modifier) { adding.onAdd(entry) }
            } else {
                LibrarySlimBarAction(entry.icon, label, adding.enabled(entry), modifier) { adding.onAdd(entry) }
            }
        }
    }
}
