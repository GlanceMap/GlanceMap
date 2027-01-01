package com.glancemap.glancemapcompanionapp.map.routetools

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R

/**
 * Routing files are missing and Online routing is off: download them for the area, or go online. Once the
 * download dialog was opened, Retry takes Download files' place to route with the new files.
 */
@Composable
internal fun RouteBuilderMissingFilesOffer(actions: PhoneRouteBuilderActions) {
    RouteBuilderText(stringResource(R.string.route_builder_online_offer))
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp).padding(bottom = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
    ) {
        val download = actions.onDownloadFiles
        if (download != null) {
            OutlinedButton(onClick = download) { Text(stringResource(R.string.route_builder_download_files)) }
        } else {
            OutlinedButton(onClick = actions.onRetry) { Text(stringResource(R.string.route_builder_retry)) }
        }
        FilledTonalButton(onClick = actions.onGoOnline) { Text(stringResource(R.string.route_builder_go_online)) }
    }
}
