package com.glancemap.glancemapcompanionapp.library

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.discovery.bavaria.BavariaTrailsOnPhone
import com.glancemap.glancemapcompanionapp.map.tools.MapToolsPanelActions
import com.glancemap.glancemapcompanionapp.map.tools.MapToolsPanelState

internal val phoneLibraryBrowseSaver =
    listSaver<PhoneLibraryBrowseState, String>(
        save = {
            listOf(
                it.folderId.orEmpty(),
                it.query,
                it.kind?.name.orEmpty(),
                it.activity?.name.orEmpty(),
                it.offlineSection.name,
                it.poiFile.orEmpty(),
                it.poiCategoryId?.toString().orEmpty(),
                it.poiSection?.name.orEmpty(),
                if (it.onMapOnly) "1" else "",
                if (it.trips) "1" else "",
                if (it.onWatchOnly) "1" else "",
            )
        },
        restore = {
            PhoneLibraryBrowseState(
                folderId = it[0].ifEmpty { null },
                query = it[1],
                kind = PhoneLibraryGpxKind.entries.firstOrNull { kind -> kind.name == it[2] },
                activity =
                    if (it[3] == "UNSPECIFIED") {
                        PhoneLibraryActivity.HIKE
                    } else {
                        PhoneLibraryActivity.entries.firstOrNull { activity -> activity.name == it[3] }
                    },
                offlineSection =
                    PhoneLibraryOfflineSection.entries.firstOrNull { section -> section.name == it.getOrNull(4) }
                        ?: PhoneLibraryOfflineSection.AREAS,
                poiFile = it.getOrNull(5)?.ifEmpty { null },
                poiCategoryId = it.getOrNull(6)?.toIntOrNull(),
                poiSection = PhoneLibraryPoiSection.entries.firstOrNull { section -> section.name == it.getOrNull(7) },
                onMapOnly = it.getOrNull(8) == "1",
                trips = it.getOrNull(9) == "1",
                onWatchOnly = it.getOrNull(10) == "1",
            )
        },
    )

internal data class PhoneLibraryBrowserPresentation(
    val browse: PhoneLibraryBrowseState,
    val navigation: PhoneLibraryBrowserActions,
    val scroll: LazyListState,
    val allItems: List<PhoneLibraryItem> = emptyList(),
    val searchFocus: FocusRequester? = null,
    val selection: PhoneLibrarySelection = PhoneLibrarySelection(),
    val sort: PhoneLibrarySort = PhoneLibrarySort.NEWEST,
    val onSort: (PhoneLibrarySort) -> Unit = {},
    /** The open POI category's points, loaded above the list so each is its own lazy row. */
    val poiPoints: PhoneLibraryPoiPoints? = null,
    /** The keys of the GPX a paired watch holds; their rows show the watch icon. */
    val onWatchKeys: Set<String> = emptySet(),
    /** What the tab can add, for its list menu and the buttons below the list. */
    val adding: LibraryAddButtons? = null,
)

internal data class PhoneLibraryBrowserActions(
    val onBrowse: (PhoneLibraryBrowseState) -> Unit,
    val onCheckpoints: () -> Unit,
    val tripsAvailable: Boolean = false,
    val onDetails: (PhoneLibraryItem) -> Unit,
)

@Composable
internal fun LibraryBrowserWithAdd(
    state: PhoneLibraryListState,
    mapState: MapToolsPanelState,
    mapActions: MapToolsPanelActions,
    actions: PhoneLibraryActions,
    browser: PhoneLibraryBrowserPresentation,
) {
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f)) { LibraryBrowserList(state, mapState, mapActions, actions, browser) }
        if (state.filter != PhoneLibraryFilter.BUNDLES) {
            LibraryBottomBar(mapState, mapActions, actions, browser, state.organization)
        }
    }
}

@Composable
internal fun LibraryBrowserList(
    state: PhoneLibraryListState,
    mapState: MapToolsPanelState,
    mapActions: MapToolsPanelActions,
    actions: PhoneLibraryActions,
    browser: PhoneLibraryBrowserPresentation,
) {
    val browse = browser.browse
    val navigation = browser.navigation
    val listState = browser.scroll
    val poiPoints = rememberLibraryPoiPoints(state.filter, browse, mapState, actions)
    val searchFocus = remember { FocusRequester() }
    var searchWasOpen by rememberSaveable { mutableStateOf(state.searchOpen) }
    // The search row sits at the top of the list: bring it into view and focus it when it opens.
    LaunchedEffect(state.searchOpen) {
        if (state.searchOpen && !searchWasOpen) {
            // A jump, not animateScrollToItem, which can crash inside Compose (see PhoneHikeTabRow).
            listState.scrollToItem(librarySearchItemIndex(state.filter))
            withFrameNanos {}
            runCatching { searchFocus.requestFocus() }
        }
        searchWasOpen = state.searchOpen
    }
    val topGap = if (libraryChipsLead(state, browse, actions)) 0.dp else 2.dp
    LazyColumn(
        Modifier.fillMaxSize().testTag("library-list"),
        state = listState,
        contentPadding = PaddingValues(top = topGap, bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(LIBRARY_ROW_GAP),
    ) {
        libraryBrowserHeaderEntries(state, mapState, mapActions, actions, browser.copy(searchFocus = searchFocus))
        if (state.filter == PhoneLibraryFilter.MAPS) {
            libraryMapSourceEntries(mapState.maps, mapActions.maps, browse.query) {
                actions.onFilterChanged(PhoneLibraryFilter.BUNDLES)
            }
        }
        if (browser.selection.active) {
            item(key = "selection") { LibrarySelectionHeader(state.items, browser.selection) }
        }
        if (state.filter == PhoneLibraryFilter.POIS && browse.poiFile != null) {
            libraryPoiDrillEntries(state, mapState, mapActions, actions, browser.copy(poiPoints = poiPoints))
        } else {
            libraryOpenFolderEntries(state, mapState, mapActions, actions, browser)
            libraryFolderEntries(state, mapState, mapActions, actions, browser)
            libraryEntries(state, mapState, mapActions, actions, browser)
        }
    }
}

private fun librarySearchShown(
    state: PhoneLibraryListState,
    browse: PhoneLibraryBrowseState,
): Boolean = state.searchOpen || browse.query.isNotEmpty()

private fun libraryBannerShown(
    state: PhoneLibraryListState,
    actions: PhoneLibraryActions,
): Boolean = state.filter == PhoneLibraryFilter.GPX && actions.watchSync?.state?.showsBanner == true

private val PhoneLibraryFilter.hasFilterChips: Boolean
    get() = this == PhoneLibraryFilter.GPX || this == PhoneLibraryFilter.POIS

/** The filter chips are the list's first row, with no search row or watch banner above them. */
private fun libraryChipsLead(
    state: PhoneLibraryListState,
    browse: PhoneLibraryBrowseState,
    actions: PhoneLibraryActions,
): Boolean = state.filter.hasFilterChips && !librarySearchShown(state, browse) && !libraryBannerShown(state, actions)

/** Bundles show their back row and section picker above the search row. */
internal fun librarySearchItemIndex(filter: PhoneLibraryFilter): Int {
    val rowsAboveSearch = if (filter == PhoneLibraryFilter.BUNDLES) 2 else 0
    return rowsAboveSearch
}

/** Like an open folder's header: back to the Maps tab, the screen's name, and a refresh. */
@Composable
private fun LibraryOfflineDataHeader(
    state: PhoneLibraryListState,
    actions: PhoneLibraryActions,
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconButton(
            onClick = { actions.onFilterChanged(PhoneLibraryFilter.MAPS) },
            modifier = Modifier.testTag("library-offline-back"),
        ) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.common_action_back))
        }
        Text(
            stringResource(R.string.library_filter_bundles),
            Modifier.weight(1f),
            style = MaterialTheme.typography.titleMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        IconButton(onClick = actions.onRefresh, enabled = !state.isLoading && !state.isImporting) {
            Icon(Icons.Filled.Refresh, stringResource(R.string.library_refresh))
        }
    }
}

private fun LazyListScope.libraryBrowserHeaderEntries(
    state: PhoneLibraryListState,
    mapState: MapToolsPanelState,
    mapActions: MapToolsPanelActions,
    actions: PhoneLibraryActions,
    browser: PhoneLibraryBrowserPresentation,
) {
    val browse = browser.browse
    val navigation = browser.navigation
    if (state.filter == PhoneLibraryFilter.BUNDLES) {
        item(key = "back-to-maps") { LibraryOfflineDataHeader(state, actions) }
        item(key = "offline-sections") { LibraryOfflineSections(browse, navigation.onBrowse) }
    }
    val bannerShown = libraryBannerShown(state, actions)
    if (librarySearchShown(state, browse)) {
        val chipsNext = state.filter.hasFilterChips && !bannerShown
        item(key = "search") {
            val focus = browser.searchFocus?.let { Modifier.focusRequester(it) } ?: Modifier
            LibrarySearch(browse.query, if (chipsNext) Modifier.withoutLibraryRowGapBelow().then(focus) else focus) {
                navigation.onBrowse(browse.copy(query = it))
            }
        }
    }
    if (state.filter == PhoneLibraryFilter.BUNDLES) {
        item(key = "offline-controls") {
            LibraryOfflineControls(browse, state.isImporting, actions, mapState.maps, mapActions.maps)
        }
        if (browse.offlineSection == PhoneLibraryOfflineSection.AREAS) {
            item(key = "bavaria-trails") { BavariaTrailsOnPhone() }
        }
    }
    actions.watchSync?.takeIf { bannerShown }?.let { sync ->
        item(key = "watch-banner") {
            Box(Modifier.withoutLibraryRowGapBelow()) { LibraryWatchActivityBanner(sync) }
        }
    }
    if (state.filter == PhoneLibraryFilter.GPX) libraryGpxChipEntries(mapState, browser)
    if (state.filter == PhoneLibraryFilter.POIS) {
        item(key = "grouping") {
            Box(Modifier.withoutLibraryRowGapBelow()) {
                LibraryPoiGrouping(
                    checkpoints = false,
                    section = browse.poiSection,
                    onSection = { navigation.onBrowse(browse.copy(poiSection = it)) },
                ) { navigation.onCheckpoints() }
            }
        }
    }
}

private fun LazyListScope.libraryOpenFolderEntries(
    state: PhoneLibraryListState,
    mapState: MapToolsPanelState,
    mapActions: MapToolsPanelActions,
    actions: PhoneLibraryActions,
    browser: PhoneLibraryBrowserPresentation,
) {
    val browse = browser.browse
    val folderId = browse.folderId
    if (folderId != null || state.message != null) {
        item(key = "folders") {
            if (folderId != null) {
                LibraryFolderHeader(
                    state.organization,
                    folderId,
                    actions,
                    showAll = {
                        if (!browser.selection.active) {
                            val folderItems = state.organization.folderItems(folderId, browser.allItems)
                            LibraryFolderShowAllChip(folderItems, mapState, mapActions)
                        }
                    },
                ) { browser.navigation.onBrowse(state.organization.parentBrowse(browse)) }
            }
            LibraryMessage(state)
        }
    }
}

/** The Routes chip row: an ordinary row, or a sticky header while a chip filters the list. */
private fun LazyListScope.libraryGpxChipEntries(
    mapState: MapToolsPanelState,
    browser: PhoneLibraryBrowserPresentation,
) {
    val browse = browser.browse
    val navigation = browser.navigation
    val chips: @Composable () -> Unit = {
        LibraryGpxGrouping(
            browse,
            navigation.onBrowse,
            phoneLibraryOnMapState(browser.allItems, mapState),
            browser.onWatchKeys.size,
            navigation.tripsAvailable,
        )
    }
    // While a chip filters the list, its row stays at the top so it can be turned off from anywhere.
    if (browse.filtersRoutes(PhoneLibraryFilter.GPX)) {
        stickyHeader(key = "grouping") {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.withoutLibraryRowGapBelow().fillMaxWidth(),
            ) { chips() }
        }
    } else {
        item(key = "grouping") { Box(Modifier.withoutLibraryRowGapBelow()) { chips() } }
    }
}
