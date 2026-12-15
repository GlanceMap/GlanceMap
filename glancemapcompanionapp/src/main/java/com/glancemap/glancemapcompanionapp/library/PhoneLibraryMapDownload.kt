package com.glancemap.glancemapcompanionapp.library

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.MapLibraryAction

/**
 * Download map opens the region download. That dialog names its map source and lists the other
 * map websites, whose maps arrive as files the user then adds with Import map.
 */
@Composable
internal fun LibraryDownloadMapButton(
    actions: PhoneLibraryActions,
    enabled: Boolean,
    modifier: Modifier = Modifier,
) {
    LibrarySlimBarAction(
        Icons.Filled.Download,
        stringResource(R.string.library_download_map),
        enabled = enabled,
        modifier = modifier.testTag("library-download-map"),
        onClick = { actions.onMapAction(MapLibraryAction.DOWNLOAD_BUNDLE) },
    )
}
