package com.glancemap.glancemapcompanionapp.map.tools

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.layers.summary
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapSettings

@Composable
internal fun MapToolsSettingsSection(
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
internal fun <T> MapToolsMapSettingPicker(
    label: String,
    selectedLabel: String,
    options: List<Pair<T, String>>,
    onSelect: (T) -> Unit,
) {
    MapToolsSettingDropdown(
        text = "$label: $selectedLabel",
        options = options,
        onSelect = onSelect,
    )
}

/** Dropdown for settings whose button text is already a complete localized phrase. */
@Composable
internal fun <T> MapToolsSettingDropdown(
    text: String,
    options: List<Pair<T, String>>,
    enabled: Boolean = true,
    onSelect: (T) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    MapToolsSettingMenuBox(
        expanded = expanded && enabled,
        onDismissRequest = { expanded = false },
        button = {
            OutlinedButton(onClick = { expanded = true }, enabled = enabled, modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = text,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Icon(Icons.Filled.ArrowDropDown, contentDescription = null)
            }
        },
    ) {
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

@Composable
internal fun MapToolsMapsToggle(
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
internal fun MapToolsMapsQuickDisplaySettings(
    settings: PhoneMapSettings,
    onSettingsChanged: (PhoneMapSettings) -> Unit,
    showOfflineOnlyOptions: Boolean = true,
    showReliefOption: Boolean = true,
) {
    HorizontalDivider()
    Text(stringResource(R.string.map_tools_maps_quick_display_heading))
    MapToolsMapsToggle(
        label = stringResource(R.string.map_tools_maps_live_elevation),
        checked = settings.liveElevationEnabled,
        onCheckedChange = { enabled -> onSettingsChanged(settings.copy(liveElevationEnabled = enabled)) },
    )
    MapToolsMapsToggle(
        label = stringResource(R.string.map_tools_maps_live_distance),
        checked = settings.liveDistanceEnabled,
        onCheckedChange = { enabled -> onSettingsChanged(settings.copy(liveDistanceEnabled = enabled)) },
    )
    MapToolsMapsToggle(
        label = stringResource(R.string.map_tools_maps_distance_measurement),
        checked = settings.distanceMeasurementEnabled,
        onCheckedChange = { enabled -> onSettingsChanged(settings.copy(distanceMeasurementEnabled = enabled)) },
    )
    MapToolsMapsToggle(
        label = stringResource(R.string.map_tools_maps_hill_shading),
        checked = settings.hillShadingEnabled,
        onCheckedChange = { enabled -> onSettingsChanged(settings.copy(hillShadingEnabled = enabled)) },
    )
    if (showOfflineOnlyOptions) {
        if (showReliefOption) {
            MapToolsMapsToggle(
                label = stringResource(R.string.map_tools_maps_relief_overlay),
                checked = settings.reliefOverlayEnabled,
                onCheckedChange = { enabled -> onSettingsChanged(settings.copy(reliefOverlayEnabled = enabled)) },
            )
        }
        MapToolsMapsToggle(
            label = stringResource(R.string.map_tools_maps_night_mode),
            checked = settings.nightModeEnabled,
            onCheckedChange = { enabled -> onSettingsChanged(settings.copy(nightModeEnabled = enabled)) },
        )
    }
}
