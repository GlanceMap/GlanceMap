package com.glancemap.glancemapcompanionapp.library

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.MapLibraryAction

/** The add button of the Maps tab's bottom bar; Routes and POIs add from their list menu. */
@Composable
internal fun LibraryCategoryAddAction(
    filter: PhoneLibraryFilter,
    importing: Boolean,
    actions: PhoneLibraryActions,
    modifier: Modifier = Modifier,
) {
    val (label, action) =
        when (filter) {
            PhoneLibraryFilter.MAPS -> R.string.library_import_map to MapLibraryAction.IMPORT_MAP
            PhoneLibraryFilter.BUNDLES -> R.string.map_bundle_action_download to MapLibraryAction.DOWNLOAD_BUNDLE
            PhoneLibraryFilter.GPX, PhoneLibraryFilter.POIS -> return
        }
    LibrarySlimBarAction(Icons.Filled.Add, stringResource(label), !importing, modifier) {
        actions.onMapAction(action)
    }
}
