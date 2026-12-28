package com.glancemap.glancemapcompanionapp.library

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Terrain
import androidx.compose.material.icons.outlined.Terrain
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPoi
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPoiIcon
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPoiSource
import com.glancemap.glancemapcompanionapp.map.poi.phoneMapPoiCategoryIcon
import com.glancemap.glancemapcompanionapp.map.poi.phoneMapPoiCategoryLabel
import com.glancemap.glancemapcompanionapp.map.poi.stillListedIn
import com.glancemap.glancemapcompanionapp.map.poi.withoutRemoved
import com.glancemap.glancemapcompanionapp.map.tools.MapToolsPanelActions
import com.glancemap.glancemapcompanionapp.map.tools.MapToolsPanelState
import com.glancemap.glancemapcompanionapp.refuges.PoiSqliteCategory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

internal fun LazyListScope.libraryPoiDrillEntries(
    state: PhoneLibraryListState,
    mapState: MapToolsPanelState,
    mapActions: MapToolsPanelActions,
    actions: PhoneLibraryActions,
    browser: PhoneLibraryBrowserPresentation,
) {
    val browse = browser.browse
    val points = browser.poiPoints
    val source = mapState.poi.sources.firstOrNull { it.fileName == browse.poiFile } ?: return
    val categoryId = browse.poiCategoryId
    item(key = "poi-header") {
        LibraryPoiHeader(
            source,
            categoryId,
            showAll = { LibraryPoiShowAllChip(source, categoryId, actions, mapActions) },
        ) { browser.navigation.onBrowse(browse.poiParent(source)) }
        LibraryMessage(state)
    }
    val listed = source.listedPoiCategory(categoryId)
    if (listed == null) {
        items(source.childCategories(categoryId), key = { "poi-category/${it.id}" }) { category ->
            LibraryPoiCategoryRow(source, category, actions, mapActions) {
                browser.navigation.onBrowse(browse.copy(poiCategoryId = category.id, query = ""))
            }
        }
        return
    }
    val loaded = points?.takeIf { it.fileName == source.fileName && it.categoryId == listed.categoryId }?.points
    when {
        loaded == null -> item(key = "poi-points-loading") { CircularProgressIndicator(Modifier.padding(12.dp)) }
        loaded.isEmpty() -> item(key = "poi-points-none") { Text(stringResource(R.string.library_poi_none_here)) }
        else -> {
            // One lazy row per POI, so opening a category of hundreds only composes the rows on screen,
            // and switching one POI recomposes the visible rows instead of the whole list.
            items(loaded, key = { "poi-point/${it.id}" }) { poi ->
                val row =
                    PhoneLibraryPoiPointRow(
                        poi = poi,
                        editable = source.isUserPlaces,
                        shown = source.isPoiShown(poi, listed.categoryId),
                        tapToCenterEnabled = mapState.poi.settings.poiListTapToCenterEnabled,
                    )
                LibraryPoiPointRow(row, actions, points) { mapActions.onShowPoi(poi) }
            }
        }
    }
}

/** The category whose POIs a drill level lists, or `null` where it lists sub-categories instead. */
private data class PhoneLibraryListedPoiCategory(
    val categoryId: Int?,
    val scope: Set<Int>,
)

private fun PhoneMapPoiSource.listedPoiCategory(categoryId: Int?): PhoneLibraryListedPoiCategory? {
    if (!listsPois(categoryId)) return null
    val listed = categoryId ?: childCategories(null).singleOrNull()?.id
    val scope = listed?.let(::categoryTree) ?: categories.map(PoiSqliteCategory::id).toSet()
    return PhoneLibraryListedPoiCategory(listed, scope)
}

/** POIs loaded for the open category; held above the lazy list so each POI can be its own row. */
internal data class PhoneLibraryPoiPoints(
    val fileName: String,
    val categoryId: Int?,
    val points: List<PhoneMapPoi>?,
    val reload: () -> Unit,
    /** Takes a POI off the list at once while its delete runs, or puts it back with `false`. */
    val setRemoved: (String, Boolean) -> Unit = { _, _ -> },
)

/** Loads the POIs of the category the POI browser has open, if it lists POIs rather than folders. */
@Composable
internal fun rememberLibraryPoiPoints(
    filter: PhoneLibraryFilter,
    browse: PhoneLibraryBrowseState,
    mapState: MapToolsPanelState,
    actions: PhoneLibraryActions,
): PhoneLibraryPoiPoints? {
    val source =
        mapState.poi.sources
            .takeIf { filter == PhoneLibraryFilter.POIS }
            ?.firstOrNull { it.fileName == browse.poiFile }
    val listed = source?.listedPoiCategory(browse.poiCategoryId)
    val fileName = source?.fileName
    var revision by remember { mutableIntStateOf(0) }
    var removed by remember(fileName, listed?.scope) { mutableStateOf(emptySet<String>()) }
    val loadKey = fileName to listed?.scope
    // Keyed on the file and category only: switching POIs or categories must not reload the list. A reload of
    // the same list keeps the rows on screen until it is done, so a delete does not flash the spinner.
    val loaded by produceState<Pair<Any?, List<PhoneMapPoi>>?>(
        null,
        fileName,
        listed?.scope,
        source?.poiCount,
        revision,
    ) {
        if (value?.first != loadKey) value = null
        if (fileName == null || listed == null) return@produceState
        val points =
            try {
                actions.loadCategoryPois(fileName, listed.scope)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                emptyList()
            }
        removed = removed.stillListedIn(points)
        value = loadKey to points
    }
    if (fileName == null || listed == null) return null
    val points = loaded?.takeIf { it.first == loadKey }?.second?.withoutRemoved(removed)
    return PhoneLibraryPoiPoints(
        fileName = fileName,
        categoryId = listed.categoryId,
        points = points,
        reload = { revision++ },
        setRemoved = { id, isRemoved -> removed = if (isRemoved) removed + id else removed - id },
    )
}

@Composable
private fun LibraryPoiHeader(
    source: PhoneMapPoiSource,
    categoryId: Int?,
    showAll: @Composable () -> Unit,
    onBack: () -> Unit,
) {
    val path =
        buildList {
            var current = source.categories.firstOrNull { it.id == categoryId }
            while (current != null) {
                add(0, current)
                val parentId = current.parentId
                current = source.categories.firstOrNull { it.id == parentId }
            }
        }.map { phoneMapPoiCategoryLabel(it) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack, modifier = Modifier.testTag("library-poi-back")) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.library_folder_parent))
        }
        Text(
            (listOf(source.fileName.removeSuffix(".poi")) + path).joinToString(" / "),
            Modifier.weight(1f),
            style = MaterialTheme.typography.titleMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        showAll()
    }
}

@Composable
private fun LibraryPoiShowAllChip(
    source: PhoneMapPoiSource,
    categoryId: Int?,
    actions: PhoneLibraryActions,
    mapActions: MapToolsPanelActions,
) {
    val toggle = source.visibilityState(categoryId)
    LibraryShowAllChip(toggle, source.visibilityCount(categoryId), "library-poi-show-all") {
        setPoiScopeVisible(source, categoryId, toggle != ToggleableState.On, actions, mapActions)
    }
}

@Composable
private fun LibraryPoiCategoryRow(
    source: PhoneMapPoiSource,
    category: PoiSqliteCategory,
    actions: PhoneLibraryActions,
    mapActions: MapToolsPanelActions,
    onOpen: () -> Unit,
) {
    val toggle = source.visibilityState(category.id)
    val count = source.visibilityCount(category.id)
    val hasChildren = source.childCategories(category.id).isNotEmpty()
    val label = phoneMapPoiCategoryLabel(category)
    val description = stringResource(R.string.library_show_on_map, label)
    Card(
        onClick = onOpen,
        colors = libraryRowColors(),
        border = libraryRowBorder(),
        modifier = Modifier.fillMaxWidth().testTag("library-poi-category-${category.id}"),
    ) {
        Row(Modifier.libraryRowContent(), verticalAlignment = Alignment.CenterVertically) {
            // A leaf's switch is the category's own on/off: POIs hidden one by one inside it only lower
            // its count, so hiding one does not show the category as off nor undo it on the next tap.
            val categoryOn = source.listedScopeShown(category.id)
            val onToggle = {
                val visible = if (hasChildren) toggle != ToggleableState.On else !categoryOn
                setPoiScopeVisible(source, category.id, visible, actions, mapActions)
            }
            val toggleModifier =
                Modifier
                    .testTag("library-poi-category-visibility-${category.id}")
                    .semantics { contentDescription = description }
            if (hasChildren) {
                TriStateCheckbox(state = toggle, onClick = onToggle, modifier = toggleModifier)
            } else {
                Switch(
                    checked = categoryOn,
                    onCheckedChange = { onToggle() },
                    modifier = toggleModifier,
                )
            }
            Spacer(Modifier.width(8.dp))
            val icon = phoneMapPoiCategoryIcon(category)
            if (hasChildren && icon == PhoneMapPoiIcon.GENERIC) {
                Icon(
                    Icons.Filled.Folder,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp),
                )
            } else {
                LibraryPoiTypeBadge(icon, 24.dp)
            }
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.titleMedium, maxLines = 2)
                Text(
                    stringResource(R.string.library_folder_count, count.shown, count.total),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            LibraryPoiFarToggle(source, category, actions)
            Icon(Icons.Filled.ChevronRight, contentDescription = null, modifier = Modifier.padding(end = 8.dp))
        }
    }
}

/**
 * The category's "Show from far away" switch: on, its POIs also show between zoom 7 and 10, where the
 * map otherwise shows none. It covers the category and its sub-categories, like the visibility switch.
 */
@Composable
private fun LibraryPoiFarToggle(
    source: PhoneMapPoiSource,
    category: PoiSqliteCategory,
    actions: PhoneLibraryActions,
) {
    val tree = source.categoryTree(category.id)
    val far = source.farCategoryIds.containsAll(source.placeCategories(category.id))
    val description = stringResource(R.string.library_poi_show_from_far, phoneMapPoiCategoryLabel(category))
    IconToggleButton(
        checked = far,
        onCheckedChange = { actions.onPoiCategoriesFar(source.fileName, tree, it) },
        modifier =
            Modifier
                .testTag("library-poi-category-far-${category.id}")
                .semantics { contentDescription = description },
    ) {
        Icon(
            if (far) Icons.Filled.Terrain else Icons.Outlined.Terrain,
            contentDescription = null,
            tint = if (far) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private data class PhoneLibraryPoiPointRow(
    val poi: PhoneMapPoi,
    val editable: Boolean,
    val shown: Boolean,
    val tapToCenterEnabled: Boolean,
)

@Composable
private fun LibraryPoiPointRow(
    row: PhoneLibraryPoiPointRow,
    actions: PhoneLibraryActions,
    points: PhoneLibraryPoiPoints,
    onShow: () -> Unit,
) {
    val poi = row.poi
    val scope = rememberCoroutineScope()
    val name = poi.label ?: stringResource(R.string.library_poi_unnamed)
    val description = stringResource(R.string.library_show_on_map, name)
    val tapModifier =
        if (row.tapToCenterEnabled) Modifier.clickable(role = Role.Button, onClick = onShow) else Modifier
    Card(
        colors = libraryRowColors(),
        border = libraryRowBorder(),
        modifier =
            Modifier
                .fillMaxWidth()
                .testTag("library-poi-point-${poi.id}")
                .then(tapModifier),
    ) {
        Row(Modifier.libraryRowContent(), verticalAlignment = Alignment.CenterVertically) {
            // Flip at once; the saved state replaces it when the source updates, or puts it back on failure.
            var pending by remember(poi.id, row.shown) { mutableStateOf<Boolean?>(null) }
            Switch(
                checked = pending ?: row.shown,
                onCheckedChange = { visible ->
                    pending = visible
                    scope.launch {
                        if (runCatching { actions.onPoiVisible(poi, visible) }.isFailure) pending = null
                    }
                },
                modifier =
                    Modifier
                        .testTag("library-poi-point-visibility-${poi.id}")
                        .semantics { contentDescription = description },
            )
            Spacer(Modifier.width(8.dp))
            LibraryPoiTypeBadge(poi.icon, 28.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f).padding(vertical = 4.dp)) {
                Text(
                    name,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                poi.details?.typeLabel?.takeIf { it.isNotBlank() }?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall)
                }
            }
            if (row.editable) LibraryUserPoiMenu(poi, actions, points)
        }
    }
}

@Composable
private fun LibraryUserPoiMenu(
    poi: PhoneMapPoi,
    actions: PhoneLibraryActions,
    points: PhoneLibraryPoiPoints,
) {
    var expanded by remember { mutableStateOf(false) }
    var renaming by rememberSaveable(poi.id) { mutableStateOf(false) }
    var deleting by rememberSaveable(poi.id) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    Box {
        IconButton(onClick = { expanded = true }, modifier = Modifier.testTag("library-poi-point-menu-${poi.id}")) {
            Icon(Icons.Filled.MoreVert, stringResource(R.string.library_more_options))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.map_content_action_rename)) },
                leadingIcon = { Icon(Icons.Filled.Edit, contentDescription = null) },
                onClick = {
                    expanded = false
                    renaming = true
                },
            )
            HorizontalDivider()
            LibraryMenuDeleteItem(
                onClick = {
                    expanded = false
                    deleting = true
                },
            )
        }
    }
    if (renaming) {
        LibraryRenameTextDialog(poi.label.orEmpty(), onDismiss = { renaming = false }) { name ->
            scope.launch {
                runCatching { actions.onRenameUserPoi(poi, name) }
                points.reload()
            }
        }
    }
    if (deleting) LibraryUserPoiDeleteDialog(poi, actions, points) { deleting = false }
}

/** A POI file's ⋮, grouped like the route menu: rename, then move to a folder, then Delete in the error colour. */
@Composable
internal fun LibraryPoiFileMenu(
    row: PhoneLibraryRowState,
    source: PhoneMapPoiSource,
    mapActions: MapToolsPanelActions,
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(
            onClick = { expanded = true },
            enabled = row.enabled,
            modifier = Modifier.testTag("library-poi-menu-${row.item.key}"),
        ) {
            Icon(Icons.Filled.MoreVert, stringResource(R.string.library_more_options))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            if (!source.isUserPlaces) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.map_content_action_rename)) },
                    leadingIcon = { Icon(Icons.Filled.Edit, contentDescription = null) },
                    onClick = {
                        expanded = false
                        mapActions.onRenamePoiSource(source)
                    },
                    modifier = Modifier.testTag("library-poi-rename"),
                )
                HorizontalDivider()
            }
            row.onMoveToFolder?.let { move ->
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.library_move_to_folder)) },
                    leadingIcon = { Icon(Icons.AutoMirrored.Filled.DriveFileMove, contentDescription = null) },
                    onClick = {
                        expanded = false
                        move(row.item)
                    },
                    modifier = Modifier.testTag("library-poi-move"),
                )
                HorizontalDivider()
            }
            LibraryMenuDeleteItem(
                onClick = {
                    expanded = false
                    mapActions.onDeletePoiSource(source)
                },
                modifier = Modifier.testTag("library-poi-delete"),
            )
        }
    }
}
