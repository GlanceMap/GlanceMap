package com.glancemap.glancemapcompanionapp.library

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Download
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.MapLibraryAction

/** What the Routes and POIs menus add: a GPX or a POI, and a folder in the open one. */
internal class LibraryAddActions(
    @StringRes val label: Int,
    val enabled: Boolean,
    val onAdd: () -> Unit,
    /** Null where nothing is downloaded: the Routes menu. */
    val onDownload: (() -> Unit)?,
    val folderEnabled: Boolean,
    val onNewFolder: () -> Unit,
)

@Composable
internal fun rememberLibraryAddActions(
    state: PhoneLibraryListState,
    actions: PhoneLibraryActions,
    browser: PhoneLibraryBrowserPresentation,
): LibraryAddActions {
    val gpxPicker =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) actions.onImportGpx(uri, false, null)
        }
    var creating by rememberSaveable { mutableStateOf(false) }
    if (creating) {
        LibraryCreateFolderDialog(
            onCreate = { name ->
                actions.organization.onCreateFolder(browser.browse.folderId, name, state.filter)
                creating = false
            },
            onDismiss = { creating = false },
        )
    }
    val routes = state.filter == PhoneLibraryFilter.GPX
    return LibraryAddActions(
        label = if (routes) R.string.library_add_gpx else R.string.map_tool_shortcut_add_poi,
        enabled = !state.isImporting,
        onAdd = { if (routes) gpxPicker.launch(arrayOf("*/*")) else actions.onMapAction(MapLibraryAction.ADD_POI) },
        onDownload = { actions.onMapAction(MapLibraryAction.DOWNLOAD_POI) }.takeUnless { routes },
        folderEnabled = actions.organization.enabled,
        onNewFolder = { creating = true },
    )
}

/** First in the Routes and POIs menus, which have no bottom bar. */
@Composable
internal fun LibraryAddMenuItems(
    adding: LibraryAddActions,
    close: (() -> Unit) -> () -> Unit,
) {
    LibraryMenuItem(adding.label, Icons.Filled.Add, "library-add", adding.enabled, close(adding.onAdd))
    adding.onDownload?.let { download ->
        LibraryMenuItem(
            R.string.library_download_pois,
            Icons.Filled.Download,
            "library-download-pois",
            adding.enabled,
            close(download),
        )
    }
    LibraryMenuItem(
        R.string.library_create_folder,
        Icons.Filled.CreateNewFolder,
        "library-new-folder",
        adding.folderEnabled,
        close(adding.onNewFolder),
    )
    HorizontalDivider()
}
