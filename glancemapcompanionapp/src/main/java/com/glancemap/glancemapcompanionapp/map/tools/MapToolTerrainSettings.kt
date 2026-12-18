package com.glancemap.glancemapcompanionapp.map.tools

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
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
    MapToolsMap3dReliefSetting(settings, onSettingsChanged)
}

/**
 * Relief shading as a titled row with its value at the end, a plain slider and its end labels. The slider moves
 * freely and snaps to 10% steps without tick marks; each step applies live.
 */
@Composable
private fun MapToolsMap3dReliefSetting(
    settings: PhoneMapSettings,
    onSettingsChanged: (PhoneMapSettings) -> Unit,
) {
    val strength = settings.terrain3dReliefStrengthPercent
    val title = stringResource(R.string.map_tools_maps_3d_relief_title)
    val off = stringResource(R.string.map_tools_maps_3d_relief_off)
    val shown = if (strength == 0) off else stringResource(R.string.map_tools_maps_3d_relief_value, strength)
    val endLabelStyle = MaterialTheme.typography.labelSmall
    val endLabelColor = MaterialTheme.colorScheme.onSurfaceVariant
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(title, style = MaterialTheme.typography.bodyMedium)
            Text(shown, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        }
        Slider(
            value = strength.toFloat(),
            onValueChange = { value ->
                val snapped = (value / RELIEF_STEP_PERCENT).roundToInt() * RELIEF_STEP_PERCENT
                if (snapped != strength) onSettingsChanged(settings.copy(terrain3dReliefStrengthPercent = snapped))
            },
            valueRange = 0f..100f,
            modifier =
                Modifier.fillMaxWidth().semantics {
                    contentDescription = title
                    stateDescription = shown
                },
        )
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(off, style = endLabelStyle, color = endLabelColor)
            Text(stringResource(R.string.map_tools_maps_3d_relief_strong), style = endLabelStyle, color = endLabelColor)
        }
        Text(stringResource(R.string.map_tools_maps_3d_relief_summary))
    }
}

private const val RELIEF_STEP_PERCENT = 10
