package com.glancemap.glancemapcompanionapp.map.tools

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.gpx.MAX_PHONE_GPX_DOWNHILL_VERTICAL_METERS_PER_HOUR
import com.glancemap.glancemapcompanionapp.map.gpx.MAX_PHONE_GPX_FLAT_SPEED_METERS_PER_SECOND
import com.glancemap.glancemapcompanionapp.map.gpx.MAX_PHONE_GPX_UPHILL_VERTICAL_METERS_PER_HOUR
import com.glancemap.glancemapcompanionapp.map.gpx.MIN_PHONE_GPX_FLAT_SPEED_METERS_PER_SECOND
import com.glancemap.glancemapcompanionapp.map.gpx.MIN_PHONE_GPX_VERTICAL_METERS_PER_HOUR
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneGpxAdvancedRoutingSettings
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneGpxElevationFilterSettings
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneGpxFolderError
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneGpxGeneralAppearanceSettings
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneGpxToolsSettings
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxColorMode
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxSettings
import com.glancemap.glancemapcompanionapp.map.layers.summary
import com.glancemap.glancemapcompanionapp.map.source.PhoneSourceFolder
import com.glancemap.glancemapcompanionapp.map.source.rememberPhoneSourceFolderFileCount
import com.glancemap.glancemapcompanionapp.map.source.rememberPhoneSourceFolderPath
import kotlin.math.roundToInt

private const val KMPH_TO_MPS = 1f / 3.6f
private const val MPS_TO_KMPH = 3.6f
private const val MPS_TO_MPH = 2.2369363f
private const val MPH_TO_MPS = 1f / MPS_TO_MPH

@Composable
internal fun MapToolsGpxSettingsPanel(
    section: MapToolFeatureSettingsSection,
    state: MapToolsGpxState,
    isMetric: Boolean,
    actions: MapToolsPanelActions,
) {
    when (section) {
        MapToolFeatureSettingsSection.ROOT ->
            MapToolPanelColumn {
                MapToolsSettingsSection(
                    title = stringResource(R.string.phone_gpx_tools_settings),
                    summary = stringResource(R.string.phone_gpx_tools_summary),
                    onClick = { actions.onFeatureSettingsSection(MapToolFeatureSettingsSection.GPX_TOOLS) },
                )
                MapToolsSettingsSection(
                    title = stringResource(R.string.map_tools_gpx_settings_appearance_heading),
                    summary = stringResource(R.string.map_tools_gpx_settings_appearance_summary),
                    onClick = { actions.onFeatureSettingsSection(MapToolFeatureSettingsSection.GPX_APPEARANCE) },
                )
                MapToolsGpxAnalysisSettings(
                    settings = state.settings,
                    isMetric = isMetric,
                    onSettingsChanged = actions.onGpxSettingsChanged,
                )
                MapToolsSettingsSection(
                    title = stringResource(R.string.phone_gpx_advanced_filter),
                    summary = stringResource(R.string.phone_gpx_advanced_filter_folder_summary),
                    onClick = { actions.onFeatureSettingsSection(MapToolFeatureSettingsSection.GPX_ELEVATION_FILTER) },
                )
                HorizontalDivider()
                MapToolsSettingsSection(
                    title = stringResource(R.string.map_tools_gpx_settings_sources_heading),
                    summary = stringResource(R.string.map_tools_gpx_settings_sources_summary),
                    onClick = { actions.onFeatureSettingsSection(MapToolFeatureSettingsSection.GPX_SOURCES) },
                )
            }

        MapToolFeatureSettingsSection.GPX_SOURCES -> MapToolsGpxSourceSettings(state, actions)
        MapToolFeatureSettingsSection.GPX_APPEARANCE ->
            MapToolPanelColumn {
                PhoneGpxGeneralAppearanceSettings(state, actions)
            }
        MapToolFeatureSettingsSection.GPX_TOOLS ->
            MapToolPanelColumn {
                PhoneGpxToolsSettings {
                    actions.onFeatureSettingsSection(MapToolFeatureSettingsSection.GPX_ROUTING_ADVANCED)
                }
            }
        MapToolFeatureSettingsSection.GPX_ROUTING_ADVANCED -> MapToolPanelColumn { PhoneGpxAdvancedRoutingSettings() }
        MapToolFeatureSettingsSection.GPX_ELEVATION_FILTER ->
            MapToolPanelColumn { PhoneGpxElevationFilterSettings(state.settings, actions.onGpxSettingsChanged) }
        else -> Unit
    }
}

@Composable
private fun MapToolsGpxSourceSettings(
    state: MapToolsGpxState,
    actions: MapToolsPanelActions,
) {
    MapToolPanelColumn {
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
            rememberPhoneSourceFolderFileCount(PhoneSourceFolder.GPX, refreshKey = state.items)?.let { count ->
                Text(pluralStringResource(R.plurals.phone_folder_gpx_file_count, count, count))
            }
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
internal fun MapToolsGpxAppearanceSettings(
    settings: PhoneMapGpxSettings,
    onSettingsChanged: (PhoneMapGpxSettings) -> Unit,
) {
    var colorModeMenuExpanded by remember { mutableStateOf(false) }

    Text(stringResource(R.string.map_tools_gpx_settings_appearance_heading))
    GpxColorModeSetting(
        settings = settings,
        expanded = colorModeMenuExpanded,
        onExpand = { colorModeMenuExpanded = true },
        onDismiss = { colorModeMenuExpanded = false },
        onSettingsChanged = onSettingsChanged,
    )
    if (settings.colorMode == PhoneMapGpxColorMode.SOLID) {
        GpxTrackColorSetting(settings, onSettingsChanged)
    }
    GpxTrackDirectionSetting(settings, onSettingsChanged)
    GpxTrackWidthSetting(settings, onSettingsChanged)
    GpxTrackOpacitySetting(settings, onSettingsChanged)
}

@Composable
@Suppress("LongMethod") // GPX analysis controls must stay together so dependencies are visible.
private fun MapToolsGpxAnalysisSettings(
    settings: PhoneMapGpxSettings,
    isMetric: Boolean,
    onSettingsChanged: (PhoneMapGpxSettings) -> Unit,
) {
    MapToolsMapsToggle(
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
    MapToolsMapsToggle(
        label = stringResource(R.string.map_tools_gpx_stamina_adjustment),
        checked = settings.staminaAdjustmentEnabled,
        onCheckedChange = { enabled -> onSettingsChanged(settings.copy(staminaAdjustmentEnabled = enabled)) },
    )
    MapToolsMapsToggle(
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
}

private fun PhoneGpxFolderError.messageResource(): Int =
    when (this) {
        PhoneGpxFolderError.PERMISSION_LOST -> R.string.map_tools_gpx_settings_folder_permission_lost
        PhoneGpxFolderError.SCAN_FAILED -> R.string.map_tools_gpx_settings_folder_scan_failed
    }
