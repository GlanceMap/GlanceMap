@file:Suppress(
    "LongMethod",
    "LongParameterList",
) // The map tool panels keep each renderer/data source's controls together.

package com.glancemap.glancemapcompanionapp.map.tools

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Landscape
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.localization.PhoneLanguagePicker
import com.glancemap.glancemapcompanionapp.map.layers.MapToolsLayerPanel
import com.glancemap.glancemapcompanionapp.map.layers.rememberPhoneLayerPreferences
import com.glancemap.glancemapcompanionapp.map.layers.summary
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapSource
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineThemeCatalog
import com.glancemap.glancemapcompanionapp.map.offline.bundle.PhoneOfflineBundleContentsRequest
import com.glancemap.glancemapcompanionapp.map.offline.localizedLabel
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPoiSource
import com.glancemap.glancemapcompanionapp.map.recording.PhoneRecordingGpsGeneralSettings
import com.glancemap.glancemapcompanionapp.map.recording.PhoneRecordingPanel
import com.glancemap.glancemapcompanionapp.map.render.PhoneMapRendererCatalog
import com.glancemap.glancemapcompanionapp.map.render.PhoneOnlineMapSource
import com.glancemap.glancemapcompanionapp.map.settings.MAX_PHONE_BACKPACK_WEIGHT_KG
import com.glancemap.glancemapcompanionapp.map.settings.MAX_PHONE_BIKE_WEIGHT_KG
import com.glancemap.glancemapcompanionapp.map.settings.MAX_PHONE_USER_WEIGHT_KG
import com.glancemap.glancemapcompanionapp.map.settings.MIN_PHONE_BACKPACK_WEIGHT_KG
import com.glancemap.glancemapcompanionapp.map.settings.MIN_PHONE_BIKE_WEIGHT_KG
import com.glancemap.glancemapcompanionapp.map.settings.MIN_PHONE_USER_WEIGHT_KG
import com.glancemap.glancemapcompanionapp.map.settings.PhoneActivityProfile
import com.glancemap.glancemapcompanionapp.map.settings.PhoneGeneralSettings
import com.glancemap.glancemapcompanionapp.map.settings.mapToolsSettingsMaintenance
import com.glancemap.glancemapcompanionapp.map.storage.PhoneOfflineStorageLocation

@Composable
internal fun MapToolPanelContent(
    tool: MapTool,
    contentMode: MapToolContentMode,
    featureSettingsSection: MapToolFeatureSettingsSection,
    state: MapToolsPanelState,
    actions: MapToolsPanelActions,
    hikeContent: @Composable () -> Unit = {},
    routeToolsContent: @Composable () -> Unit = {},
    libraryContent: @Composable (MapToolsPanelState, MapToolsPanelActions) -> Unit = { _, _ -> },
    discoveryOpen: Boolean = false,
    discoveryContent: @Composable () -> Unit = {},
) {
    val pageState = rememberSaveableStateHolder()
    val pageKey = "${tool.name}:${contentMode.name}:${featureSettingsSection.name}"
    pageState.SaveableStateProvider(pageKey) {
        if (contentMode == MapToolContentMode.FEATURE_SETTINGS) {
            MapToolFeatureSettingsContent(
                tool = tool,
                section = featureSettingsSection,
                state = state,
                actions = actions,
            )
        } else {
            when (tool) {
                MapTool.HIKE -> hikeContent()
                MapTool.GPX_TOOLS -> routeToolsContent()
                MapTool.LIBRARY -> libraryContent(state, actions)
                MapTool.MAPS ->
                    MapToolsMapsPanel(
                        state = state.maps,
                        actions = actions.maps,
                    )
                MapTool.GPX ->
                    if (discoveryOpen) {
                        discoveryContent()
                    } else {
                        // Routes live in the Library; nothing else is left to show here.
                        LaunchedEffect(Unit) { actions.onOpenTool(MapTool.LIBRARY) }
                    }
                MapTool.POI ->
                    MapToolsPoiPanel(
                        state = state.poi,
                        onGlobalVisibilityChanged = actions.onPoiVisibilityChanged,
                        onSourceVisibilityChanged = actions.onPoiSourceVisibilityChanged,
                        onRenameSource = actions.onRenamePoiSource,
                        onDeleteSource = actions.onDeletePoiSource,
                    )
                MapTool.REC -> PhoneRecordingPanel(state.general, actions.onGeneralSettingsChanged)
                MapTool.LAYER -> {
                    val layerPreferences = rememberPhoneLayerPreferences()
                    MapToolsLayerPanel(
                        state = state.layer.copy(layerPreferences = layerPreferences.state),
                        actions =
                            MapToolsLayerActions(
                                onLayerChanged = actions.onComparisonLayerChanged,
                                onTransparencyChanged = actions.onComparisonTransparencyChanged,
                                onMapSettingsChanged = actions.onLayerMapSettingsChanged,
                                onBaseMapChanged = actions.onLayerBaseMapChanged,
                                onSwap = actions.onSwapComparison,
                                onBaseThemeChanged = actions.onBaseThemeChanged,
                                onComparisonThemeChanged = actions.onComparisonThemeChanged,
                                onOpenTerrainPreview = actions.onOpenTerrainPreview,
                                onLayerPreferencesChanged = layerPreferences::update,
                            ),
                    )
                }
                MapTool.SETTINGS ->
                    mapToolsSettingsPanel(
                        section = MapToolFeatureSettingsSection.ROOT,
                        state = state.general,
                        onSettingsChanged = actions.onGeneralSettingsChanged,
                        onOpenBundleDownload = actions.onOpenBundleDownload,
                        onStorageChangeRequested = actions.onStorageChangeRequested,
                        onStorageMigrationCancelled = actions.onStorageMigrationCancelled,
                        onOpenSettingsSection = actions.onFeatureSettingsSection,
                        onOpenContentSettings = actions.onFeatureSettings,
                    )
            }
        }
    }
}

@Composable
internal fun MapToolsOfflineMapLoadingIndicator() {
    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
    Text(stringResource(R.string.map_source_loading_offline_maps))
}

@Composable
internal fun MapToolsMapsPanel(
    state: MapToolsMapsState,
    actions: MapToolsMapsActions,
) {
    MapToolPanelColumn {
        if (state.isLoading) MapToolsOfflineMapLoadingIndicator()
        val isOffline = state.source is PhoneMapSource.Offline
        val offlineMapToActivate =
            state.preferredOfflineMapName
                ?.let { name -> state.offlineMaps.firstOrNull { map -> map.displayName == name } }
                ?: state.offlineMaps.firstOrNull()
        ListItem(
            headlineContent = { Text(stringResource(R.string.map_source_selector_title)) },
            supportingContent = {
                Text(
                    stringResource(
                        if (isOffline) R.string.map_source_offline_label else R.string.map_source_online,
                    ),
                )
            },
            trailingContent = {
                Switch(
                    checked = isOffline,
                    onCheckedChange = { enabled ->
                        if (enabled) {
                            offlineMapToActivate?.let(actions.onSelectOffline)
                        } else {
                            actions.onSwitchToOnline()
                        }
                    },
                    enabled = state.offlineMaps.isNotEmpty() || isOffline,
                )
            },
            modifier = Modifier.fillMaxWidth(),
        )
        if (state.source is PhoneMapSource.Offline) {
            if (state.offlineMaps.isEmpty()) {
                if (!state.isLoading) Text(stringResource(R.string.map_source_no_offline_maps))
            } else {
                val selectedOfflineMap = state.source.map
                MapToolsMapSettingPicker(
                    label = stringResource(R.string.map_source_offline_label),
                    selectedLabel = selectedOfflineMap.displayName,
                    options = state.offlineMaps.map { map -> map to map.displayName },
                    onSelect = actions.onSelectOffline,
                )
                MapToolsOfflineMapDetails(
                    availability =
                        state.offlineMapAvailability[selectedOfflineMap.displayName] ?: PhoneOfflineMapAvailability(),
                    onRename = { actions.onRenameOfflineMap(selectedOfflineMap) },
                    onDelete = { actions.onDeleteOfflineMap(selectedOfflineMap) },
                    onDownloadElevation = actions.onDownloadElevationForBundleArea,
                )
            }
        } else {
            MapToolsOnlineSourcePicker(
                sources = state.onlineSources,
                selected = state.selectedOnlineSource,
                onSelect = actions.onSelectOnline,
            )
        }
        if (state.source is PhoneMapSource.Offline) {
            val themeResources = LocalResources.current
            Text(
                stringResource(
                    R.string.map_tools_maps_theme_value,
                    PhoneOfflineThemeCatalog.themeFor(state.themeConfig.themeId).label,
                    PhoneOfflineThemeCatalog
                        .themeFor(state.themeConfig.themeId)
                        .styles
                        .firstOrNull { style -> style.id == state.themeConfig.styleId }
                        ?.localizedLabel(themeResources::getString)
                        ?: themeResources.getString(R.string.map_theme_overlay_default),
                ),
            )
        }
    }
}

@Composable
internal fun MapToolsOnlineSourcePicker(
    sources: List<PhoneOnlineMapSource>,
    selected: PhoneOnlineMapSource,
    onSelect: (PhoneOnlineMapSource) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val selectedLabel = PhoneMapRendererCatalog.onlineSourceLabel(selected)
    MapToolsSettingMenuBox(
        expanded = expanded,
        onDismissRequest = { expanded = false },
        button = {
            OutlinedButton(
                onClick = { expanded = true },
                enabled = sources.isNotEmpty(),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = "${stringResource(R.string.map_source_online)}: $selectedLabel",
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Icon(Icons.Filled.ArrowDropDown, contentDescription = null)
            }
        },
    ) {
        sources.forEach { source ->
            DropdownMenuItem(
                text = { Text(PhoneMapRendererCatalog.onlineSourceLabel(source)) },
                leadingIcon = {
                    if (source == selected) Icon(Icons.Filled.Check, contentDescription = null)
                },
                onClick = {
                    expanded = false
                    onSelect(source)
                },
            )
        }
    }
}

@Composable
private fun MapToolsOfflineMapDetails(
    availability: PhoneOfflineMapAvailability,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    onDownloadElevation: (String) -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
        ) {
            Text(
                stringResource(
                    R.string.map_source_capability,
                    stringResource(
                        if (availability.hasElevationData) {
                            R.string.map_source_capability_available
                        } else {
                            R.string.map_source_capability_missing
                        },
                    ),
                    stringResource(
                        if (availability.hasRoutingData) {
                            R.string.map_source_capability_available
                        } else {
                            R.string.map_source_capability_missing
                        },
                    ),
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        availability.bundleAreaId?.let { areaId ->
            IconButton(
                onClick = { onDownloadElevation(areaId) },
                enabled = !availability.hasElevationData,
            ) {
                Icon(
                    imageVector =
                        if (availability.hasElevationData) {
                            Icons.Filled.Landscape
                        } else {
                            Icons.Filled.Download
                        },
                    contentDescription =
                        stringResource(
                            if (availability.hasElevationData) {
                                R.string.map_source_action_elevation_ready
                            } else {
                                R.string.map_source_action_download_elevation
                            },
                        ),
                )
            }
        }
        MapToolEditDeleteActions(
            onRename = onRename,
            onDelete = onDelete,
        )
    }
}

@Composable
private fun MapToolsPoiPanel(
    state: MapToolsPoiState,
    onGlobalVisibilityChanged: (Boolean) -> Unit,
    onSourceVisibilityChanged: (String, Boolean) -> Unit,
    onRenameSource: (PhoneMapPoiSource) -> Unit,
    onDeleteSource: (PhoneMapPoiSource) -> Unit,
) {
    MapToolPanelColumn {
        val enabledSources = state.sources.filter { source -> source.isReadable && source.isEnabled }
        ListItem(
            headlineContent = { Text(stringResource(R.string.map_tools_poi_global_visibility)) },
            supportingContent = {
                Text(
                    stringResource(
                        R.string.map_tools_poi_visibility_count,
                        enabledSources.size,
                        state.sources.size,
                        enabledSources.sumOf { source -> source.poiCount ?: 0 },
                    ),
                )
            },
            trailingContent = {
                Switch(
                    checked = state.globalVisible,
                    onCheckedChange = onGlobalVisibilityChanged,
                )
            },
        )
        Text(stringResource(R.string.map_tools_poi_sources_heading))
        if (state.sources.isEmpty()) {
            Text(stringResource(R.string.map_tools_poi_empty))
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
                state.sources.forEach { source ->
                    val sourceSummary =
                        when {
                            !source.isReadable -> stringResource(R.string.map_tools_poi_source_unreadable)
                            source.poiCount != null ->
                                stringResource(R.string.map_tools_poi_source_count, source.poiCount)
                            else -> stringResource(R.string.map_tools_poi_source_available)
                        }
                    Row(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .clickable(enabled = source.isReadable) {
                                    onSourceVisibilityChanged(source.fileName, !source.isEnabled)
                                },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = source.fileName.substringBeforeLast("."),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = sourceSummary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Switch(
                                checked = source.isEnabled,
                                onCheckedChange = { enabled ->
                                    onSourceVisibilityChanged(source.fileName, enabled)
                                },
                                enabled = source.isReadable,
                            )
                            MapToolEditDeleteActions(
                                onRename = { onRenameSource(source) },
                                onDelete = { onDeleteSource(source) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MapToolEditDeleteActions(
    onRename: () -> Unit,
    onDelete: () -> Unit,
    enabled: Boolean = true,
) {
    IconButton(onClick = onRename, enabled = enabled) {
        Icon(
            imageVector = Icons.Filled.Edit,
            contentDescription = stringResource(R.string.map_content_action_rename),
        )
    }
    IconButton(onClick = onDelete, enabled = enabled) {
        Icon(
            imageVector = Icons.Filled.Delete,
            contentDescription = stringResource(R.string.map_content_action_delete),
        )
    }
}

@Composable
@Suppress("LongMethod") // The settings root lists every General destination in the watch's group order.
internal fun mapToolsSettingsPanel(
    section: MapToolFeatureSettingsSection,
    state: MapToolsGeneralState,
    onSettingsChanged: (PhoneGeneralSettings) -> Unit,
    onOpenBundleDownload: () -> Unit,
    onStorageChangeRequested: (PhoneOfflineStorageLocation) -> Unit,
    onStorageMigrationCancelled: () -> Unit,
    onOpenSettingsSection: (MapToolFeatureSettingsSection) -> Unit,
    onOpenContentSettings: (MapTool) -> Unit = {},
    compassSettingsContent: @Composable () -> Unit = {},
) {
    when (section) {
        MapToolFeatureSettingsSection.ROOT ->
            MapToolPanelColumn(verticalSpacing = 4.dp) {
                Text(stringResource(R.string.map_tools_settings_general_heading))
                MapToolsSettingsSection(
                    title = stringResource(R.string.phone_profile_title),
                    summary =
                        stringResource(
                            R.string.map_tools_settings_profile_summary,
                            stringResource(
                                if (state.settings.activityProfile == PhoneActivityProfile.BIKE) {
                                    R.string.map_tools_settings_activity_bike
                                } else {
                                    R.string.map_tools_settings_activity_hike
                                },
                            ),
                            stringResource(state.settings.unitsLabelResource()),
                        ),
                    onClick = {
                        onOpenSettingsSection(MapToolFeatureSettingsSection.GENERAL_ACTIVITY)
                    },
                )
                MapToolsSettingsSection(
                    title = stringResource(R.string.phone_rec_settings_title),
                    summary = stringResource(R.string.map_tools_settings_recording_summary),
                    onClick = {
                        onOpenSettingsSection(MapToolFeatureSettingsSection.GENERAL_RECORDING)
                    },
                )
                MapToolsSettingsSection(
                    title = stringResource(R.string.phone_settings_turn_by_turn),
                    summary = stringResource(R.string.phone_settings_turn_by_turn_summary),
                    onClick = {
                        onOpenSettingsSection(MapToolFeatureSettingsSection.GENERAL_TURN_BY_TURN)
                    },
                )
                MapToolsSettingsSection(
                    title = stringResource(R.string.map_tools_settings_gps_title),
                    summary = stringResource(R.string.map_tools_settings_gps_summary),
                    onClick = {
                        onOpenSettingsSection(MapToolFeatureSettingsSection.GENERAL_GPS)
                    },
                )
                MapToolsSettingsSection(
                    title = stringResource(R.string.map_tools_maps_compass_heading),
                    summary = stringResource(R.string.map_tools_maps_compass_summary),
                    onClick = {
                        onOpenSettingsSection(MapToolFeatureSettingsSection.GENERAL_COMPASS)
                    },
                )
                Text(
                    text = stringResource(R.string.map_tools_settings_library_heading),
                    modifier = Modifier.padding(top = 12.dp),
                )
                libraryMapTools.forEach { tool ->
                    MapToolsSettingsSection(
                        title = stringResource(tool.titleResource(MapToolContentMode.FEATURE_SETTINGS)),
                        summary = stringResource(R.string.library_settings_summary),
                        onClick = { onOpenContentSettings(tool) },
                    )
                }
                Text(
                    text = stringResource(R.string.map_tools_settings_data_title),
                    modifier = Modifier.padding(top = 12.dp),
                )
                MapToolsSettingsSection(
                    title = stringResource(R.string.map_tools_settings_download_bundle),
                    summary = stringResource(R.string.map_tools_settings_download_summary),
                    onClick = {
                        PhoneOfflineBundleContentsRequest.request()
                        onOpenBundleDownload()
                    },
                )
                MapToolsSettingsSection(
                    title = stringResource(R.string.map_tools_settings_maintenance_heading),
                    summary = stringResource(R.string.phone_settings_advanced_general_summary),
                    onClick = { onOpenSettingsSection(MapToolFeatureSettingsSection.GENERAL_ADVANCED) },
                )
            }

        MapToolFeatureSettingsSection.GENERAL_ADVANCED ->
            MapToolPanelColumn(verticalSpacing = 4.dp) {
                MapToolsSettingsSection(
                    title = stringResource(R.string.map_tools_settings_storage_title),
                    summary =
                        stringResource(
                            R.string.map_tools_settings_storage_location_summary,
                            state.storageLocation.label,
                        ),
                    onClick = {
                        onOpenSettingsSection(MapToolFeatureSettingsSection.GENERAL_DATA)
                    },
                )
                mapToolsSettingsMaintenance(state.storageMigration)
            }

        MapToolFeatureSettingsSection.GENERAL_DATA ->
            MapToolsGeneralDataSettings(
                state = state,
                onStorageChangeRequested = onStorageChangeRequested,
                onStorageMigrationCancelled = onStorageMigrationCancelled,
            )

        MapToolFeatureSettingsSection.GENERAL_ACTIVITY ->
            MapToolPanelColumn(verticalSpacing = 8.dp) {
                MapToolsActivitySettings(
                    settings = state.settings,
                    onSettingsChanged = onSettingsChanged,
                )
            }

        MapToolFeatureSettingsSection.GENERAL_GPS -> PhoneRecordingGpsGeneralSettings(state)

        MapToolFeatureSettingsSection.GENERAL_COMPASS ->
            MapToolPanelColumn { compassSettingsContent() }

        else -> MapToolsActivitySettingsPages(section, state, onOpenSettingsSection)
    }
}

@Composable
private fun MapToolsActivitySettings(
    settings: PhoneGeneralSettings,
    onSettingsChanged: (PhoneGeneralSettings) -> Unit,
) {
    val activityOptions =
        listOf(
            PhoneActivityProfile.HIKE to stringResource(R.string.map_tools_settings_activity_hike),
            PhoneActivityProfile.BIKE to stringResource(R.string.map_tools_settings_activity_bike),
        )
    MapToolsMapSettingPicker(
        label = stringResource(R.string.map_tools_settings_activity_profile),
        selectedLabel = activityOptions.first { it.first == settings.activityProfile }.second,
        options = activityOptions,
        onSelect = { profile -> onSettingsChanged(settings.copy(activityProfile = profile)) },
    )
    Text(stringResource(R.string.map_tools_settings_body_weight, settings.userWeightKg))
    Slider(
        value = settings.userWeightKg,
        onValueChange = { value -> onSettingsChanged(settings.copy(userWeightKg = value)) },
        valueRange = MIN_PHONE_USER_WEIGHT_KG..MAX_PHONE_USER_WEIGHT_KG,
    )
    // Same carried weight as the watch: "Backpack" for hiking, "Luggage" for cycling.
    Text(
        stringResource(
            if (settings.activityProfile == PhoneActivityProfile.BIKE) {
                R.string.map_tools_settings_luggage_weight
            } else {
                R.string.map_tools_settings_backpack_weight
            },
            settings.backpackWeightKg,
        ),
    )
    Slider(
        value = settings.backpackWeightKg,
        onValueChange = { value -> onSettingsChanged(settings.copy(backpackWeightKg = value)) },
        valueRange = MIN_PHONE_BACKPACK_WEIGHT_KG..MAX_PHONE_BACKPACK_WEIGHT_KG,
    )
    PhoneRestingEnergySetting(settings, onSettingsChanged)
    if (settings.activityProfile == PhoneActivityProfile.BIKE) {
        Text(stringResource(R.string.map_tools_settings_bike_weight, settings.bikeWeightKg))
        Slider(
            value = settings.bikeWeightKg,
            onValueChange = { value -> onSettingsChanged(settings.copy(bikeWeightKg = value)) },
            valueRange = MIN_PHONE_BIKE_WEIGHT_KG..MAX_PHONE_BIKE_WEIGHT_KG,
        )
    }
    MapToolsMapSettingPicker(
        label = stringResource(R.string.map_tools_settings_units),
        selectedLabel = stringResource(settings.unitsLabelResource()),
        options =
            listOf(
                true to stringResource(R.string.map_tools_settings_units_metric),
                false to stringResource(R.string.map_tools_settings_units_imperial),
            ),
        onSelect = { isMetric -> onSettingsChanged(settings.copy(isMetric = isMetric)) },
    )
    PhoneTimeFormatSetting(settings, onSettingsChanged)
    PhoneWeatherModelSetting(settings, onSettingsChanged)
    PhoneLanguagePicker()
}
