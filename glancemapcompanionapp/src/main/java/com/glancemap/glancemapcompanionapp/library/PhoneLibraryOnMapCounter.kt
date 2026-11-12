package com.glancemap.glancemapcompanionapp.library

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Map
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.MapToolsPanelState

/** How many of all routes, in every folder, are on the map. Hide all is in the list menu. */
@Composable
internal fun libraryOnMapCounter(
    allItems: List<PhoneLibraryItem>,
    state: MapToolsPanelState,
) {
    val targets = libraryFolderVisibilityTargets(allItems.filter { it.filter == PhoneLibraryFilter.GPX }, state)
    if (targets.isEmpty()) return
    val count = phoneLibraryFolderVisibilityCount(targets.map { it.second })
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .background(colors.secondaryContainer, MaterialTheme.shapes.small)
            .padding(horizontal = 12.dp)
            .heightIn(min = 40.dp)
            .testTag("library-on-map-count"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(Icons.Filled.Map, null, Modifier.size(18.dp), tint = colors.onSecondaryContainer)
        Text(
            stringResource(R.string.library_on_map_count, count.shown, count.total),
            style = MaterialTheme.typography.labelLarge,
            color = colors.onSecondaryContainer,
            modifier = Modifier.weight(1f),
        )
    }
}
