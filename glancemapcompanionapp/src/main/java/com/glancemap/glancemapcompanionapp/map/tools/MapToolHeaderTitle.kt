package com.glancemap.glancemapcompanionapp.map.tools

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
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
    tool: MapTool,
    actions: MapToolScaffoldActions,
    compactRecording: Boolean,
    headerContent: @Composable (MapTool) -> Unit,
) {
    Row(
        modifier = Modifier.weight(1f),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (state.showsHeaderTitle(tool, compactRecording)) MapToolHeaderTitleText(state, tool)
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
            // Layers keeps its legend and settings buttons together at the trailing edge.
            if (tool == MapTool.LAYER) Spacer(Modifier.weight(1f))
            // Library's search/filter row belongs to its list, not to the settings opened inside it.
            if (tool != MapTool.LIBRARY || !state.hasFeatureSettingsBack) headerContent(tool)
        }
        MapToolHeaderSettingsButtons(state, tool, actions)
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
) {
    Text(
        text = stringResource(state.headerTitleResource(tool)),
        // Layers' short title takes only its width, so the spacer below can push legend and settings
        // to the trailing edge instead of sharing the free space with the title. A settings page's
        // title fills the free space so its General settings shortcut sits at the trailing edge.
        modifier =
            when {
                tool == MapTool.LAYER -> Modifier
                state.showsGeneralSettingsShortcut() -> Modifier.weight(1f)
                else -> Modifier.weight(1f, fill = false)
            },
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

/** A tool's own settings gear, a settings page's "i", then the General settings shortcut at the trailing edge. */
@Composable
private fun MapToolHeaderSettingsButtons(
    state: MapToolPanelState,
    tool: MapTool,
    actions: MapToolScaffoldActions,
) {
    state.settingsHelpResource()?.let { help -> MapToolSettingsHelpButton(state.headerTitleResource(tool), help) }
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
    if (state.showsGeneralSettingsShortcut()) {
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
