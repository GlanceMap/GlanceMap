package com.glancemap.glancemapcompanionapp.library

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.render.PhoneMapRendererCatalog
import com.glancemap.glancemapcompanionapp.map.tools.MapToolsMapsActions
import com.glancemap.glancemapcompanionapp.map.tools.MapToolsMapsState

/** Online maps scroll sideways as previews above the offline maps, which use the shared Library rows. */
internal fun LazyListScope.libraryMapSourceEntries(
    state: MapToolsMapsState,
    actions: MapToolsMapsActions,
    query: String,
    onOpenOfflineData: (() -> Unit)? = null,
) {
    val onlineSources =
        state.onlineSources.filter {
            PhoneMapRendererCatalog.onlineSourceLabel(it).contains(query.trim(), ignoreCase = true)
        }
    if (onlineSources.isNotEmpty()) {
        item(key = "online-maps") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                LibraryMapSectionHeader(R.string.library_online_maps, hint = R.string.library_online_maps_hint) {
                    val count = onlineSources.size
                    Text(
                        pluralStringResource(R.plurals.library_online_maps_count, count, count),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.testTag("library-online-count"),
                    )
                }
                if (state.isLoading) LinearProgressIndicator(Modifier.fillMaxWidth())
                LibraryOnlineMapCarousel(onlineSources, state, actions)
            }
        }
    }
    item(key = "offline-maps") {
        LibraryMapSectionHeader(R.string.library_offline_maps) {
            // Elevation and routing files shared by maps, plus area downloads, are managed on their own screen.
            if (onOpenOfflineData != null) {
                IconButton(onClick = onOpenOfflineData, modifier = Modifier.testTag("library-offline-data")) {
                    Icon(painterResource(R.drawable.ic_offline_data), stringResource(R.string.library_filter_bundles))
                }
            }
        }
        if (state.offlineMaps.isEmpty() && !state.isLoading) {
            Text(stringResource(R.string.map_source_no_offline_maps))
        }
    }
}

/** Whether a tab without rows says so itself; two tabs already do that in a section of their own. */
internal fun libraryShowsEmptyEntry(
    filter: PhoneLibraryFilter,
    hasOfflineMaps: Boolean,
    loading: Boolean,
): Boolean =
    when (filter) {
        // "My creation" is always shown and carries its own empty state.
        PhoneLibraryFilter.POIS -> false
        // The offline maps section already says there are none yet; a search or folder without a match has to say so.
        PhoneLibraryFilter.MAPS -> loading || hasOfflineMaps
        else -> true
    }

@Composable
private fun LibraryMapSectionHeader(
    @StringRes title: Int,
    @StringRes hint: Int? = null,
    trailing: @Composable () -> Unit = {},
) {
    Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(title), style = MaterialTheme.typography.titleSmall)
            hint?.let { Text(stringResource(it), style = MaterialTheme.typography.bodySmall) }
        }
        trailing()
    }
}
