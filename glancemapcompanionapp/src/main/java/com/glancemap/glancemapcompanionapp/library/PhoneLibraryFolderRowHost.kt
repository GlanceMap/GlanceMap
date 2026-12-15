package com.glancemap.glancemapcompanionapp.library

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import com.glancemap.glancemapcompanionapp.map.tools.MapToolsPanelActions
import com.glancemap.glancemapcompanionapp.map.tools.MapToolsPanelState

/** What a folder row needs to draw, toggle and edit its folder, wherever the folder is listed. */
internal data class PhoneLibraryFolderRowHost(
    val state: PhoneLibraryListState,
    val mapState: MapToolsPanelState,
    val mapActions: MapToolsPanelActions,
    val actions: PhoneLibraryActions,
)

internal fun LazyListScope.libraryFolderRows(
    rows: List<PhoneLibraryFolderRowState>,
    host: PhoneLibraryFolderRowHost,
    onOpen: (PhoneLibraryFolder) -> Unit,
) {
    items(rows, key = { "folder/${it.folder.id}" }) { row ->
        LibraryFolderRow(row, host.mapState, host.mapActions, host.actions) { onOpen(row.folder) }
    }
}
