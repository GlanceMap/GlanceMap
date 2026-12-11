package com.glancemap.glancemapcompanionapp.library

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Watch
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.tools.MapToolsPanelActions
import com.glancemap.glancemapcompanionapp.map.tools.MapToolsPanelState

/** Route list order. Newest first keeps the library's own order. */
internal enum class PhoneLibrarySort(
    @StringRes val label: Int,
    /** Only routes have a distance and an ascent to sort by. */
    val routeStat: Boolean = false,
) {
    NEWEST(R.string.library_sort_newest),
    NAME(R.string.library_sort_name),
    DISTANCE(R.string.library_sort_distance, routeStat = true),
    ASCENT(R.string.library_sort_ascent, routeStat = true),
}

/** Routes without stored stats (folder GPX files) go last when sorting by distance or ascent. */
internal fun List<PhoneLibraryItem>.sortedForLibrary(sort: PhoneLibrarySort): List<PhoneLibraryItem> {
    fun stat(
        item: PhoneLibraryItem,
        ascent: Boolean,
    ): Double =
        when (item) {
            is PhoneLibraryItem.Gpx ->
                if (ascent) item.route.summary.elevationGainMeters else item.route.summary.distanceMeters
            is PhoneLibraryItem.FolderGpx -> if (ascent) item.summary?.ascentMeters else item.summary?.distanceMeters
            is PhoneLibraryItem.ReceivedGpx -> if (ascent) item.summary?.ascentMeters else item.summary?.distanceMeters
            else -> null
        } ?: -1.0
    return when (sort) {
        PhoneLibrarySort.NEWEST -> this
        PhoneLibrarySort.NAME -> sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.title })
        PhoneLibrarySort.DISTANCE -> sortedByDescending { stat(it, false) }
        PhoneLibrarySort.ASCENT -> sortedByDescending { stat(it, true) }
    }
}

/** The chosen order is kept per Library tab. */
internal class PhoneLibrarySortPreferences(
    context: Context,
) {
    private val preferences = context.getSharedPreferences("phone_library_sort", Context.MODE_PRIVATE)

    fun load(filter: PhoneLibraryFilter): PhoneLibrarySort =
        PhoneLibrarySort.entries.firstOrNull { it.name == preferences.getString(filter.name, null) }
            ?: PhoneLibrarySort.NEWEST

    fun save(
        filter: PhoneLibraryFilter,
        sort: PhoneLibrarySort,
    ) {
        preferences.edit().putString(filter.name, sort.name).apply()
    }
}

internal data class PhoneLibrarySortState(
    val sort: PhoneLibrarySort,
    val onSort: (PhoneLibrarySort) -> Unit,
)

@Composable
internal fun rememberPhoneLibrarySort(filter: PhoneLibraryFilter): PhoneLibrarySortState {
    val context = LocalContext.current
    val preferences = remember(context) { PhoneLibrarySortPreferences(context.applicationContext) }
    var sort by remember(filter) { mutableStateOf(preferences.load(filter)) }
    return PhoneLibrarySortState(sort) { next ->
        sort = next
        preferences.save(filter, next)
    }
}

/** The open tab's ⋮, set by the list and drawn in the header row beside search and settings. */
@Stable
internal class PhoneLibraryHeaderMenuSlot {
    var content: (@Composable () -> Unit)? by mutableStateOf(null)
}

/**
 * Every tab keeps its list menu, the POIs tab included while Checkpoints or a POI file is open; only
 * the offline bundles screen, which has its own controls, has none.
 */
internal fun libraryListMenuShown(filter: PhoneLibraryFilter): Boolean = filter != PhoneLibraryFilter.BUNDLES

/** Puts the list menu in the header while this list is shown; a null [state] takes it away. */
@Composable
internal fun PublishLibraryListMenu(
    state: PhoneLibraryListState?,
    mapState: MapToolsPanelState,
    mapActions: MapToolsPanelActions,
    actions: PhoneLibraryActions,
    browser: PhoneLibraryBrowserPresentation,
) {
    val slot = actions.headerMenu ?: return
    val content: (@Composable () -> Unit)? =
        state?.let { { LibraryListMenu(it, mapState, mapActions, browser, actions) } }
    SideEffect { slot.content = content }
    DisposableEffect(slot) { onDispose { slot.content = null } }
}

/** Actions on the whole list of a tab: selection for routes, map visibility for routes and POIs, then order. */
@Composable
internal fun LibraryListMenu(
    state: PhoneLibraryListState,
    mapState: MapToolsPanelState,
    mapActions: MapToolsPanelActions,
    browser: PhoneLibraryBrowserPresentation,
    actions: PhoneLibraryActions,
) {
    var expanded by remember { mutableStateOf(false) }
    val close: (() -> Unit) -> () -> Unit = { action ->
        {
            expanded = false
            action()
        }
    }
    Box {
        IconButton(onClick = { expanded = true }, modifier = Modifier.size(40.dp).testTag("library-list-menu")) {
            Icon(Icons.Filled.MoreVert, stringResource(R.string.library_list_options))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            when (state.filter) {
                PhoneLibraryFilter.GPX -> {
                    actions.watchSync?.let { sync ->
                        LibraryMenuItem(
                            R.string.watch_activity_sync_menu,
                            Icons.Filled.Watch,
                            "library-watch-sync",
                            onClick = close(sync.onOpen),
                        )
                        HorizontalDivider()
                    }
                    LibrarySelectionMenuItems(state, browser, close)
                    LibraryVisibilityMenuItems(state, mapState, mapActions, browser, close)
                }
                PhoneLibraryFilter.POIS -> LibraryVisibilityMenuItems(state, mapState, mapActions, browser, close)
                else ->
                    LibraryMenuItem(
                        R.string.library_refresh,
                        Icons.Filled.Refresh,
                        "library-list-refresh",
                        enabled = !state.isLoading && !state.isImporting,
                        onClick = close(actions.onRefresh),
                    )
            }
            HorizontalDivider()
            LibrarySortMenuItems(state.filter, browser, close)
        }
    }
}

@Composable
private fun LibrarySelectionMenuItems(
    state: PhoneLibraryListState,
    browser: PhoneLibraryBrowserPresentation,
    close: (() -> Unit) -> () -> Unit,
) {
    LibraryMenuItem(
        R.string.library_select,
        Icons.Filled.CheckBox,
        "library-list-select",
        onClick = close { browser.selection.onSelectAll(emptyList()) },
    )
    LibraryMenuItem(
        R.string.library_select_all,
        Icons.Filled.DoneAll,
        "library-list-select-all",
        onClick = close { browser.selection.onSelectAll(state.items.filter { it.isRoute() }) },
    )
}

/** Show or hide every route, or every POI file, of the tab on the map. */
@Composable
private fun LibraryVisibilityMenuItems(
    state: PhoneLibraryListState,
    mapState: MapToolsPanelState,
    mapActions: MapToolsPanelActions,
    browser: PhoneLibraryBrowserPresentation,
    close: (() -> Unit) -> () -> Unit,
) {
    val targets = libraryFolderVisibilityTargets(browser.allItems.filter { it.filter == state.filter }, mapState)
    val busy = state.filter == PhoneLibraryFilter.GPX && mapState.gpx.isLoading
    LibraryMenuItem(
        R.string.library_folder_show_all,
        Icons.Filled.Visibility,
        "library-show-all",
        enabled = targets.any { !it.second } && !busy,
        onClick = close { setLibraryFolderVisible(targets, true, mapActions) },
    )
    LibraryMenuItem(
        R.string.library_hide_all_from_map,
        Icons.Filled.VisibilityOff,
        "library-hide-all",
        enabled = targets.any { it.second } && !busy,
        onClick = close { setLibraryFolderVisible(targets, false, mapActions) },
    )
}

/** One row with the current order; tapping it lists the orders in place. Collapsed again when the menu reopens. */
@Composable
private fun LibrarySortMenuItems(
    filter: PhoneLibraryFilter,
    browser: PhoneLibraryBrowserPresentation,
    close: (() -> Unit) -> () -> Unit,
) {
    var choosing by remember { mutableStateOf(false) }
    val expansion =
        stringResource(if (choosing) R.string.settings_section_expanded else R.string.settings_section_collapsed)
    val routes = filter == PhoneLibraryFilter.GPX
    // Online maps are a fixed carousel; only the offline maps below it follow the chosen order.
    val title =
        if (filter == PhoneLibraryFilter.MAPS) R.string.library_sort_offline_maps_by else R.string.library_sort_by
    DropdownMenuItem(
        text = {
            Column {
                Text(stringResource(title))
                Text(
                    stringResource(browser.sort.label),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        leadingIcon = { Icon(Icons.AutoMirrored.Filled.Sort, contentDescription = null) },
        trailingIcon = {
            Icon(if (choosing) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, contentDescription = null)
        },
        onClick = { choosing = !choosing },
        modifier = Modifier.testTag("library-sort").semantics { stateDescription = expansion },
    )
    if (!choosing) return
    PhoneLibrarySort.entries.filter { routes || !it.routeStat }.forEach { sort ->
        DropdownMenuItem(
            text = { Text(stringResource(sort.label)) },
            leadingIcon = { if (sort == browser.sort) Icon(Icons.Filled.Check, contentDescription = null) },
            onClick = close { browser.onSort(sort) },
            modifier = Modifier.testTag("library-sort-${sort.name}").semantics { selected = sort == browser.sort },
        )
    }
}

@Composable
private fun LibraryMenuItem(
    @StringRes label: Int,
    icon: ImageVector,
    tag: String,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    DropdownMenuItem(
        text = { Text(stringResource(label)) },
        leadingIcon = { Icon(icon, contentDescription = null) },
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.testTag(tag),
    )
}

private fun PhoneLibraryItem.isRoute(): Boolean = filter == PhoneLibraryFilter.GPX
