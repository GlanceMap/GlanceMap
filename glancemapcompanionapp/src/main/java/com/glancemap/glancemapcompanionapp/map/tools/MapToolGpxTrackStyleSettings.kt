package com.glancemap.glancemapcompanionapp.map.tools

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.controls.labelResource
import com.glancemap.glancemapcompanionapp.map.gpx.MAX_PHONE_GPX_TRACK_OPACITY_PERCENT
import com.glancemap.glancemapcompanionapp.map.gpx.MAX_PHONE_GPX_TRACK_WIDTH
import com.glancemap.glancemapcompanionapp.map.gpx.MIN_PHONE_GPX_TRACK_OPACITY_PERCENT
import com.glancemap.glancemapcompanionapp.map.gpx.MIN_PHONE_GPX_TRACK_WIDTH
import com.glancemap.glancemapcompanionapp.map.gpx.PHONE_GPX_COLOR_PALETTE_ARGB
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxColorMode
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxSettings
import com.glancemap.glancemapcompanionapp.map.offline.bundle.labelResource
import com.glancemap.glancemapcompanionapp.map.storage.labelResource
import kotlin.math.roundToInt

@Composable
internal fun GpxColorModeSetting(
    settings: PhoneMapGpxSettings,
    expanded: Boolean,
    onExpand: () -> Unit,
    onDismiss: () -> Unit,
    onSettingsChanged: (PhoneMapGpxSettings) -> Unit,
) {
    MapToolsSettingMenuBox(
        expanded = expanded,
        onDismissRequest = onDismiss,
        button = {
            OutlinedButton(onClick = onExpand, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(settings.colorMode.labelResource()))
            }
        },
    ) {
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

@Composable
internal fun GpxTrackColorSetting(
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
                            color = MaterialTheme.colorScheme.run { if (selected) onSurface else outline },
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
internal fun GpxTrackDirectionSetting(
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
internal fun GpxTrackWidthSetting(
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
internal fun GpxTrackOpacitySetting(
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

private val GPX_COLOR_PALETTE = PHONE_GPX_COLOR_PALETTE_ARGB.map { Color(it) }
