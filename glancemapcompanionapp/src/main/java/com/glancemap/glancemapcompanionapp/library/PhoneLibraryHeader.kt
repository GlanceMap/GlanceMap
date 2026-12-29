package com.glancemap.glancemapcompanionapp.library

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.tools.MapToolContentMode
import com.glancemap.glancemapcompanionapp.map.tools.titleResource

/** Tabs share the remaining width so the search and settings buttons always stay reachable. */
@Composable
internal fun PhoneLibraryHeader(
    selected: PhoneLibraryFilter,
    modifier: Modifier = Modifier,
    actions: PhoneLibraryHeaderActions = PhoneLibraryHeaderActions(),
    onSelect: (PhoneLibraryFilter) -> Unit,
) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        PhoneLibraryTabs(selected, Modifier.weight(1f), onSelect)
        IconButton(
            onClick = actions.onToggleSearch,
            modifier = Modifier.size(40.dp).testTag("library-search-toggle"),
        ) {
            Icon(
                if (actions.searchOpen) Icons.Filled.SearchOff else Icons.Filled.Search,
                stringResource(if (actions.searchOpen) R.string.library_clear_search else R.string.library_search),
            )
        }
        selected.tool?.let { tool ->
            IconButton(
                onClick = { actions.onSettings(tool) },
                modifier = Modifier.size(40.dp).testTag("library-settings"),
            ) {
                Icon(Icons.Filled.Settings, stringResource(tool.titleResource(MapToolContentMode.FEATURE_SETTINGS)))
            }
        }
        actions.menu?.takeIf { libraryListMenuShown(selected) }?.let { menu ->
            // The list publishes its menu one frame after the header is drawn, for example back from settings:
            // keep its place, or the tabs start too wide and visibly shrink.
            Box(Modifier.size(40.dp)) { menu.content?.invoke() }
        }
    }
}

/** Equal-width segmented tabs in a light outline; the green selected thumb slides between them and stays centred. */
@Composable
private fun PhoneLibraryTabs(
    selected: PhoneLibraryFilter,
    modifier: Modifier,
    onSelect: (PhoneLibraryFilter) -> Unit,
) {
    val filters = PhoneLibraryFilter.entries.filterNot { it == PhoneLibraryFilter.BUNDLES }
    val activeFilter = if (selected == PhoneLibraryFilter.BUNDLES) PhoneLibraryFilter.MAPS else selected
    val colors = MaterialTheme.colorScheme
    BoxWithConstraints(
        modifier =
            modifier
                .padding(end = 4.dp)
                .widthIn(max = 360.dp)
                .height(48.dp)
                .selectableGroup()
                .testTag("library-tabs"),
        contentAlignment = Alignment.Center,
    ) {
        val segmentWidth = (maxWidth - trackPadding * 2) / filters.size
        val thumbOffset by animateDpAsState(
            segmentWidth * filters.indexOf(activeFilter).coerceAtLeast(0),
            label = "libraryTabThumb",
        )
        Box(
            Modifier
                .fillMaxWidth()
                .height(40.dp)
                .border(1.dp, colors.outlineVariant, CircleShape)
                .padding(trackPadding),
        ) {
            Box(
                Modifier
                    .offset(x = thumbOffset)
                    .width(segmentWidth)
                    .fillMaxHeight()
                    .background(colors.primary, CircleShape),
            )
        }
        Row(Modifier.fillMaxSize().padding(horizontal = trackPadding)) {
            filters.forEach { filter ->
                PhoneLibraryTab(filter, active = filter == activeFilter, onSelect = onSelect)
            }
        }
    }
}

@Composable
private fun RowScope.PhoneLibraryTab(
    filter: PhoneLibraryFilter,
    active: Boolean,
    onSelect: (PhoneLibraryFilter) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    // Changes along with the sliding thumb, so the name stays readable on the way.
    val textColor by animateColorAsState(
        if (active) colors.onPrimary else colors.onSurfaceVariant,
        label = "libraryTabText",
    )
    Box(
        modifier =
            Modifier
                .weight(1f)
                .fillMaxHeight()
                .selectable(
                    selected = active,
                    // No grey press overlay: the sliding thumb is the tap feedback.
                    interactionSource = null,
                    indication = null,
                    role = Role.Tab,
                    onClick = { onSelect(filter) },
                ).testTag("library-tab-${filter.name}"),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            stringResource(filter.label),
            color = textColor,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
    }
}

private val trackPadding = 4.dp
