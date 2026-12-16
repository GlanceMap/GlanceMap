package com.glancemap.glancemapcompanionapp.map.tools

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import com.glancemap.glancemapcompanionapp.R

/** The panel header's title row: title, the tool's own header content and its settings buttons. */
@Composable
internal fun RowScope.MapToolHeaderTitle(
    state: MapToolPanelState,
    fullScreenPage: Boolean,
    actions: MapToolScaffoldActions,
    compactRecording: Boolean,
    headerContent: @Composable (MapTool) -> Unit,
) {
    val tool = state.activeTool ?: return
    val generalShortcut = state.showsGeneralSettingsShortcut(fullScreenPage)
    Row(
        modifier = Modifier.weight(1f),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (state.showsHeaderTitle(tool, compactRecording)) MapToolHeaderTitleText(state, tool, generalShortcut)
        if (tool == MapTool.HIKE) {
            if (!state.hasFeatureSettingsBack) Box(Modifier.weight(1f)) { headerContent(tool) }
        } else if (tool == MapTool.REC) {
            Box(Modifier.weight(1f)) { headerContent(tool) }
            IconButton(onClick = actions.onOpenRecordingSettings, modifier = Modifier.testTag("recording-settings")) {
                Icon(
                    imageVector = Icons.Filled.Settings,
                    contentDescription = stringResource(R.string.phone_rec_settings_title),
                )
            }
        } else {
            // Library's search/filter row belongs to its list, not to the settings opened inside it.
            if (tool != MapTool.LIBRARY || !state.hasFeatureSettingsBack) headerContent(tool)
        }
        MapToolHeaderSettingsButtons(state, tool, actions, generalShortcut)
    }
}

/**
 * Library and Hike draw their own first row (search/filter, hike tabs) in the main view, and REC starts with its
 * status chip; a narrow REC panel moves that row below and keeps the title.
 */
private fun MapToolPanelState.showsHeaderTitle(
    tool: MapTool,
    compactRecording: Boolean,
): Boolean {
    val ownFirstRow = tool in setOf(MapTool.LIBRARY, MapTool.HIKE) || tool == MapTool.REC && !compactRecording
    return !ownFirstRow || contentMode != MapToolContentMode.MAIN
}

@Composable
private fun RowScope.MapToolHeaderTitleText(
    state: MapToolPanelState,
    tool: MapTool,
    generalShortcut: Boolean,
) {
    Text(
        text = stringResource(state.headerTitleResource(tool)),
        // Layers' title, and a settings page's with the General settings shortcut, fill the free space: their
        // buttons sit together at the trailing edge, and a long title is cut instead of squeezing a button.
        modifier = Modifier.weight(1f, fill = tool == MapTool.LAYER || generalShortcut),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

/** The header title: the settings page's own title while one is open, otherwise the tool's. */
@StringRes
private fun MapToolPanelState.headerTitleResource(tool: MapTool): Int =
    if (contentMode == MapToolContentMode.FEATURE_SETTINGS) {
        featureSettingsSection.titleResource(settingsTool ?: tool)
    } else {
        tool.titleResource(contentMode)
    }

/** A settings page's "i", the header's last button before the cross. */
@Composable
internal fun MapToolHeaderHelp(state: MapToolPanelState) {
    val tool = state.activeTool ?: return
    val help = state.settingsHelpResource() ?: return
    MapToolSettingsHelpButton(state.headerTitleResource(tool), help)
}

/** General settings' search, a tool's own settings gear, or the General settings shortcut on its settings pages. */
@Composable
private fun MapToolHeaderSettingsButtons(
    state: MapToolPanelState,
    tool: MapTool,
    actions: MapToolScaffoldActions,
    generalShortcut: Boolean,
) {
    if (tool == MapTool.SETTINGS && !state.hasFeatureSettingsBack) {
        MapToolSettingsSearchButton(actions.onSearchSettings)
    }
    if (!state.hasFeatureSettingsBack &&
        tool in setOf(MapTool.POI, MapTool.GPX, MapTool.MAPS, MapTool.LAYER, MapTool.HIKE)
    ) {
        IconButton(onClick = actions.onFeatureSettings) {
            Icon(
                imageVector = Icons.Filled.Settings,
                contentDescription = stringResource(R.string.map_tool_action_settings_content_description),
            )
        }
    }
    if (generalShortcut) {
        IconButton(
            onClick = actions.onOpenGeneralSettings,
            modifier = Modifier.testTag("general-settings-shortcut"),
        ) {
            Icon(
                imageVector = Icons.Filled.Tune,
                contentDescription = stringResource(R.string.map_tool_action_general_settings_content_description),
            )
        }
    }
}
