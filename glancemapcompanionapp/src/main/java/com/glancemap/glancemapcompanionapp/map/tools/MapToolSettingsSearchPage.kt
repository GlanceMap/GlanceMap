package com.glancemap.glancemapcompanionapp.map.tools

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.offline.bundle.PhoneOfflineBundleContentsRequest
import com.glancemap.glancemapcompanionapp.map.recording.profileLabel
import com.glancemap.glancemapcompanionapp.map.settings.PhoneActivityProfile

/** The magnifying glass just right of General settings' title. */
@Composable
internal fun MapToolSettingsSearchButton(onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.testTag("settings-search-open")) {
        Icon(Icons.Filled.Search, contentDescription = stringResource(R.string.settings_search))
    }
}

/**
 * General settings > search: type a setting's name, tap it to open the page it is on. [activity], Record's own,
 * is the one named in "Auto-pause for hike"; that page has a switch for the other.
 */
@Composable
internal fun MapToolSettingsSearchPage(
    activity: PhoneActivityProfile,
    actions: MapToolsPanelActions,
) {
    val context = LocalContext.current
    var query by rememberSaveable { mutableStateOf("") }
    val items = remember(context, activity) { settingsSearchItems(context, activity) }
    val results = remember(items, query) { items.matchingSettings(query) }
    val focus = remember { FocusRequester() }
    // Coming back from a result keeps the list in view instead of opening the keyboard over it.
    LaunchedEffect(Unit) { if (query.isEmpty()) focus.requestFocus() }
    Column(Modifier.fillMaxSize().imePadding().padding(top = 12.dp)) {
        MapToolSearchField(
            query = query,
            hint = stringResource(R.string.map_search_hint),
            tag = "settings-search",
            modifier = Modifier.focusRequester(focus),
            onQuery = { query = it },
        )
        if (query.isNotBlank() && results.isEmpty()) {
            Text(stringResource(R.string.settings_search_empty), Modifier.padding(16.dp))
        }
        LazyColumn(state = rememberLazyListState(), modifier = Modifier.weight(1f).testTag("settings-search-results")) {
            items(results) { item ->
                MapToolsSettingsSection(title = item.label, summary = item.path) {
                    openSettingsSearchEntry(item.entry, actions)
                }
            }
        }
    }
}

private fun openSettingsSearchEntry(
    entry: MapToolSettingsSearchEntry,
    actions: MapToolsPanelActions,
) {
    if (entry.label == R.string.map_tools_settings_download_bundle) {
        PhoneOfflineBundleContentsRequest.request()
        actions.onOpenBundleDownload()
    } else {
        actions.onSettingsSearchResult(entry.page)
    }
}

private fun settingsSearchItems(
    context: Context,
    activity: PhoneActivityProfile,
): List<MapToolSettingsSearchItem> {
    val activityName = profileLabel(context, activity)
    return settingsSearchIndex.map { entry ->
        val trail = entry.page.titleTrail().let { if (entry.isPage) it.dropLast(1) else it }
        MapToolSettingsSearchItem(
            entry = entry,
            label = settingsSearchLabel(context.getString(entry.label), activityName.takeIf { entry.namesActivity }),
            path =
                trail
                    .ifEmpty { listOf(R.string.map_tool_settings_title) }
                    .joinToString(" › ") { context.getString(it) },
            related = entry.related.joinToString(" ") { context.getString(it) },
            help =
                entry.page
                    .panelState()
                    .settingsHelpResource()
                    ?.takeIf { entry.isPage }
                    ?.let { context.getString(it) }
                    .orEmpty(),
        )
    }
}
