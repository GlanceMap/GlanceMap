package com.glancemap.glancemapcompanionapp.map.tools

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.controls.labelResource
import com.glancemap.glancemapcompanionapp.map.offline.bundle.PhoneOfflineDemSource
import com.glancemap.glancemapcompanionapp.map.offline.bundle.detailLabelResource
import com.glancemap.glancemapcompanionapp.map.offline.bundle.labelResource
import com.glancemap.glancemapcompanionapp.map.offline.bundle.shortLabelResource
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapSettings
import com.glancemap.glancemapcompanionapp.map.storage.labelResource
import com.glancemap.glancemapcompanionapp.map.terrain.PHONE_ONLINE_DEM_ATTRIBUTION_URL
import kotlin.math.roundToInt

@Composable
internal fun MapToolsMapsTerrainSettings(
    state: MapToolsMapsState,
    actions: MapToolsMapsActions,
) {
    MapToolPanelColumn {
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
        MapToolsElevationFolderSettings(state, actions)
        HorizontalDivider()
        MapToolsMapTerrainSettings(state.settings, actions.onSettingsChanged)
    }
}

@Composable
private fun MapToolsMapTerrainSettings(
    settings: PhoneMapSettings,
    onSettingsChanged: (PhoneMapSettings) -> Unit,
) {
    val uriHandler = LocalUriHandler.current
    Text(stringResource(R.string.map_tools_maps_terrain_heading))
    MapToolsMapsToggle(
        label = stringResource(R.string.map_tools_maps_online_elevation),
        checked = settings.onlineElevationEnabled,
        onCheckedChange = { enabled -> onSettingsChanged(settings.copy(onlineElevationEnabled = enabled)) },
    )
    Text(stringResource(R.string.map_tools_maps_online_elevation_summary))
    TextButton(onClick = { uriHandler.openUri(PHONE_ONLINE_DEM_ATTRIBUTION_URL) }) {
        Text(stringResource(R.string.map_tools_maps_terrain_attribution))
    }
    MapToolsMapSettingPicker(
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
internal fun MapToolsMap3dSettings(
    settings: PhoneMapSettings,
    terrain3dEnabled: Boolean,
    onSettingsChanged: (PhoneMapSettings) -> Unit,
) {
    if (terrain3dEnabled) {
        MapToolsMapsToggle(
            label = stringResource(R.string.map_tools_maps_3d_hiking_theme),
            checked = settings.terrain3dHikingThemeEnabled,
            onCheckedChange = { enabled -> onSettingsChanged(settings.copy(terrain3dHikingThemeEnabled = enabled)) },
        )
        Text(stringResource(R.string.map_tools_maps_3d_hiking_theme_summary))
    }
    MapToolsMapsToggle(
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
