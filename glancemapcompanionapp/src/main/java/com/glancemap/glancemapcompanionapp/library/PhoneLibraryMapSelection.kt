package com.glancemap.glancemapcompanionapp.library

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.MapToolsMapsActions
import com.glancemap.glancemapcompanionapp.map.MapToolsMapsState
import com.glancemap.glancemapcompanionapp.map.PhoneMapRendererCatalog

/** Online maps scroll sideways as previews above the offline maps, which use the shared Library rows. */
internal fun LazyListScope.libraryMapSourceEntries(
    state: MapToolsMapsState,
    actions: MapToolsMapsActions,
    query: String,
) {
    val onlineSources =
        state.onlineSources.filter {
            PhoneMapRendererCatalog.onlineSourceLabel(it).contains(query.trim(), ignoreCase = true)
        }
    if (onlineSources.isNotEmpty()) {
        item(key = "online-maps") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                libraryMapSectionHeader(R.string.library_online_maps, R.string.library_online_maps_hint)
                if (state.isLoading) LinearProgressIndicator(Modifier.fillMaxWidth())
                libraryOnlineMapCarousel(onlineSources, state, actions)
            }
        }
    }
    item(key = "offline-maps") {
        libraryMapSectionHeader(R.string.library_offline_maps, R.string.library_offline_maps_hint)
        if (state.offlineMaps.isEmpty() && !state.isLoading) {
            Text(stringResource(R.string.map_source_no_offline_maps))
        }
    }
}

@Composable
private fun libraryMapSectionHeader(
    @StringRes title: Int,
    @StringRes hint: Int,
) {
    Column(Modifier.padding(top = 8.dp)) {
        Text(stringResource(title), style = MaterialTheme.typography.titleSmall)
        Text(stringResource(hint), style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
internal fun libraryOfflineDataRow(onOpen: () -> Unit) {
    Card(onClick = onOpen, modifier = Modifier.fillMaxWidth().padding(top = 8.dp).testTag("library-offline-data")) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.library_filter_bundles),
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.titleMedium,
            )
            Icon(Icons.Filled.ChevronRight, contentDescription = null)
        }
    }
}
