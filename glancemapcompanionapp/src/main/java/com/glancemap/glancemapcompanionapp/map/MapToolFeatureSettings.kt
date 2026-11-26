@file:Suppress("TooManyFunctions") // GPX appearance controls stay with the map-tool settings panel.

package com.glancemap.glancemapcompanionapp.map

import android.text.format.Formatter
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import kotlin.math.roundToInt

private const val KMPH_TO_MPS = 1f / 3.6f
private const val MPS_TO_KMPH = 3.6f
private const val MPS_TO_MPH = 2.2369363f
private const val MPH_TO_MPS = 1f / MPS_TO_MPH

@Suppress("CyclomaticComplexMethod") // Exhaustive title mapping keeps one branch per settings destination.
internal fun MapToolFeatureSettingsSection.titleResource(tool: MapTool): Int =
    when (this) {
        MapToolFeatureSettingsSection.MAP_DATA -> R.string.map_tools_maps_settings_data_title
        MapToolFeatureSettingsSection.MAP_ONLINE -> R.string.map_tools_maps_settings_online_title
        MapToolFeatureSettingsSection.MAP_THEME -> R.string.map_tools_maps_settings_theme_heading
        MapToolFeatureSettingsSection.MAP_DISPLAY -> R.string.map_tools_maps_settings_display_title
        MapToolFeatureSettingsSection.MAP_FULLSCREEN -> R.string.phone_fullscreen_mode
        MapToolFeatureSettingsSection.MAP_TERRAIN -> R.string.map_tools_maps_settings_terrain_title
        MapToolFeatureSettingsSection.MAP_3D -> R.string.map_tools_maps_settings_3d_title
        MapToolFeatureSettingsSection.MAP_ZOOM -> R.string.map_tools_maps_settings_zoom_heading
        MapToolFeatureSettingsSection.GPX_SOURCES -> R.string.map_tools_gpx_settings_sources_heading
        MapToolFeatureSettingsSection.GPX_APPEARANCE -> R.string.map_tools_gpx_settings_appearance_heading
        MapToolFeatureSettingsSection.GPX_TOOLS -> R.string.phone_gpx_tools_settings
        MapToolFeatureSettingsSection.POI_SOURCES -> R.string.map_tools_poi_settings_sources_heading
        MapToolFeatureSettingsSection.GENERAL_DATA -> R.string.map_tools_settings_data_title
        MapToolFeatureSettingsSection.GENERAL_ACTIVITY -> R.string.phone_profile_title
        MapToolFeatureSettingsSection.GENERAL_RECORDING -> R.string.phone_rec_settings_title
        MapToolFeatureSettingsSection.GENERAL_RECORDING_DASHBOARD -> R.string.phone_rec_dashboard
        MapToolFeatureSettingsSection.GENERAL_TURN_BY_TURN -> R.string.phone_settings_turn_by_turn
        MapToolFeatureSettingsSection.GENERAL_GPS -> R.string.map_tools_settings_gps_title
        MapToolFeatureSettingsSection.GENERAL_COMPASS -> R.string.map_tools_maps_compass_heading
        MapToolFeatureSettingsSection.ROOT -> tool.titleResource(MapToolContentMode.FEATURE_SETTINGS)
    }

/** Settings remain panel content so returning to a live tool is a normal Back transition. */
@Composable
@Suppress("FunctionNaming") // Public Compose entry points follow the project's screen naming convention.
internal fun MapToolFeatureSettingsContent(
    tool: MapTool,
    section: MapToolFeatureSettingsSection,
    state: MapToolsPanelState,
    actions: MapToolsPanelActions,
) {
    when (tool) {
        MapTool.POI -> mapToolsPoiSettingsPanel(section, state.poi, actions)
        MapTool.GPX ->
            mapToolsGpxSettingsPanel(
                section = section,
                state = state.gpx,
                isMetric = state.general.settings.isMetric,
                actions = actions,
            )
        MapTool.MAPS, MapTool.LAYER ->
            mapToolsMapsSettingsPanel(section, state.maps, actions.maps, state.layer.terrain3dEnabled)
        MapTool.REC -> PhoneRecordingPanel(state.general, actions.onGeneralSettingsChanged)
        MapTool.HIKE -> PhoneHikeSettingsPanel()
        MapTool.GPX_TOOLS,
        MapTool.LIBRARY,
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
                compassSettingsContent = { mapToolsCompassSettings(state.maps, actions.maps) },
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
            mapToolPanelColumn {
                mapToolsMapLocationSettings(state.settings, actions.onSettingsChanged)
                mapToolsMapLayerSettings(state, actions.onSettingsChanged)
                mapToolsSettingsSection(
                    title = stringResource(R.string.map_tools_maps_settings_3d_title),
                    summary = stringResource(R.string.map_tools_maps_settings_3d_summary),
                    onClick = { actions.onOpenSettingsSection(MapToolFeatureSettingsSection.MAP_3D) },
                )
                mapToolsSettingsSection(
                    title = stringResource(R.string.map_tools_maps_settings_theme_heading),
                    summary = stringResource(R.string.map_tools_maps_settings_theme_summary),
                    onClick = { actions.onOpenSettingsSection(MapToolFeatureSettingsSection.MAP_THEME) },
                )
                mapToolsSettingsSection(
                    title = stringResource(R.string.map_tools_maps_settings_display_title),
                    summary = stringResource(R.string.map_tools_maps_settings_display_summary),
                    onClick = { actions.onOpenSettingsSection(MapToolFeatureSettingsSection.MAP_DISPLAY) },
                )
                mapToolsSettingsSection(
                    title = stringResource(R.string.phone_fullscreen_mode),
                    summary = stringResource(R.string.phone_fullscreen_summary),
                    onClick = { actions.onOpenSettingsSection(MapToolFeatureSettingsSection.MAP_FULLSCREEN) },
                )
                mapToolsSettingsSection(
                    title = stringResource(R.string.map_tools_maps_settings_zoom_heading),
                    summary = stringResource(R.string.map_tools_maps_settings_zoom_summary),
                    onClick = { actions.onOpenSettingsSection(MapToolFeatureSettingsSection.MAP_ZOOM) },
                )
                HorizontalDivider()
                mapToolsSettingsSection(
                    title = stringResource(R.string.map_tools_maps_settings_online_title),
                    summary = stringResource(R.string.map_tools_maps_settings_online_summary),
                    onClick = { actions.onOpenSettingsSection(MapToolFeatureSettingsSection.MAP_ONLINE) },
                )
                mapToolsSettingsSection(
                    title = stringResource(R.string.map_tools_maps_settings_data_title),
                    summary = stringResource(R.string.map_tools_maps_settings_data_summary),
                    onClick = { actions.onOpenSettingsSection(MapToolFeatureSettingsSection.MAP_DATA) },
                )
                mapToolsSettingsSection(
                    title = stringResource(R.string.map_tools_maps_settings_terrain_title),
                    summary = stringResource(R.string.map_tools_maps_settings_terrain_summary),
                    onClick = { actions.onOpenSettingsSection(MapToolFeatureSettingsSection.MAP_TERRAIN) },
                )
            }

        MapToolFeatureSettingsSection.MAP_ONLINE ->
            mapToolsOnlineMapSettings(state.settings, actions.onSettingsChanged)
        MapToolFeatureSettingsSection.MAP_DATA -> mapToolsMapsDataSettings(state, actions)
        MapToolFeatureSettingsSection.MAP_THEME -> mapToolsMapsThemeSettings(state, actions)
        MapToolFeatureSettingsSection.MAP_DISPLAY ->
            mapToolPanelColumn {
                mapToolsMapDisplayOptions(state.settings, actions.onSettingsChanged)
            }
        MapToolFeatureSettingsSection.MAP_FULLSCREEN ->
            mapToolPanelColumn {
                mapToolsMapFullscreenSettings(state.settings, actions.onSettingsChanged)
            }
        MapToolFeatureSettingsSection.MAP_TERRAIN -> mapToolsMapsTerrainSettings(state, actions)
        MapToolFeatureSettingsSection.MAP_3D ->
            mapToolPanelColumn { mapToolsMap3dSettings(state.settings, terrain3dEnabled, actions.onSettingsChanged) }
        MapToolFeatureSettingsSection.MAP_ZOOM ->
            mapToolPanelColumn {
                mapToolsMapZoomSettings(state.settings, actions.onSettingsChanged)
            }
        else -> Unit
    }
}

@Composable
private fun mapToolsMapsDataSettings(
    state: MapToolsMapsState,
    actions: MapToolsMapsActions,
) {
    mapToolPanelColumn {
        if (state.isLoading) mapToolsOfflineMapLoadingIndicator()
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
        mapToolsRoutingFolderSettings(state, actions)
    }
}

@Composable
private fun mapToolsMapsThemeSettings(
    state: MapToolsMapsState,
    actions: MapToolsMapsActions,
) {
    val themeResources = LocalResources.current
    mapToolPanelColumn {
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
        OutlinedButton(onClick = actions.onOpenTheme, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.map_theme_selector_title))
        }
    }
}

@Composable
private fun mapToolsMapsTerrainSettings(
    state: MapToolsMapsState,
    actions: MapToolsMapsActions,
) {
    mapToolPanelColumn {
        Text(stringResource(R.string.map_tools_maps_elevation_heading))
        Text(
            stringResource(
                if (state.hasElevationData) {
                    R.string.map_tools_maps_elevation_available
                } else {
                    R.string.map_tools_maps_elevation_missing
                },
            ),
        )
        OutlinedButton(onClick = actions.onImportElevation, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.map_tools_maps_import_elevation))
        }
        mapToolsElevationFolderSettings(state, actions)
        HorizontalDivider()
        mapToolsMapTerrainSettings(state.settings, actions.onSettingsChanged)
    }
}

@Composable
internal fun mapToolsElevationFolderSettings(
    state: MapToolsMapsState,
    actions: MapToolsMapsActions,
    enabled: Boolean = true,
) {
    Text(stringResource(R.string.map_elevation_folder_heading))
    Text(stringResource(R.string.map_elevation_folder_managed_summary))
    if (state.hasSelectedElevationFolder) {
        Text(
            rememberPhoneSourceFolderPath(PhoneSourceFolder.ELEVATION)
                ?: state.elevationFolderSync.folderName
                ?: stringResource(R.string.map_elevation_folder_selected),
        )
        Text(
            stringResource(
                R.string.map_elevation_folder_status,
                state.elevationFolderSync.validCount,
                state.elevationFolderSync.importedCount,
                state.elevationFolderSync.reusedCount,
                state.elevationFolderSync.invalidCount,
            ),
        )
        state.elevationFolderSync.error?.let { error ->
            Text(
                stringResource(
                    when (error) {
                        PhoneElevationFolderError.PERMISSION_LOST ->
                            R.string.map_elevation_folder_permission_lost
                        PhoneElevationFolderError.SCAN_FAILED -> R.string.map_elevation_folder_scan_failed
                        PhoneElevationFolderError.COPY_FAILED -> R.string.map_elevation_folder_copy_failed
                    },
                ),
            )
        }
        mapToolsFolderAction(R.string.map_elevation_folder_rescan, enabled, actions.onRescanElevationFolder)
        mapToolsFolderAction(R.string.map_elevation_folder_change, enabled, actions.onSelectElevationFolder)
        mapToolsFolderAction(R.string.map_elevation_folder_clear, enabled, actions.onClearElevationFolder)
    } else {
        Text(stringResource(R.string.map_elevation_folder_none))
        mapToolsFolderAction(R.string.map_elevation_folder_select, enabled, actions.onSelectElevationFolder)
    }
}

@Composable
internal fun mapToolsRoutingFolderSettings(
    state: MapToolsMapsState,
    actions: MapToolsMapsActions,
    enabled: Boolean = true,
) {
    Text(stringResource(R.string.map_routing_folder_heading))
    Text(stringResource(R.string.map_routing_folder_managed_summary))
    if (state.hasSelectedRoutingFolder) {
        Text(
            rememberPhoneSourceFolderPath(PhoneSourceFolder.ROUTING)
                ?: state.routingFolderSync.folderName
                ?: stringResource(R.string.map_routing_folder_selected),
        )
        Text(
            stringResource(
                R.string.map_routing_folder_status,
                state.routingFolderSync.validCount,
                state.routingFolderSync.importedCount,
                state.routingFolderSync.reusedCount,
                state.routingFolderSync.invalidCount,
            ),
        )
        state.routingFolderSync.error?.let { error ->
            Text(
                stringResource(
                    when (error) {
                        PhoneRoutingFolderError.PERMISSION_LOST ->
                            R.string.map_routing_folder_permission_lost
                        PhoneRoutingFolderError.SCAN_FAILED -> R.string.map_routing_folder_scan_failed
                        PhoneRoutingFolderError.COPY_FAILED -> R.string.map_routing_folder_copy_failed
                    },
                ),
            )
        }
        mapToolsFolderAction(R.string.map_routing_folder_rescan, enabled, actions.onRescanRoutingFolder)
        mapToolsFolderAction(R.string.map_routing_folder_change, enabled, actions.onSelectRoutingFolder)
        mapToolsFolderAction(R.string.map_routing_folder_clear, enabled, actions.onClearRoutingFolder)
    } else {
        Text(stringResource(R.string.map_routing_folder_none))
        mapToolsFolderAction(R.string.map_routing_folder_select, enabled, actions.onSelectRoutingFolder)
    }
}

@Composable
private fun mapToolsFolderAction(
    label: Int,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    OutlinedButton(onClick = onClick, enabled = enabled, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(label))
    }
}

@Composable
internal fun mapToolsStorageSetting(
    state: MapToolsGeneralState,
    onStorageChangeRequested: (PhoneOfflineStorageLocation) -> Unit,
    onStorageMigrationCancelled: () -> Unit,
) {
    val migration = state.storageMigration
    mapToolsMapSettingPicker(
        label = stringResource(R.string.map_tools_settings_storage_selector),
        selectedLabel = stringResource(state.storageLocation.labelResource()),
        options =
            PhoneOfflineStorageLocation.entries.mapNotNull { location ->
                if (location == PhoneOfflineStorageLocation.EXTERNAL && !state.externalStorageAvailable) {
                    null
                } else {
                    location to stringResource(location.labelResource())
                }
            },
        onSelect = onStorageChangeRequested,
    )
    if (!state.externalStorageAvailable) {
        Text(stringResource(R.string.map_tools_settings_storage_external_unavailable))
    }
    if (state.storageNeedsCanonicalMigration) {
        Text(stringResource(R.string.map_tools_settings_storage_legacy))
        OutlinedButton(
            onClick = { onStorageChangeRequested(state.storageLocation) },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(stringResource(R.string.map_tools_settings_storage_move_to_glancemap))
        }
    }
    mapToolsStorageMigrationStatus(migration)
    if (migration.canCancel) {
        OutlinedButton(onClick = onStorageMigrationCancelled, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.map_tools_settings_storage_cancel))
        }
    }
}

@Composable
private fun mapToolsStorageMigrationStatus(migration: PhoneOfflineStorageMigrationState) {
    if (migration.phase == PhoneOfflineStorageMigrationPhase.IDLE) return
    val context = LocalContext.current
    Text(stringResource(migration.phase.statusResource()))
    if (migration.phase == PhoneOfflineStorageMigrationPhase.COPYING) {
        Text(stringResource(R.string.map_tools_settings_storage_merging))
    }
    if (migration.totalFiles > 0 && migration.phase.showsProgress()) {
        Text(
            stringResource(
                R.string.map_tools_settings_storage_progress,
                migration.copiedFiles,
                migration.totalFiles,
                migration.percent ?: 0,
            ),
        )
    }
    if (migration.totalBytes > 0L && migration.phase.showsProgress()) {
        Text(
            stringResource(
                R.string.map_tools_settings_storage_bytes_progress,
                Formatter.formatFileSize(context, migration.copiedBytes),
                Formatter.formatFileSize(context, migration.totalBytes),
            ),
        )
    }
    if (migration.phase == PhoneOfflineStorageMigrationPhase.COPYING &&
        migration.requiredSpaceBytes > 0L &&
        migration.availableSpaceBytes > 0L
    ) {
        Text(
            stringResource(
                R.string.map_tools_settings_storage_space_progress,
                Formatter.formatFileSize(context, migration.requiredSpaceBytes),
                Formatter.formatFileSize(context, migration.availableSpaceBytes),
            ),
        )
    }
    migration.message?.takeIf(String::isNotBlank)?.let { message -> Text(message) }
    if (migration.phase == PhoneOfflineStorageMigrationPhase.COMPLETE) {
        Text(
            stringResource(
                R.string.map_tools_settings_storage_summary,
                migration.reusedFiles,
                migration.copiedFiles,
                migration.replacedFiles,
            ),
        )
    }
}

private fun PhoneOfflineStorageMigrationPhase.statusResource(): Int =
    when (this) {
        PhoneOfflineStorageMigrationPhase.COPYING -> R.string.map_tools_settings_storage_moving
        PhoneOfflineStorageMigrationPhase.VERIFYING -> R.string.map_tools_settings_storage_verifying
        PhoneOfflineStorageMigrationPhase.SWITCHING -> R.string.map_tools_settings_storage_switching
        PhoneOfflineStorageMigrationPhase.CLEANUP -> R.string.map_tools_settings_storage_cleanup
        PhoneOfflineStorageMigrationPhase.COMPLETE -> R.string.map_tools_settings_storage_complete
        PhoneOfflineStorageMigrationPhase.FAILED -> R.string.map_tools_settings_storage_failed
        PhoneOfflineStorageMigrationPhase.CANCELLED -> R.string.map_tools_settings_storage_cancelled
        PhoneOfflineStorageMigrationPhase.IDLE -> R.string.map_tools_settings_storage_ready
    }

private fun PhoneOfflineStorageMigrationPhase.showsProgress(): Boolean =
    this !in
        setOf(
            PhoneOfflineStorageMigrationPhase.COMPLETE,
            PhoneOfflineStorageMigrationPhase.FAILED,
            PhoneOfflineStorageMigrationPhase.CANCELLED,
        )

@Composable
@Suppress("LongMethod") // Compass controls intentionally mirror the watch settings in one panel.
private fun mapToolsCompassSettings(
    state: MapToolsMapsState,
    actions: MapToolsMapsActions,
) {
    val compass = state.compassSettings
    val compassState = state.compassState
    Text(stringResource(R.string.map_tools_maps_compass_heading))
    mapToolsMapSettingPicker(
        label = stringResource(R.string.map_tools_maps_compass_provider),
        selectedLabel = stringResource(compass.providerMode.localizedLabelResource()),
        options =
            PhoneCompassProviderMode.entries.map { mode ->
                mode to stringResource(mode.localizedLabelResource())
            },
        onSelect = { mode -> actions.onCompassSettingsChanged(compass.copy(providerMode = mode)) },
    )
    mapToolsMapSettingPicker(
        label = stringResource(R.string.map_tools_maps_north_reference),
        selectedLabel = stringResource(state.settings.northReferenceMode.labelResource()),
        options =
            PhoneMapNorthReferenceMode.entries.map { mode ->
                mode to stringResource(mode.labelResource())
            },
        onSelect = { mode -> actions.onSettingsChanged(state.settings.copy(northReferenceMode = mode)) },
    )
    mapToolsMapSettingPicker(
        label = stringResource(R.string.map_tools_maps_compass_settings_mode),
        selectedLabel = stringResource(compass.settingsMode.localizedLabelResource()),
        options =
            PhoneCompassSettingsMode.entries.map { mode ->
                mode to stringResource(mode.localizedLabelResource())
            },
        onSelect = { mode -> actions.onCompassSettingsChanged(compass.copy(settingsMode = mode)) },
    )
    if (compass.settingsMode == PhoneCompassSettingsMode.ADVANCED) {
        mapToolsMapSettingPicker(
            label = stringResource(R.string.map_tools_maps_compass_heading_source),
            selectedLabel = stringResource(compass.headingSourceMode.localizedLabelResource()),
            options =
                PhoneCompassHeadingSourceMode.entries.map { mode ->
                    mode to
                        stringResource(mode.localizedLabelResource())
                },
            onSelect = { mode -> actions.onCompassSettingsChanged(compass.copy(headingSourceMode = mode)) },
        )
    }
    Text(
        stringResource(
            R.string.map_tools_maps_compass_accuracy,
            stringResource(phoneCompassAccuracyLabelResource(compassState.accuracy)),
        ),
    )
    Text(
        stringResource(
            R.string.map_tools_maps_compass_source,
            stringResource(compassState.pipeline.localizedLabelResource()),
        ),
    )
    if (compass.calibrationAlertsEnabled && compassState.calibrationRecommended) {
        Text(stringResource(R.string.map_tools_maps_compass_calibration_needed))
    }
    mapToolsMapsToggle(
        label = stringResource(R.string.map_tools_maps_compass_calibration_alerts),
        checked = compass.calibrationAlertsEnabled,
        onCheckedChange = { enabled ->
            actions.onCompassSettingsChanged(compass.copy(calibrationAlertsEnabled = enabled))
        },
    )
    mapToolsMapsToggle(
        label = stringResource(R.string.map_tools_maps_compass_accuracy_display),
        checked = compass.accuracyDisplayEnabled,
        onCheckedChange = { enabled ->
            actions.onCompassSettingsChanged(compass.copy(accuracyDisplayEnabled = enabled))
        },
    )
    OutlinedButton(onClick = actions.onCalibrateCompass, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.map_tools_maps_compass_recalibrate))
    }
    Text(stringResource(R.string.phone_compass_help_title))
    Text(stringResource(R.string.phone_compass_help))
}

@Composable
private fun mapToolsMapLayerSettings(
    state: MapToolsMapsState,
    onSettingsChanged: (PhoneMapSettings) -> Unit,
) {
    val settings = state.settings
    mapToolsMapsToggle(
        label = stringResource(R.string.map_tools_maps_live_elevation),
        checked = settings.liveElevationEnabled,
        onCheckedChange = { enabled -> onSettingsChanged(settings.copy(liveElevationEnabled = enabled)) },
    )
    mapToolsMapsToggle(
        label = stringResource(R.string.map_tools_maps_live_distance),
        checked = settings.liveDistanceEnabled,
        onCheckedChange = { enabled -> onSettingsChanged(settings.copy(liveDistanceEnabled = enabled)) },
    )
    mapToolsMapsToggle(
        label = stringResource(R.string.map_tools_maps_hill_shading),
        checked = settings.hillShadingEnabled,
        onCheckedChange = { enabled -> onSettingsChanged(settings.copy(hillShadingEnabled = enabled)) },
    )
    val slopeAvailable = state.source is PhoneMapSource.Offline && state.hasElevationData
    mapToolsMapsToggle(
        label = stringResource(R.string.map_tools_maps_relief_overlay),
        checked = slopeAvailable && settings.reliefOverlayEnabled,
        enabled = slopeAvailable,
        onCheckedChange = { enabled -> onSettingsChanged(settings.copy(reliefOverlayEnabled = enabled)) },
    )
}

@Composable
private fun mapToolsMapFullscreenSettings(
    settings: PhoneMapSettings,
    onSettingsChanged: (PhoneMapSettings) -> Unit,
) {
    mapToolsMapsToggle(
        label = stringResource(R.string.map_tap_to_toggle_toolbar),
        checked = settings.tapToToggleToolbarEnabled,
        onCheckedChange = { enabled -> onSettingsChanged(settings.copy(tapToToggleToolbarEnabled = enabled)) },
    )
    Text(stringResource(R.string.map_tap_to_toggle_toolbar_summary))
    Text(stringResource(R.string.phone_fullscreen_controls_help))
    PhoneFullscreenControl.entries.forEach { control ->
        mapToolsMapsToggle(
            label = stringResource(control.labelResource()),
            checked = control in settings.fullscreenVisibleControls,
            enabled = settings.fullscreenEnabled,
            onCheckedChange = { visible ->
                val controls = settings.fullscreenVisibleControls
                onSettingsChanged(
                    settings.copy(fullscreenVisibleControls = if (visible) controls + control else controls - control),
                )
            },
        )
    }
}

private fun PhoneFullscreenControl.labelResource(): Int =
    when (this) {
        PhoneFullscreenControl.MENU -> R.string.phone_fullscreen_menu
        PhoneFullscreenControl.ZOOM -> R.string.phone_fullscreen_zoom
        PhoneFullscreenControl.NORTH -> R.string.phone_fullscreen_north
        PhoneFullscreenControl.MODE -> R.string.phone_fullscreen_mode_button
        PhoneFullscreenControl.TIME -> R.string.phone_fullscreen_time
        PhoneFullscreenControl.METRICS -> R.string.phone_fullscreen_metrics
    }

@Composable
private fun mapToolsMapLocationSettings(
    settings: PhoneMapSettings,
    onSettingsChanged: (PhoneMapSettings) -> Unit,
) {
    mapToolsMapSettingPicker(
        label = stringResource(R.string.map_tools_maps_marker_position),
        selectedLabel =
            stringResource(
                if (settings.markerAnchor == PhoneMapMarkerAnchor.LOWER) {
                    R.string.map_tools_maps_marker_position_lower
                } else {
                    R.string.map_tools_maps_marker_position_center
                },
            ),
        options =
            PhoneMapMarkerAnchor.entries.map { anchor ->
                anchor to
                    stringResource(
                        if (anchor == PhoneMapMarkerAnchor.LOWER) {
                            R.string.map_tools_maps_marker_position_lower
                        } else {
                            R.string.map_tools_maps_marker_position_center
                        },
                    )
            },
        onSelect = { anchor -> onSettingsChanged(settings.copy(markerAnchor = anchor)) },
    )
    mapToolsMapsToggle(
        label = stringResource(R.string.map_tools_maps_auto_recenter),
        checked = settings.autoRecenterEnabled,
        onCheckedChange = { enabled -> onSettingsChanged(settings.copy(autoRecenterEnabled = enabled)) },
    )
    if (settings.autoRecenterEnabled) {
        mapToolsMapScaleDelaySetting(
            settings = settings,
            onSettingsChanged = onSettingsChanged,
        )
    }
}

@Composable
@Suppress("LongMethod") // Display rows follow the watch's order.
private fun mapToolsMapDisplayOptions(
    settings: PhoneMapSettings,
    onSettingsChanged: (PhoneMapSettings) -> Unit,
) {
    mapToolsMapsToggle(
        label = stringResource(R.string.phone_map_show_time),
        checked = settings.showTimeOnMap,
        onCheckedChange = { enabled -> onSettingsChanged(settings.copy(showTimeOnMap = enabled)) },
    )
    if (settings.showTimeOnMap) {
        mapToolsMapSettingPicker(
            label = stringResource(R.string.phone_map_time_format),
            selectedLabel =
                stringResource(if (settings.mapTime24Hour) R.string.phone_map_time_24 else R.string.phone_map_time_12),
            options =
                listOf(
                    true to stringResource(R.string.phone_map_time_24),
                    false to stringResource(R.string.phone_map_time_12),
                ),
            onSelect = { onSettingsChanged(settings.copy(mapTime24Hour = it)) },
        )
    }
    mapToolsMapSettingPicker(
        label = stringResource(R.string.map_tools_maps_north_indicator),
        selectedLabel = stringResource(settings.northIndicatorMode.labelResource()),
        options =
            PhoneMapNorthIndicatorMode.entries.map { mode ->
                mode to stringResource(mode.labelResource())
            },
        onSelect = { mode -> onSettingsChanged(settings.copy(northIndicatorMode = mode)) },
    )
    mapToolsZoomButtonSettings(settings, onSettingsChanged)
    val labelSizes =
        listOf(
            PhoneMapLabelSize.SMALL to stringResource(R.string.phone_map_label_small),
            PhoneMapLabelSize.DEFAULT to stringResource(R.string.phone_map_label_default),
            PhoneMapLabelSize.LARGE to stringResource(R.string.phone_map_label_large),
            PhoneMapLabelSize.EXTRA_LARGE to stringResource(R.string.phone_map_label_extra_large),
        )
    mapToolsMapSettingPicker(
        label = stringResource(R.string.phone_map_label_size),
        selectedLabel = labelSizes.first { it.first == settings.mapLabelSize }.second,
        options = labelSizes,
        onSelect = { size -> onSettingsChanged(settings.copy(mapLabelSize = size)) },
    )
    mapToolsMapSettingPicker(
        label = stringResource(R.string.map_tools_maps_marker_style),
        selectedLabel = stringResource(settings.markerStyle.labelResource()),
        options =
            PhoneMapMarkerStyle.entries.map { style ->
                style to stringResource(style.labelResource())
            },
        onSelect = { style -> onSettingsChanged(settings.copy(markerStyle = style)) },
    )
    mapToolsMapsToggle(
        label = stringResource(R.string.map_tools_maps_accuracy_circle),
        checked = settings.gpsAccuracyCircleEnabled,
        onCheckedChange = { enabled -> onSettingsChanged(settings.copy(gpsAccuracyCircleEnabled = enabled)) },
    )
}

@Composable
private fun mapToolsMapTerrainSettings(
    settings: PhoneMapSettings,
    onSettingsChanged: (PhoneMapSettings) -> Unit,
) {
    val uriHandler = LocalUriHandler.current
    Text(stringResource(R.string.map_tools_maps_terrain_heading))
    mapToolsMapsToggle(
        label = stringResource(R.string.map_tools_maps_online_elevation),
        checked = settings.onlineElevationEnabled,
        onCheckedChange = { enabled -> onSettingsChanged(settings.copy(onlineElevationEnabled = enabled)) },
    )
    Text(stringResource(R.string.map_tools_maps_online_elevation_summary))
    TextButton(onClick = { uriHandler.openUri(PHONE_ONLINE_DEM_ATTRIBUTION_URL) }) {
        Text(stringResource(R.string.map_tools_maps_terrain_attribution))
    }
    mapToolsMapSettingPicker(
        label = stringResource(R.string.map_tools_maps_dem_source),
        selectedLabel = stringResource(settings.demSource.shortLabelResource()),
        options =
            PhoneOfflineDemSource.entries.map { source ->
                source to
                    stringResource(
                        R.string.map_tools_maps_dem_source_detail,
                        stringResource(source.labelResource()),
                        stringResource(source.detailLabelResource()),
                    )
            },
        onSelect = { source -> onSettingsChanged(settings.copy(demSource = source)) },
    )
}

@Composable
private fun mapToolsMap3dSettings(
    settings: PhoneMapSettings,
    terrain3dEnabled: Boolean,
    onSettingsChanged: (PhoneMapSettings) -> Unit,
) {
    if (terrain3dEnabled) {
        mapToolsMapsToggle(
            label = stringResource(R.string.map_tools_maps_3d_hiking_theme),
            checked = settings.terrain3dHikingThemeEnabled,
            onCheckedChange = { enabled -> onSettingsChanged(settings.copy(terrain3dHikingThemeEnabled = enabled)) },
        )
        Text(stringResource(R.string.map_tools_maps_3d_hiking_theme_summary))
    }
    mapToolsMapsToggle(
        label = stringResource(R.string.map_tools_maps_3d_elevation_colors),
        checked = settings.terrain3dElevationColorsEnabled,
        onCheckedChange = { enabled -> onSettingsChanged(settings.copy(terrain3dElevationColorsEnabled = enabled)) },
    )
    Text(stringResource(R.string.map_tools_maps_3d_elevation_colors_summary))
    val strength = settings.terrain3dReliefStrengthPercent
    Text(
        if (strength == 0) {
            stringResource(R.string.map_tools_maps_3d_relief_strength_off)
        } else {
            stringResource(R.string.map_tools_maps_3d_relief_strength, strength)
        },
    )
    Slider(
        value = strength.toFloat(),
        onValueChange = { value ->
            onSettingsChanged(settings.copy(terrain3dReliefStrengthPercent = value.roundToInt()))
        },
        valueRange = 0f..100f,
        steps = 9,
        modifier = Modifier.fillMaxWidth(),
    )
    Text(stringResource(R.string.map_tools_maps_3d_relief_strength_summary))
}

@Composable
private fun mapToolsMapZoomSettings(
    settings: PhoneMapSettings,
    onSettingsChanged: (PhoneMapSettings) -> Unit,
) {
    Text(stringResource(R.string.map_tools_maps_zoom_range_heading))
    mapToolsMapScaleSetting(
        label = stringResource(R.string.map_tools_maps_default_scale),
        value = settings.zoomDefaultScaleMeters,
        onValueChange = { value -> onSettingsChanged(settings.copy(zoomDefaultScaleMeters = value)) },
    )
    mapToolsMapScaleSetting(
        label = stringResource(R.string.map_tools_maps_farthest_out),
        value = settings.zoomMinScaleMeters,
        onValueChange = { value -> onSettingsChanged(settings.copy(zoomMinScaleMeters = value)) },
    )
    mapToolsMapScaleSetting(
        label = stringResource(R.string.map_tools_maps_closest_in),
        value = settings.zoomMaxScaleMeters,
        onValueChange = { value -> onSettingsChanged(settings.copy(zoomMaxScaleMeters = value)) },
    )
}

@Composable
private fun mapToolsZoomButtonSettings(
    settings: PhoneMapSettings,
    onSettingsChanged: (PhoneMapSettings) -> Unit,
) {
    mapToolsMapSettingPicker(
        label = stringResource(R.string.map_tools_maps_zoom_buttons),
        selectedLabel = stringResource(settings.zoomButtonsMode.labelResource()),
        options =
            PhoneMapZoomButtonsMode.entries.map { mode ->
                mode to stringResource(mode.labelResource())
            },
        onSelect = { mode -> onSettingsChanged(settings.copy(zoomButtonsMode = mode)) },
    )
    if (settings.zoomButtonsMode == PhoneMapZoomButtonsMode.HIDE_BOTH) return
    mapToolsMapsToggle(
        label = stringResource(R.string.map_tools_maps_zoom_buttons_fade),
        checked = settings.zoomButtonsFadeEnabled,
        onCheckedChange = { enabled -> onSettingsChanged(settings.copy(zoomButtonsFadeEnabled = enabled)) },
    )
    if (!settings.zoomButtonsFadeEnabled) return
    mapToolsMapSettingPicker(
        label = stringResource(R.string.map_tools_maps_zoom_buttons_fade_mode),
        selectedLabel = stringResource(settings.zoomButtonsFadeMode.labelResource()),
        options =
            PhoneMapZoomButtonsFadeMode.entries.map { mode ->
                mode to stringResource(mode.labelResource())
            },
        onSelect = { mode -> onSettingsChanged(settings.copy(zoomButtonsFadeMode = mode)) },
    )
    Text(
        stringResource(
            when (settings.zoomButtonsFadeMode) {
                PhoneMapZoomButtonsFadeMode.PROGRESSIVE -> R.string.map_tools_maps_zoom_buttons_fade_progressive_summary
                PhoneMapZoomButtonsFadeMode.ALWAYS -> R.string.map_tools_maps_zoom_buttons_fade_always_summary
            },
        ),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun mapToolsMapScaleDelaySetting(
    settings: PhoneMapSettings,
    onSettingsChanged: (PhoneMapSettings) -> Unit,
) {
    val minDelay = MIN_PHONE_MAP_AUTO_RECENTER_DELAY_SECONDS.toFloat()
    val maxDelay = MAX_PHONE_MAP_AUTO_RECENTER_DELAY_SECONDS.toFloat()
    val delayRange = minDelay.rangeTo(maxDelay)
    Text(
        stringResource(
            R.string.map_tools_maps_auto_recenter_delay,
            settings.autoRecenterDelaySeconds,
        ),
    )
    Slider(
        value = settings.autoRecenterDelaySeconds.toFloat(),
        onValueChange = { value ->
            onSettingsChanged(
                settings.copy(autoRecenterDelaySeconds = value.roundToInt()),
            )
        },
        valueRange = delayRange,
        steps = MAX_PHONE_MAP_AUTO_RECENTER_DELAY_SECONDS - MIN_PHONE_MAP_AUTO_RECENTER_DELAY_SECONDS - 1,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
internal fun mapToolsSettingsSection(
    title: String,
    summary: String,
    onClick: () -> Unit,
) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = { Text(summary) },
        trailingContent = {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
            )
        },
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
    )
}

@Composable
internal fun <T> mapToolsMapSettingPicker(
    label: String,
    selectedLabel: String,
    options: List<Pair<T, String>>,
    onSelect: (T) -> Unit,
) {
    mapToolsSettingDropdown(
        text = "$label: $selectedLabel",
        options = options,
        onSelect = onSelect,
    )
}

/** Dropdown for settings whose button text is already a complete localized phrase. */
@Composable
internal fun <T> mapToolsSettingDropdown(
    text: String,
    options: List<Pair<T, String>>,
    enabled: Boolean = true,
    onSelect: (T) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { expanded = true }, enabled = enabled, modifier = Modifier.fillMaxWidth()) {
            Text(
                text = text,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Icon(Icons.Filled.ArrowDropDown, contentDescription = null)
        }
        DropdownMenu(expanded = expanded && enabled, onDismissRequest = { expanded = false }) {
            Column(
                modifier =
                    Modifier
                        .heightIn(max = 320.dp)
                        .verticalScroll(rememberScrollState()),
            ) {
                options.forEach { (value, optionLabel) ->
                    DropdownMenuItem(
                        text = { Text(optionLabel) },
                        onClick = {
                            expanded = false
                            onSelect(value)
                        },
                    )
                }
            }
        }
    }
}

@Composable
internal fun mapToolsMapsToggle(
    label: String,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, modifier = Modifier.weight(1f))
        Switch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.semantics { contentDescription = label },
        )
    }
}

@Composable
internal fun mapToolsMapsQuickDisplaySettings(
    settings: PhoneMapSettings,
    onSettingsChanged: (PhoneMapSettings) -> Unit,
    showOfflineOnlyOptions: Boolean = true,
    showReliefOption: Boolean = true,
) {
    HorizontalDivider()
    Text(stringResource(R.string.map_tools_maps_quick_display_heading))
    mapToolsMapsToggle(
        label = stringResource(R.string.map_tools_maps_live_elevation),
        checked = settings.liveElevationEnabled,
        onCheckedChange = { enabled -> onSettingsChanged(settings.copy(liveElevationEnabled = enabled)) },
    )
    mapToolsMapsToggle(
        label = stringResource(R.string.map_tools_maps_live_distance),
        checked = settings.liveDistanceEnabled,
        onCheckedChange = { enabled -> onSettingsChanged(settings.copy(liveDistanceEnabled = enabled)) },
    )
    mapToolsMapsToggle(
        label = stringResource(R.string.map_tools_maps_distance_measurement),
        checked = settings.distanceMeasurementEnabled,
        onCheckedChange = { enabled -> onSettingsChanged(settings.copy(distanceMeasurementEnabled = enabled)) },
    )
    mapToolsMapsToggle(
        label = stringResource(R.string.map_tools_maps_hill_shading),
        checked = settings.hillShadingEnabled,
        onCheckedChange = { enabled -> onSettingsChanged(settings.copy(hillShadingEnabled = enabled)) },
    )
    if (showOfflineOnlyOptions) {
        if (showReliefOption) {
            mapToolsMapsToggle(
                label = stringResource(R.string.map_tools_maps_relief_overlay),
                checked = settings.reliefOverlayEnabled,
                onCheckedChange = { enabled -> onSettingsChanged(settings.copy(reliefOverlayEnabled = enabled)) },
            )
        }
        mapToolsMapsToggle(
            label = stringResource(R.string.map_tools_maps_night_mode),
            checked = settings.nightModeEnabled,
            onCheckedChange = { enabled -> onSettingsChanged(settings.copy(nightModeEnabled = enabled)) },
        )
    }
}

@Composable
private fun mapToolsMapScaleSetting(
    label: String,
    value: Int,
    onValueChange: (Int) -> Unit,
) {
    val selectedIndex = PHONE_MAP_SCALE_STEPS_METERS.indexOf(value).coerceAtLeast(0)
    Text("$label: ${formatPhoneMapScaleDistance(value)}")
    Slider(
        value = selectedIndex.toFloat(),
        onValueChange = { next ->
            onValueChange(
                PHONE_MAP_SCALE_STEPS_METERS[
                    next.roundToInt().coerceIn(0, PHONE_MAP_SCALE_STEPS_METERS.lastIndex),
                ],
            )
        },
        valueRange = 0f..PHONE_MAP_SCALE_STEPS_METERS.lastIndex.toFloat(),
        steps = (PHONE_MAP_SCALE_STEPS_METERS.size - 2).coerceAtLeast(0),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun mapToolsGpxSettingsPanel(
    section: MapToolFeatureSettingsSection,
    state: MapToolsGpxState,
    isMetric: Boolean,
    actions: MapToolsPanelActions,
) {
    when (section) {
        MapToolFeatureSettingsSection.ROOT ->
            mapToolPanelColumn {
                mapToolsSettingsSection(
                    title = stringResource(R.string.phone_gpx_tools_settings),
                    summary = stringResource(R.string.phone_gpx_tools_summary),
                    onClick = { actions.onFeatureSettingsSection(MapToolFeatureSettingsSection.GPX_TOOLS) },
                )
                mapToolsSettingsSection(
                    title = stringResource(R.string.map_tools_gpx_settings_appearance_heading),
                    summary = stringResource(R.string.map_tools_gpx_settings_appearance_summary),
                    onClick = { actions.onFeatureSettingsSection(MapToolFeatureSettingsSection.GPX_APPEARANCE) },
                )
                mapToolsGpxAnalysisSettings(
                    settings = state.settings,
                    isMetric = isMetric,
                    onSettingsChanged = actions.onGpxSettingsChanged,
                )
                HorizontalDivider()
                mapToolsSettingsSection(
                    title = stringResource(R.string.map_tools_gpx_settings_sources_heading),
                    summary = stringResource(R.string.map_tools_gpx_settings_sources_summary),
                    onClick = { actions.onFeatureSettingsSection(MapToolFeatureSettingsSection.GPX_SOURCES) },
                )
            }

        MapToolFeatureSettingsSection.GPX_SOURCES -> mapToolsGpxSourceSettings(state, actions)
        MapToolFeatureSettingsSection.GPX_APPEARANCE ->
            mapToolPanelColumn {
                phoneGpxGeneralAppearanceSettings(state, actions)
            }
        MapToolFeatureSettingsSection.GPX_TOOLS ->
            mapToolPanelColumn { phoneGpxToolsSettings() }
        else -> Unit
    }
}

@Composable
private fun mapToolsGpxSourceSettings(
    state: MapToolsGpxState,
    actions: MapToolsPanelActions,
) {
    mapToolPanelColumn {
        Text(stringResource(R.string.map_tools_gpx_settings_sources_heading))
        ListItem(
            headlineContent = { Text(stringResource(R.string.map_tools_gpx_settings_route_library)) },
            supportingContent = {
                Text(
                    stringResource(
                        if (state.routeLibrarySourceCount == 0) {
                            R.string.map_tools_gpx_empty
                        } else {
                            R.string.map_tools_gpx_settings_route_library_available
                        },
                    ),
                )
            },
        )
        HorizontalDivider()
        Text(stringResource(R.string.map_tools_gpx_settings_folder_heading))
        if (state.hasSelectedFolder) {
            Text(
                text =
                    (rememberPhoneSourceFolderPath(PhoneSourceFolder.GPX) ?: state.selectedFolderName)?.let { name ->
                        stringResource(R.string.map_tools_gpx_settings_folder_selected_name, name)
                    } ?: stringResource(R.string.map_tools_gpx_settings_folder_selected),
            )
            state.folderError?.let { error ->
                Text(stringResource(error.messageResource()))
            }
            OutlinedButton(onClick = actions.onRescanGpxFolder, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.map_tools_gpx_settings_rescan_folder))
            }
            OutlinedButton(onClick = actions.onSelectGpxFolder, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.map_tools_gpx_settings_change_folder))
            }
            OutlinedButton(onClick = actions.onClearGpxFolder, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.map_tools_gpx_settings_clear_folder))
            }
        } else {
            OutlinedButton(onClick = actions.onSelectGpxFolder, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.map_tools_gpx_settings_select_folder))
            }
        }
    }
}

@Composable
internal fun mapToolsGpxAppearanceSettings(
    settings: PhoneMapGpxSettings,
    onSettingsChanged: (PhoneMapGpxSettings) -> Unit,
) {
    var colorModeMenuExpanded by remember { mutableStateOf(false) }

    Text(stringResource(R.string.map_tools_gpx_settings_appearance_heading))
    gpxColorModeSetting(
        settings = settings,
        expanded = colorModeMenuExpanded,
        onExpand = { colorModeMenuExpanded = true },
        onDismiss = { colorModeMenuExpanded = false },
        onSettingsChanged = onSettingsChanged,
    )
    if (settings.colorMode == PhoneMapGpxColorMode.SOLID) {
        gpxTrackColorSetting(settings, onSettingsChanged)
    }
    gpxTrackDirectionSetting(settings, onSettingsChanged)
    gpxTrackWidthSetting(settings, onSettingsChanged)
    gpxTrackOpacitySetting(settings, onSettingsChanged)
}

@Composable
@Suppress("LongMethod") // GPX analysis controls must stay together so dependencies are visible.
private fun mapToolsGpxAnalysisSettings(
    settings: PhoneMapGpxSettings,
    isMetric: Boolean,
    onSettingsChanged: (PhoneMapGpxSettings) -> Unit,
) {
    mapToolsMapsToggle(
        label = stringResource(R.string.map_tools_gpx_route_analyzer),
        checked = settings.inspectionEnabled,
        onCheckedChange = { enabled -> onSettingsChanged(settings.copy(inspectionEnabled = enabled)) },
    )
    val minDisplaySpeed =
        if (isMetric) {
            MIN_PHONE_GPX_FLAT_SPEED_METERS_PER_SECOND * MPS_TO_KMPH
        } else {
            MIN_PHONE_GPX_FLAT_SPEED_METERS_PER_SECOND * MPS_TO_MPH
        }
    val maxDisplaySpeed =
        if (isMetric) {
            MAX_PHONE_GPX_FLAT_SPEED_METERS_PER_SECOND * MPS_TO_KMPH
        } else {
            MAX_PHONE_GPX_FLAT_SPEED_METERS_PER_SECOND * MPS_TO_MPH
        }
    val displaySpeed =
        if (isMetric) {
            settings.flatSpeedMetersPerSecond * MPS_TO_KMPH
        } else {
            settings.flatSpeedMetersPerSecond * MPS_TO_MPH
        }.coerceIn(minDisplaySpeed, maxDisplaySpeed)
    val displayUnit = if (isMetric) "km/h" else "mph"
    Text(stringResource(R.string.map_tools_gpx_flat_speed, displaySpeed, displayUnit))
    Slider(
        value = displaySpeed,
        onValueChange = { rawValue ->
            val displayValue =
                (rawValue / 0.1f).roundToInt() *
                    0.1f
                        .coerceIn(minDisplaySpeed, maxDisplaySpeed)
            val speedMps = if (isMetric) displayValue * KMPH_TO_MPS else displayValue * MPH_TO_MPS
            onSettingsChanged(settings.copy(flatSpeedMetersPerSecond = speedMps))
        },
        valueRange = minDisplaySpeed..maxDisplaySpeed,
        modifier = Modifier.fillMaxWidth(),
    )
    mapToolsMapsToggle(
        label = stringResource(R.string.map_tools_gpx_stamina_adjustment),
        checked = settings.staminaAdjustmentEnabled,
        onCheckedChange = { enabled -> onSettingsChanged(settings.copy(staminaAdjustmentEnabled = enabled)) },
    )
    mapToolsMapsToggle(
        label = stringResource(R.string.map_tools_gpx_advanced_eta),
        checked = settings.advancedEtaEnabled,
        onCheckedChange = { enabled -> onSettingsChanged(settings.copy(advancedEtaEnabled = enabled)) },
    )
    if (settings.advancedEtaEnabled) {
        Text(
            stringResource(
                R.string.map_tools_gpx_uphill_rate,
                settings.uphillVerticalMetersPerHour.roundToInt(),
            ),
        )
        Slider(
            value = settings.uphillVerticalMetersPerHour,
            onValueChange = { value ->
                onSettingsChanged(settings.copy(uphillVerticalMetersPerHour = value))
            },
            valueRange = MIN_PHONE_GPX_VERTICAL_METERS_PER_HOUR..MAX_PHONE_GPX_UPHILL_VERTICAL_METERS_PER_HOUR,
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            stringResource(
                R.string.map_tools_gpx_downhill_rate,
                settings.downhillVerticalMetersPerHour.roundToInt(),
            ),
        )
        Slider(
            value = settings.downhillVerticalMetersPerHour,
            onValueChange = { value ->
                onSettingsChanged(settings.copy(downhillVerticalMetersPerHour = value))
            },
            valueRange = MIN_PHONE_GPX_VERTICAL_METERS_PER_HOUR..MAX_PHONE_GPX_DOWNHILL_VERTICAL_METERS_PER_HOUR,
            modifier = Modifier.fillMaxWidth(),
        )
    }
    phoneGpxElevationFilterSettings(settings, onSettingsChanged)
}

@Composable
private fun gpxColorModeSetting(
    settings: PhoneMapGpxSettings,
    expanded: Boolean,
    onExpand: () -> Unit,
    onDismiss: () -> Unit,
    onSettingsChanged: (PhoneMapGpxSettings) -> Unit,
) {
    Box {
        OutlinedButton(onClick = onExpand, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(settings.colorMode.labelResource()))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
            PhoneMapGpxColorMode.entries.forEach { mode ->
                DropdownMenuItem(
                    text = { Text(stringResource(mode.labelResource())) },
                    onClick = {
                        onDismiss()
                        onSettingsChanged(settings.copy(colorMode = mode))
                    },
                )
            }
        }
    }
}

@Composable
private fun gpxTrackColorSetting(
    settings: PhoneMapGpxSettings,
    onSettingsChanged: (PhoneMapGpxSettings) -> Unit,
) {
    Text(stringResource(R.string.map_tools_gpx_track_color))
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        GPX_COLOR_PALETTE.forEach { color ->
            val selected = color.toArgb() == settings.trackColorArgb
            Box(
                modifier =
                    Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(color)
                        .border(
                            width = if (selected) 3.dp else 1.dp,
                            color = if (selected) Color.Black else Color.Gray,
                            shape = CircleShape,
                        ).clickable {
                            onSettingsChanged(settings.copy(trackColorArgb = color.toArgb()))
                        },
                contentAlignment = Alignment.Center,
            ) {
                if (selected) {
                    Icon(
                        imageVector = Icons.Filled.Check,
                        contentDescription = null,
                        tint = if (color == Color(0xFFFFA500)) Color.Black else Color.White,
                    )
                }
            }
        }
    }
}

@Composable
private fun gpxTrackDirectionSetting(
    settings: PhoneMapGpxSettings,
    onSettingsChanged: (PhoneMapGpxSettings) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(R.string.map_tools_gpx_track_direction), modifier = Modifier.weight(1f))
        Switch(
            checked = settings.directionArrowsEnabled,
            onCheckedChange = { enabled ->
                onSettingsChanged(settings.copy(directionArrowsEnabled = enabled))
            },
        )
    }
}

@Composable
private fun gpxTrackWidthSetting(
    settings: PhoneMapGpxSettings,
    onSettingsChanged: (PhoneMapGpxSettings) -> Unit,
) {
    val description = stringResource(R.string.gpx_appearance_width)
    Text(
        stringResource(
            R.string.map_tools_gpx_track_width_value,
            settings.trackWidth.roundToInt(),
        ),
    )
    Slider(
        value = settings.trackWidth,
        onValueChange = { value ->
            onSettingsChanged(
                settings.copy(trackWidth = value.roundToInt().toFloat()),
            )
        },
        valueRange = MIN_PHONE_GPX_TRACK_WIDTH..MAX_PHONE_GPX_TRACK_WIDTH,
        steps = 13,
        modifier = Modifier.fillMaxWidth().semantics { contentDescription = description },
    )
}

@Composable
private fun gpxTrackOpacitySetting(
    settings: PhoneMapGpxSettings,
    onSettingsChanged: (PhoneMapGpxSettings) -> Unit,
) {
    val description = stringResource(R.string.gpx_appearance_opacity)
    Text(stringResource(R.string.map_tools_gpx_track_opacity_value, settings.trackOpacityPercent))
    Slider(
        value = settings.trackOpacityPercent.toFloat(),
        onValueChange = { value ->
            onSettingsChanged(
                settings.copy(trackOpacityPercent = value.roundToInt()),
            )
        },
        valueRange =
            MIN_PHONE_GPX_TRACK_OPACITY_PERCENT.toFloat()..MAX_PHONE_GPX_TRACK_OPACITY_PERCENT.toFloat(),
        steps = MAX_PHONE_GPX_TRACK_OPACITY_PERCENT - MIN_PHONE_GPX_TRACK_OPACITY_PERCENT - 1,
        modifier = Modifier.fillMaxWidth().semantics { contentDescription = description },
    )
}

private fun PhoneMapGpxColorMode.labelResource(): Int =
    when (this) {
        PhoneMapGpxColorMode.SOLID -> R.string.map_tools_gpx_color_mode_solid
        PhoneMapGpxColorMode.ELEVATION -> R.string.map_tools_gpx_color_mode_elevation
    }

private fun PhoneMapNorthIndicatorMode.labelResource(): Int =
    when (this) {
        PhoneMapNorthIndicatorMode.ALWAYS -> R.string.map_tools_maps_north_indicator_always
        PhoneMapNorthIndicatorMode.COMPASS_ONLY -> R.string.map_tools_maps_north_indicator_compass_only
        PhoneMapNorthIndicatorMode.NORTH_UP_ONLY -> R.string.map_tools_maps_north_indicator_north_up_only
        PhoneMapNorthIndicatorMode.NEVER -> R.string.map_tools_maps_north_indicator_never
    }

private fun PhoneMapNorthReferenceMode.labelResource(): Int =
    when (this) {
        PhoneMapNorthReferenceMode.TRUE -> R.string.map_tools_maps_north_reference_true
        PhoneMapNorthReferenceMode.MAGNETIC -> R.string.map_tools_maps_north_reference_magnetic
    }

private fun PhoneMapMarkerStyle.labelResource(): Int =
    when (this) {
        PhoneMapMarkerStyle.DOT -> R.string.map_tools_maps_marker_style_dot
        PhoneMapMarkerStyle.TRIANGLE -> R.string.map_tools_maps_marker_style_triangle
    }

private fun PhoneMapZoomButtonsFadeMode.labelResource(): Int =
    when (this) {
        PhoneMapZoomButtonsFadeMode.PROGRESSIVE -> R.string.map_tools_maps_zoom_buttons_fade_progressive
        PhoneMapZoomButtonsFadeMode.ALWAYS -> R.string.map_tools_maps_zoom_buttons_fade_always
    }

private fun PhoneMapZoomButtonsMode.labelResource(): Int =
    when (this) {
        PhoneMapZoomButtonsMode.BOTH -> R.string.map_tools_maps_zoom_buttons_both
        PhoneMapZoomButtonsMode.HIDE_BOTH -> R.string.map_tools_maps_zoom_buttons_hide_both
        PhoneMapZoomButtonsMode.HIDE_PLUS -> R.string.map_tools_maps_zoom_buttons_hide_plus
    }

private val GPX_COLOR_PALETTE =
    listOf(
        Color.Magenta,
        Color.Blue,
        Color(0xFFFFA500),
        Color.Red,
    )

private fun PhoneGpxFolderError.messageResource(): Int =
    when (this) {
        PhoneGpxFolderError.PERMISSION_LOST -> R.string.map_tools_gpx_settings_folder_permission_lost
        PhoneGpxFolderError.SCAN_FAILED -> R.string.map_tools_gpx_settings_folder_scan_failed
    }

@Composable
private fun mapToolsPoiSettingsPanel(
    section: MapToolFeatureSettingsSection,
    state: MapToolsPoiState,
    actions: MapToolsPanelActions,
) {
    when (section) {
        MapToolFeatureSettingsSection.ROOT ->
            mapToolPanelColumn {
                mapToolsPoiAppearanceSettings(
                    settings = state.settings,
                    onSettingsChanged = actions.onPoiSettingsChanged,
                )
                HorizontalDivider()
                mapToolsSettingsSection(
                    title = stringResource(R.string.map_tools_poi_settings_sources_heading),
                    summary = stringResource(R.string.map_tools_poi_settings_sources_summary),
                    onClick = { actions.onFeatureSettingsSection(MapToolFeatureSettingsSection.POI_SOURCES) },
                )
            }

        MapToolFeatureSettingsSection.POI_SOURCES -> mapToolsPoiSourceSettings(state)
        else -> Unit
    }
}

@Composable
private fun mapToolsPoiSourceSettings(state: MapToolsPoiState) {
    mapToolPanelColumn {
        Text(stringResource(R.string.map_tools_poi_settings_sources_heading))
        if (state.sources.isEmpty()) {
            Text(stringResource(R.string.map_tools_poi_empty))
        } else {
            state.sources.forEach { source ->
                ListItem(
                    headlineContent = { Text(source.fileName) },
                    supportingContent = {
                        Text(
                            stringResource(
                                if (source.isReadable) {
                                    R.string.map_tools_poi_source_available
                                } else {
                                    R.string.map_tools_poi_source_unreadable
                                },
                            ),
                        )
                    },
                )
            }
        }
        HorizontalDivider()
        Text(stringResource(R.string.phone_poi_category_visibility_available))
    }
}

@Composable
@Suppress("LongMethod") // POI controls follow the watch's single-page order.
private fun mapToolsPoiAppearanceSettings(
    settings: PhoneMapPoiSettings,
    onSettingsChanged: (PhoneMapPoiSettings) -> Unit,
) {
    val minPopupTimeout = MIN_PHONE_MAP_POI_POPUP_TIMEOUT_SECONDS.toFloat()
    val maxPopupTimeout = MAX_PHONE_MAP_POI_POPUP_TIMEOUT_SECONDS.toFloat()
    mapToolsMapSettingPicker(
        label = stringResource(R.string.map_tools_poi_icon_size),
        selectedLabel = stringResource(settings.iconSize.labelResource()),
        options =
            PhoneMapPoiIconSize.entries.map { size ->
                size to stringResource(size.labelResource())
            },
        onSelect = { size -> onSettingsChanged(settings.copy(iconSize = size)) },
    )
    mapToolsMapSettingPicker(
        label = stringResource(R.string.map_tools_poi_marker_style),
        selectedLabel = stringResource(settings.markerStyle.labelResource()),
        options =
            PhoneMapPoiMarkerStyle.entries.map { style ->
                style to stringResource(style.labelResource())
            },
        onSelect = { style -> onSettingsChanged(settings.copy(markerStyle = style)) },
    )
    val listTapOptions =
        listOf(
            true to stringResource(R.string.phone_poi_list_tap_show),
            false to stringResource(R.string.phone_settings_disabled),
        )
    mapToolsMapSettingPicker(
        label = stringResource(R.string.phone_poi_list_tap_to_center),
        selectedLabel = listTapOptions.first { it.first == settings.poiListTapToCenterEnabled }.second,
        options = listTapOptions,
        onSelect = { enabled -> onSettingsChanged(settings.copy(poiListTapToCenterEnabled = enabled)) },
    )
    mapToolsMapsToggle(
        label = stringResource(R.string.map_tools_poi_link_gpx_waypoint_folders),
        checked = settings.linkGpxWaypointPoiFolders,
        onCheckedChange = { enabled -> onSettingsChanged(settings.copy(linkGpxWaypointPoiFolders = enabled)) },
    )
    mapToolsMapsToggle(
        label = stringResource(R.string.map_tools_poi_popup_auto_close),
        checked = settings.popupAutoCloseEnabled,
        onCheckedChange = { enabled ->
            onSettingsChanged(settings.copy(popupAutoCloseEnabled = enabled))
        },
    )
    if (settings.popupAutoCloseEnabled) {
        Text(stringResource(R.string.map_tools_poi_popup_timeout, settings.popupTimeoutSeconds))
        Slider(
            value = settings.popupTimeoutSeconds.toFloat(),
            onValueChange = { value ->
                onSettingsChanged(settings.copy(popupTimeoutSeconds = value.roundToInt()))
            },
            valueRange = minPopupTimeout..maxPopupTimeout,
            steps =
                MAX_PHONE_MAP_POI_POPUP_TIMEOUT_SECONDS -
                    MIN_PHONE_MAP_POI_POPUP_TIMEOUT_SECONDS -
                    1,
            modifier = Modifier.fillMaxWidth(),
        )
    }
    mapToolsMapsToggle(
        label = stringResource(R.string.map_tools_tap_pin_closes_with_popup),
        checked = settings.tapPinClosesWithPopup,
        onCheckedChange = { enabled ->
            onSettingsChanged(settings.copy(tapPinClosesWithPopup = enabled))
        },
    )
}

private fun PhoneMapPoiIconSize.labelResource(): Int =
    when (this) {
        PhoneMapPoiIconSize.SMALL -> R.string.map_tools_poi_icon_size_small
        PhoneMapPoiIconSize.MEDIUM -> R.string.map_tools_poi_icon_size_medium
        PhoneMapPoiIconSize.LARGE -> R.string.map_tools_poi_icon_size_large
    }

private fun PhoneMapPoiMarkerStyle.labelResource(): Int =
    when (this) {
        PhoneMapPoiMarkerStyle.BADGE -> R.string.map_tools_poi_marker_style_badge
        PhoneMapPoiMarkerStyle.THEME_ICON -> R.string.map_tools_poi_marker_style_theme_icon
    }

private fun PhoneCompassProviderMode.localizedLabelResource(): Int =
    when (this) {
        PhoneCompassProviderMode.GOOGLE_FUSED -> R.string.compass_label_google_fused_default
        PhoneCompassProviderMode.SENSOR_MANAGER -> R.string.compass_label_android_sensors
    }

private fun PhoneCompassSettingsMode.localizedLabelResource(): Int =
    when (this) {
        PhoneCompassSettingsMode.AUTOMATIC -> R.string.compass_label_automatic_recommended
        PhoneCompassSettingsMode.ADVANCED -> R.string.compass_label_advanced
    }

private fun PhoneCompassHeadingSourceMode.localizedLabelResource(): Int =
    when (this) {
        PhoneCompassHeadingSourceMode.AUTO -> R.string.compass_label_auto_recommended
        PhoneCompassHeadingSourceMode.TYPE_HEADING -> R.string.compass_label_heading_sensor
        PhoneCompassHeadingSourceMode.ROTATION_VECTOR -> R.string.compass_label_rotation_vector
        PhoneCompassHeadingSourceMode.MAGNETOMETER -> R.string.compass_label_magnetometer_accelerometer
    }

private fun PhoneCompassPipeline.localizedLabelResource(): Int =
    when (this) {
        PhoneCompassPipeline.NONE -> R.string.map_tools_settings_sensor_unavailable
        PhoneCompassPipeline.GOOGLE_FUSED -> R.string.compass_label_google_fused
        PhoneCompassPipeline.ROTATION_VECTOR -> R.string.compass_label_rotation_vector
        PhoneCompassPipeline.HEADING_SENSOR -> R.string.compass_label_heading_sensor
        PhoneCompassPipeline.MAG_ACCEL_FALLBACK -> R.string.compass_label_magnetometer_accelerometer
    }

private fun phoneCompassAccuracyLabelResource(accuracy: Int): Int =
    when (accuracy) {
        android.hardware.SensorManager.SENSOR_STATUS_ACCURACY_HIGH -> R.string.compass_accuracy_high
        android.hardware.SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM -> R.string.map_tools_poi_icon_size_medium
        android.hardware.SensorManager.SENSOR_STATUS_ACCURACY_LOW -> R.string.compass_accuracy_low
        else -> R.string.map_tools_settings_sensor_unavailable
    }
