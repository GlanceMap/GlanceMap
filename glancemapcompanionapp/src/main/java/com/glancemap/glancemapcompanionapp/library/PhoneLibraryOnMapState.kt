package com.glancemap.glancemapcompanionapp.library

import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Map
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.tools.MapToolsPanelState

/** Routes, in every folder, that can go on the map: which are shown, and how many there are. */
internal data class PhoneLibraryOnMapState(
    val shownKeys: Set<String>,
    val total: Int,
)

internal fun phoneLibraryOnMapState(
    allItems: List<PhoneLibraryItem>,
    state: MapToolsPanelState,
): PhoneLibraryOnMapState {
    val targets = libraryFolderVisibilityTargets(allItems.filter { it.filter == PhoneLibraryFilter.GPX }, state)
    return PhoneLibraryOnMapState(
        shownKeys = targets.filter { it.second }.map { it.first.key }.toSet(),
        total = targets.size,
    )
}

/** Compact "on map" count; tapping it lists only the routes shown on the map. Hide all is in the list menu. */
@Composable
internal fun LibraryOnMapChip(
    onMap: PhoneLibraryOnMapState,
    selected: Boolean,
    onClick: () -> Unit,
) {
    // Stays visible while selected so the filter can always be turned off.
    if (onMap.total == 0 && !selected) return
    val description = stringResource(R.string.library_on_map_count, onMap.shownKeys.size, onMap.total)
    FilterChip(
        selected = selected,
        onClick = onClick,
        leadingIcon = { Icon(Icons.Filled.Map, contentDescription = null, modifier = Modifier.size(18.dp)) },
        label = { Text("${onMap.shownKeys.size}/${onMap.total}") },
        modifier = Modifier.testTag("library-on-map-filter").semantics { contentDescription = description },
    )
}
