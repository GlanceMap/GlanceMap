package com.glancemap.glancemapcompanionapp.map.tools

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.layout.clipSheetContentAboveNavigationBar

/** Short help for each settings page: a few sentences, or one "Setting: what it does" line per setting. */
private val settingsSectionHelp: Map<MapToolFeatureSettingsSection, Int> =
    mapOf(
        MapToolFeatureSettingsSection.MAP_DATA to R.string.settings_help_map_data,
        MapToolFeatureSettingsSection.MAP_ONLINE to R.string.settings_help_map_online,
        MapToolFeatureSettingsSection.MAP_DISPLAY to R.string.settings_help_map_display,
        MapToolFeatureSettingsSection.MAP_TERRAIN to R.string.settings_help_map_terrain,
        MapToolFeatureSettingsSection.MAP_3D to R.string.settings_help_map_3d,
        MapToolFeatureSettingsSection.GPX_SOURCES to R.string.settings_help_gpx_sources,
        MapToolFeatureSettingsSection.GPX_TOOLS to R.string.settings_help_gpx_tools,
        MapToolFeatureSettingsSection.GPX_APPEARANCE to R.string.settings_help_gpx_appearance,
        MapToolFeatureSettingsSection.POI_SOURCES to R.string.settings_help_poi_sources,
        MapToolFeatureSettingsSection.GENERAL_DATA to R.string.settings_help_data,
        MapToolFeatureSettingsSection.GENERAL_ACTIVITY to R.string.settings_help_activity,
        MapToolFeatureSettingsSection.GENERAL_RECORDING to R.string.settings_help_recording,
        MapToolFeatureSettingsSection.GENERAL_RECORDING_DASHBOARD to R.string.settings_help_dashboard,
        MapToolFeatureSettingsSection.GENERAL_RECORDING_SOURCE to R.string.settings_help_source,
        MapToolFeatureSettingsSection.GENERAL_RECORDING_ADVANCED to R.string.settings_help_recording_advanced,
        MapToolFeatureSettingsSection.GENERAL_ADVANCED to R.string.settings_help_advanced,
        MapToolFeatureSettingsSection.GUIDANCE_ADVANCED to R.string.settings_help_guidance_advanced,
        MapToolFeatureSettingsSection.HIKE_BEST_START to R.string.settings_help_best_start,
        MapToolFeatureSettingsSection.GPX_ELEVATION_FILTER to R.string.settings_help_gpx_filter,
        MapToolFeatureSettingsSection.GPX_ROUTING_ADVANCED to R.string.settings_help_gpx_routing_advanced,
        MapToolFeatureSettingsSection.GENERAL_TURN_BY_TURN to R.string.settings_help_tbt,
        MapToolFeatureSettingsSection.GENERAL_GPS to R.string.settings_help_gps,
        MapToolFeatureSettingsSection.GENERAL_COMPASS to R.string.settings_help_compass,
        MapToolFeatureSettingsSection.GENERAL_WEATHER to R.string.settings_help_weather,
        MapToolFeatureSettingsSection.GENERAL_HEALTH_CONNECT to R.string.settings_help_health_connect,
    )

/** A tool's own settings page (the ROOT section), by the tool whose settings it shows. */
private val settingsRootHelp: Map<MapTool, Int> =
    mapOf(
        MapTool.MAPS to R.string.settings_help_maps,
        MapTool.GPX to R.string.settings_help_gpx,
        MapTool.POI to R.string.settings_help_poi,
        MapTool.HIKE to R.string.settings_help_tbt,
    )

/** Help for the settings page the panel shows, or null when it is not a settings page (or the map legend). */
@StringRes
internal fun MapToolPanelState.settingsHelpResource(): Int? =
    when {
        contentMode == MapToolContentMode.FEATURE_SETTINGS &&
            featureSettingsSection == MapToolFeatureSettingsSection.ROOT -> settingsTool?.let(settingsRootHelp::get)
        contentMode == MapToolContentMode.FEATURE_SETTINGS -> settingsSectionHelp[featureSettingsSection]
        // General settings' own page is the Settings tool's main content.
        contentMode == MapToolContentMode.MAIN && activeTool == MapTool.SETTINGS -> R.string.settings_help_general
        else -> null
    }

/**
 * The help's lines, one paragraph each. In a list (several lines), the name before the first colon is bold;
 * a help text on a single line is shown as it is.
 */
internal fun settingsHelpLines(help: String): List<AnnotatedString> {
    val lines = help.split('\n')
    if (lines.size == 1) return listOf(AnnotatedString(help))
    return lines.map { line ->
        val nameEnd = line.indexOf(':') + 1
        buildAnnotatedString {
            withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(line.take(nameEnd)) }
            append(line.drop(nameEnd))
        }
    }
}

/** The header's "i": a short sheet saying what the page is for, under the page's title. */
@Composable
@OptIn(ExperimentalMaterial3Api::class)
internal fun MapToolSettingsHelpButton(
    @StringRes title: Int,
    @StringRes help: Int,
) {
    var open by rememberSaveable(help) { mutableStateOf(false) }
    IconButton(onClick = { open = true }, modifier = Modifier.testTag("settings-help")) {
        Icon(Icons.Outlined.Info, contentDescription = stringResource(R.string.settings_help_button))
    }
    if (!open) return
    ModalBottomSheet(onDismissRequest = { open = false }) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .clipSheetContentAboveNavigationBar()
                    .verticalScroll(rememberScrollState())
                    .padding(start = 24.dp, end = 24.dp, bottom = 24.dp)
                    .navigationBarsPadding()
                    .testTag("settings-help-sheet"),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(stringResource(title), style = MaterialTheme.typography.titleMedium)
            settingsHelpLines(stringResource(help)).forEach { line ->
                Text(line, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}
