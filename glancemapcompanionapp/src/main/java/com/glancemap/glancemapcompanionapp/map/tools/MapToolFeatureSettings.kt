package com.glancemap.glancemapcompanionapp.map.tools

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.guidance.PhoneHikeSettingsPages
import com.glancemap.glancemapcompanionapp.map.layers.PhoneMapLegendPanel
import com.glancemap.glancemapcompanionapp.map.layers.summary
import com.glancemap.glancemapcompanionapp.map.recording.PhoneRecordingPanel
import com.glancemap.glancemapcompanionapp.map.source.PhoneSourceFolder
import com.glancemap.glancemapcompanionapp.map.source.rememberPhoneSourceFolderFileCount
import com.glancemap.glancemapcompanionapp.map.source.rememberPhoneSourceFolderPath

@Suppress("CyclomaticComplexMethod") // Exhaustive title mapping keeps one branch per settings destination.
internal fun MapToolFeatureSettingsSection.titleResource(tool: MapTool): Int =
    when (this) {
        MapToolFeatureSettingsSection.MAP_DATA -> R.string.map_tools_maps_settings_data_title
        MapToolFeatureSettingsSection.MAP_ONLINE -> R.string.map_tools_maps_settings_online_title
        MapToolFeatureSettingsSection.MAP_DISPLAY -> R.string.map_tools_maps_settings_display_title
        MapToolFeatureSettingsSection.MAP_LEGEND -> R.string.map_legend_title
        MapToolFeatureSettingsSection.MAP_TERRAIN -> R.string.map_tools_maps_settings_terrain_title
        MapToolFeatureSettingsSection.MAP_3D -> R.string.map_tools_maps_settings_3d_title
        MapToolFeatureSettingsSection.GPX_SOURCES -> R.string.map_tools_gpx_settings_sources_heading
        MapToolFeatureSettingsSection.GPX_APPEARANCE -> R.string.map_tools_gpx_settings_appearance_heading
        MapToolFeatureSettingsSection.GPX_TOOLS -> R.string.phone_gpx_tools_settings
        MapToolFeatureSettingsSection.POI_SOURCES -> R.string.map_tools_poi_settings_sources_heading
        MapToolFeatureSettingsSection.GENERAL_DATA -> R.string.map_tools_settings_data_title
        MapToolFeatureSettingsSection.GENERAL_ACTIVITY -> R.string.phone_profile_title
        MapToolFeatureSettingsSection.GENERAL_RECORDING -> R.string.phone_rec_settings_title
        MapToolFeatureSettingsSection.GENERAL_RECORDING_DASHBOARD -> R.string.phone_rec_dashboard
        MapToolFeatureSettingsSection.GENERAL_RECORDING_SOURCE -> R.string.phone_rec_source
        MapToolFeatureSettingsSection.GENERAL_RECORDING_ADVANCED -> R.string.phone_settings_advanced
        MapToolFeatureSettingsSection.GENERAL_ADVANCED -> R.string.phone_settings_advanced
        MapToolFeatureSettingsSection.GUIDANCE_ADVANCED -> R.string.phone_settings_advanced
        MapToolFeatureSettingsSection.HIKE_BEST_START -> R.string.hike_best_start_settings_title
        MapToolFeatureSettingsSection.GPX_ELEVATION_FILTER -> R.string.phone_gpx_advanced_filter
        MapToolFeatureSettingsSection.GPX_ROUTING_ADVANCED -> R.string.phone_route_advanced_hike
        MapToolFeatureSettingsSection.GENERAL_TURN_BY_TURN -> R.string.hike_settings_title
        MapToolFeatureSettingsSection.GENERAL_GPS -> R.string.map_tools_settings_gps_title
        MapToolFeatureSettingsSection.GENERAL_COMPASS -> R.string.map_tools_maps_compass_heading
        MapToolFeatureSettingsSection.GENERAL_WEATHER -> R.string.menu_route_weather
        MapToolFeatureSettingsSection.GENERAL_HEALTH_CONNECT -> R.string.health_connect_title
        MapToolFeatureSettingsSection.GENERAL_SEARCH -> R.string.settings_search
        MapToolFeatureSettingsSection.ROOT -> tool.titleResource(MapToolContentMode.FEATURE_SETTINGS)
    }

/** Settings remain panel content so returning to a live tool is a normal Back transition. */
@Composable
internal fun MapToolFeatureSettingsContent(
    tool: MapTool,
    section: MapToolFeatureSettingsSection,
    state: MapToolsPanelState,
    actions: MapToolsPanelActions,
) {
    if (section == MapToolFeatureSettingsSection.MAP_LEGEND) {
        PhoneMapLegendPanel(state.layer, actions.onOpenLegendGuide)
        return
    }
    if (section == MapToolFeatureSettingsSection.GENERAL_SEARCH) {
        MapToolSettingsSearchPage(state.general.settings.activityProfile, actions)
        return
    }
    when (tool) {
        MapTool.POI -> MapToolsPoiSettingsPanel(section, state.poi, actions)
        MapTool.GPX ->
            MapToolsGpxSettingsPanel(
                section = section,
                state = state.gpx,
                isMetric = state.general.settings.isMetric,
                actions = actions,
            )
        MapTool.MAPS, MapTool.LAYER ->
            mapToolsMapsSettingsPanel(section, state.maps, actions.maps, state.layer.terrain3dEnabled)
        MapTool.REC -> PhoneRecordingPanel(state.general)
        MapTool.HIKE -> PhoneHikeSettingsPages(section, actions.onFeatureSettingsSection)
        MapTool.GPX_TOOLS,
        MapTool.LIBRARY,
        MapTool.TRAILS,
        -> Unit
        MapTool.SETTINGS ->
            mapToolsSettingsPanel(
                section = section,
                state = state.general,
                onSettingsChanged = actions.onGeneralSettingsChanged,
                onOpenBundleDownload = actions.onOpenBundleDownload,
                onStorageChangeRequested = actions.onStorageChangeRequested,
                onStorageMigrationCancelled = actions.onStorageMigrationCancelled,
                onOpenSettingsSection = actions.onFeatureSettingsSection,
                onOpenContentSettings = actions.onFeatureSettings,
                compassSettingsContent = { MapToolsCompassSettings(state.maps, actions.maps) },
            )
    }
}

@Composable
@Suppress("LongMethod") // Settings panels keep the related controls in one navigation surface.
private fun mapToolsMapsSettingsPanel(
    section: MapToolFeatureSettingsSection,
    state: MapToolsMapsState,
    actions: MapToolsMapsActions,
    terrain3dEnabled: Boolean,
) {
    when (section) {
        MapToolFeatureSettingsSection.ROOT ->
            MapToolPanelColumn {
                MapToolsMapLocationSettings(state.settings, actions.onSettingsChanged)
                MapToolsSettingsSection(
                    title = stringResource(R.string.map_tools_maps_settings_3d_title),
                    summary = stringResource(R.string.map_tools_maps_settings_3d_summary),
                    onClick = { actions.onOpenSettingsSection(MapToolFeatureSettingsSection.MAP_3D) },
                )
                MapToolsSettingsSection(
                    title = stringResource(R.string.map_tools_maps_settings_display_title),
                    summary = stringResource(R.string.map_tools_maps_settings_display_summary),
                    onClick = { actions.onOpenSettingsSection(MapToolFeatureSettingsSection.MAP_DISPLAY) },
                )
                HorizontalDivider()
                MapToolsSettingsSection(
                    title = stringResource(R.string.map_tools_maps_settings_online_title),
                    summary = stringResource(R.string.map_tools_maps_settings_online_summary),
                    onClick = { actions.onOpenSettingsSection(MapToolFeatureSettingsSection.MAP_ONLINE) },
                )
                MapToolsSettingsSection(
                    title = stringResource(R.string.map_tools_maps_settings_data_title),
                    summary = stringResource(R.string.map_tools_maps_settings_data_summary),
                    onClick = { actions.onOpenSettingsSection(MapToolFeatureSettingsSection.MAP_DATA) },
                )
                MapToolsSettingsSection(
                    title = stringResource(R.string.map_tools_maps_settings_terrain_title),
                    summary = stringResource(R.string.map_tools_maps_settings_terrain_summary),
                    onClick = { actions.onOpenSettingsSection(MapToolFeatureSettingsSection.MAP_TERRAIN) },
                )
            }

        MapToolFeatureSettingsSection.MAP_ONLINE ->
            mapToolsOnlineMapSettings(state.settings, actions.onSettingsChanged)
        MapToolFeatureSettingsSection.MAP_DATA -> MapToolsMapsDataSettings(state, actions)
        MapToolFeatureSettingsSection.MAP_DISPLAY ->
            MapToolPanelColumn {
                MapToolsMapDisplayOptions(state.settings, actions.onSettingsChanged)
                // Full screen lives in Display, with the watch's auto mode and kept controls.
                HorizontalDivider()
                MapToolsMapFullscreenSettings(state.settings, actions.onSettingsChanged)
            }
        MapToolFeatureSettingsSection.MAP_TERRAIN -> MapToolsMapsTerrainSettings(state, actions)
        MapToolFeatureSettingsSection.MAP_3D ->
            MapToolPanelColumn { MapToolsMap3dSettings(state.settings, terrain3dEnabled, actions.onSettingsChanged) }
        else -> Unit
    }
}

@Composable
private fun MapToolsMapsDataSettings(
    state: MapToolsMapsState,
    actions: MapToolsMapsActions,
) {
    MapToolPanelColumn {
        if (state.isLoading) MapToolsOfflineMapLoadingIndicator()
        Button(
            onClick = actions.onImportMap,
            enabled = !state.isLoading,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(stringResource(R.string.map_source_import_local_map))
        }
        if (state.hasSelectedFolder) {
            Text(
                rememberPhoneSourceFolderPath(PhoneSourceFolder.MAPS)
                    ?.let { path -> stringResource(R.string.phone_map_folder_selected_path, path) }
                    ?: stringResource(R.string.map_source_map_folder_selected),
            )
            rememberPhoneSourceFolderFileCount(PhoneSourceFolder.MAPS, refreshKey = state.offlineMaps)?.let { count ->
                Text(pluralStringResource(R.plurals.phone_folder_map_file_count, count, count))
            }
            OutlinedButton(
                onClick = actions.onRescanFolder,
                enabled = !state.isLoading,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.map_source_rescan_map_folder))
            }
            OutlinedButton(
                onClick = actions.onClearFolder,
                enabled = !state.isLoading,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.map_source_clear_map_folder))
            }
        } else {
            OutlinedButton(
                onClick = actions.onSelectFolder,
                enabled = !state.isLoading,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.map_source_select_map_folder))
            }
        }
        HorizontalDivider()
        MapToolsRoutingFolderSettings(state, actions)
    }
}
