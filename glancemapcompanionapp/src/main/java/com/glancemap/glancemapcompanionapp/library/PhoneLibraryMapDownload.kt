package com.glancemap.glancemapcompanionapp.library

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.MapLibraryAction

/**
 * Download map opens the region download. That dialog names its map source and lists the other
 * map websites, whose maps arrive as files the user then adds with Import map.
 */
@Composable
internal fun libraryDownloadMapButton(
    actions: PhoneLibraryActions,
    enabled: Boolean,
    modifier: Modifier = Modifier,
) {
    OutlinedButton(
        onClick = { actions.onMapAction(MapLibraryAction.DOWNLOAD_BUNDLE) },
        enabled = enabled,
        modifier = modifier.fillMaxWidth().testTag("library-download-map"),
    ) {
        Icon(Icons.Filled.Download, contentDescription = null)
        Spacer(Modifier.width(8.dp))
        Text(stringResource(R.string.library_download_map))
    }
}
