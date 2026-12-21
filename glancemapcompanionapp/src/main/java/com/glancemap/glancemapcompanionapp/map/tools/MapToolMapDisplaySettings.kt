package com.glancemap.glancemapcompanionapp.map.tools

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.controls.labelResource
import com.glancemap.glancemapcompanionapp.map.offline.bundle.labelResource
import com.glancemap.glancemapcompanionapp.map.settings.MAX_PHONE_MAP_AUTO_RECENTER_DELAY_SECONDS
import com.glancemap.glancemapcompanionapp.map.settings.MAX_PHONE_MAP_FULLSCREEN_AUTO_DELAY_SECONDS
import com.glancemap.glancemapcompanionapp.map.settings.MIN_PHONE_MAP_AUTO_RECENTER_DELAY_SECONDS
import com.glancemap.glancemapcompanionapp.map.settings.MIN_PHONE_MAP_FULLSCREEN_AUTO_DELAY_SECONDS
import com.glancemap.glancemapcompanionapp.map.settings.PhoneFullscreenControl
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapLabelSize
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapMarkerAnchor
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapMarkerStyle
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapNorthIndicatorMode
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapSettings
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapZoomButtonsMode
import com.glancemap.glancemapcompanionapp.map.storage.labelResource
import kotlin.math.roundToInt

@Composable
internal fun MapToolsMapFullscreenSettings(
    settings: PhoneMapSettings,
    onSettingsChanged: (PhoneMapSettings) -> Unit,
) {
    MapToolsCollapsibleSection(stringResource(R.string.phone_fullscreen_mode)) {
        MapToolsFullscreenRows(settings, onSettingsChanged)
    }
}

/** The full-screen rows, shown when the section is open. */
@Composable
private fun MapToolsFullscreenRows(
    settings: PhoneMapSettings,
    onSettingsChanged: (PhoneMapSettings) -> Unit,
) {
    MapToolsMapsToggle(
        label = stringResource(R.string.phone_fullscreen_auto_mode),
        checked = settings.fullscreenAutoEnabled,
        onCheckedChange = { enabled -> onSettingsChanged(settings.copy(fullscreenAutoEnabled = enabled)) },
    )
    Text(stringResource(R.string.phone_fullscreen_auto_mode_summary))
    if (settings.fullscreenAutoEnabled) MapToolsFullscreenAutoDelaySetting(settings, onSettingsChanged)
    Text(stringResource(R.string.phone_fullscreen_controls_help))
    PhoneFullscreenControl.entries.forEach { control ->
        MapToolsMapsToggle(
            label = stringResource(fullscreenControlLabels.getValue(control)),
            checked = control in settings.fullscreenVisibleControls,
            onCheckedChange = { visible ->
                val controls = settings.fullscreenVisibleControls
                onSettingsChanged(
                    settings.copy(fullscreenVisibleControls = if (visible) controls + control else controls - control),
                )
            },
        )
    }
}

private val fullscreenControlLabels =
    mapOf(
        PhoneFullscreenControl.MENU to R.string.phone_fullscreen_menu,
        PhoneFullscreenControl.ZOOM to R.string.phone_fullscreen_zoom,
        PhoneFullscreenControl.NORTH to R.string.phone_fullscreen_north,
        PhoneFullscreenControl.MODE to R.string.phone_fullscreen_mode_button,
        PhoneFullscreenControl.METRICS to R.string.phone_fullscreen_metrics,
        PhoneFullscreenControl.SEARCH to R.string.phone_fullscreen_search,
    )

/** The watch's auto-mode delay: full screen opens after this many seconds without touching the map. */
@Composable
private fun MapToolsFullscreenAutoDelaySetting(
    settings: PhoneMapSettings,
    onSettingsChanged: (PhoneMapSettings) -> Unit,
) {
    Text(stringResource(R.string.phone_fullscreen_auto_delay, settings.fullscreenAutoDelaySeconds))
    Slider(
        value = settings.fullscreenAutoDelaySeconds.toFloat(),
        onValueChange = { value -> onSettingsChanged(settings.copy(fullscreenAutoDelaySeconds = value.roundToInt())) },
        valueRange =
            MIN_PHONE_MAP_FULLSCREEN_AUTO_DELAY_SECONDS
                .toFloat()
                .rangeTo(MAX_PHONE_MAP_FULLSCREEN_AUTO_DELAY_SECONDS.toFloat()),
        steps = MAX_PHONE_MAP_FULLSCREEN_AUTO_DELAY_SECONDS - MIN_PHONE_MAP_FULLSCREEN_AUTO_DELAY_SECONDS - 1,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
internal fun MapToolsMapLocationSettings(
    settings: PhoneMapSettings,
    onSettingsChanged: (PhoneMapSettings) -> Unit,
) {
    MapToolsMapSettingPicker(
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
    MapToolsMapsToggle(
        label = stringResource(R.string.map_tools_maps_auto_recenter),
        checked = settings.autoRecenterEnabled,
        onCheckedChange = { enabled -> onSettingsChanged(settings.copy(autoRecenterEnabled = enabled)) },
    )
    if (settings.autoRecenterEnabled) {
        MapToolsMapScaleDelaySetting(
            settings = settings,
            onSettingsChanged = onSettingsChanged,
        )
    }
}

/** Display rows, in the watch's order. */
@Composable
internal fun MapToolsMapDisplayOptions(
    settings: PhoneMapSettings,
    onSettingsChanged: (PhoneMapSettings) -> Unit,
) {
    MapToolsMapsToggle(
        label = stringResource(R.string.phone_map_offline_feature_tap),
        checked = settings.offlineFeatureTapEnabled,
        onCheckedChange = { enabled -> onSettingsChanged(settings.copy(offlineFeatureTapEnabled = enabled)) },
    )
    MapToolsMapSettingPicker(
        label = stringResource(R.string.map_tools_maps_north_indicator),
        selectedLabel = stringResource(settings.northIndicatorMode.labelResource()),
        options =
            PhoneMapNorthIndicatorMode.entries.map { mode ->
                mode to stringResource(mode.labelResource())
            },
        onSelect = { mode -> onSettingsChanged(settings.copy(northIndicatorMode = mode)) },
    )
    MapToolsZoomButtonSettings(settings, onSettingsChanged)
    val labelSizes =
        listOf(
            PhoneMapLabelSize.SMALL to stringResource(R.string.phone_map_label_small),
            PhoneMapLabelSize.DEFAULT to stringResource(R.string.phone_map_label_default),
            PhoneMapLabelSize.LARGE to stringResource(R.string.phone_map_label_large),
            PhoneMapLabelSize.EXTRA_LARGE to stringResource(R.string.phone_map_label_extra_large),
        )
    MapToolsMapSettingPicker(
        label = stringResource(R.string.phone_map_label_size),
        selectedLabel = labelSizes.first { it.first == settings.mapLabelSize }.second,
        options = labelSizes,
        onSelect = { size -> onSettingsChanged(settings.copy(mapLabelSize = size)) },
    )
    MapToolsMapsToggle(
        label = stringResource(R.string.phone_map_offline_upright_labels),
        checked = settings.offlineUprightLabelsEnabled,
        onCheckedChange = { enabled -> onSettingsChanged(settings.copy(offlineUprightLabelsEnabled = enabled)) },
    )
    MapToolsMapSettingPicker(
        label = stringResource(R.string.map_tools_maps_marker_style),
        selectedLabel = stringResource(settings.markerStyle.labelResource()),
        options =
            PhoneMapMarkerStyle.entries.map { style ->
                style to stringResource(style.labelResource())
            },
        onSelect = { style -> onSettingsChanged(settings.copy(markerStyle = style)) },
    )
    MapToolsMapsToggle(
        label = stringResource(R.string.map_tools_maps_accuracy_circle),
        checked = settings.gpsAccuracyCircleEnabled,
        onCheckedChange = { enabled -> onSettingsChanged(settings.copy(gpsAccuracyCircleEnabled = enabled)) },
    )
    MapToolsMapsToggle(
        label = stringResource(R.string.phone_map_toolbar_icons_only),
        checked = settings.toolbarIconsOnly,
        onCheckedChange = { enabled -> onSettingsChanged(settings.copy(toolbarIconsOnly = enabled)) },
    )
}

@Composable
private fun MapToolsZoomButtonSettings(
    settings: PhoneMapSettings,
    onSettingsChanged: (PhoneMapSettings) -> Unit,
) {
    MapToolsMapSettingPicker(
        label = stringResource(R.string.map_tools_maps_zoom_buttons),
        selectedLabel = stringResource(settings.zoomButtonsMode.labelResource()),
        options =
            PhoneMapZoomButtonsMode.entries.map { mode ->
                mode to stringResource(mode.labelResource())
            },
        onSelect = { mode -> onSettingsChanged(settings.copy(zoomButtonsMode = mode)) },
    )
}

@Composable
private fun MapToolsMapScaleDelaySetting(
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

private fun PhoneMapNorthIndicatorMode.labelResource(): Int =
    when (this) {
        PhoneMapNorthIndicatorMode.ALWAYS -> R.string.map_tools_maps_north_indicator_always
        PhoneMapNorthIndicatorMode.COMPASS_ONLY -> R.string.map_tools_maps_north_indicator_compass_only
        PhoneMapNorthIndicatorMode.NORTH_UP_ONLY -> R.string.map_tools_maps_north_indicator_north_up_only
        PhoneMapNorthIndicatorMode.NEVER -> R.string.map_tools_maps_north_indicator_never
    }

private fun PhoneMapMarkerStyle.labelResource(): Int =
    when (this) {
        PhoneMapMarkerStyle.DOT -> R.string.map_tools_maps_marker_style_dot
        PhoneMapMarkerStyle.DOT_ONLY -> R.string.map_tools_maps_marker_style_dot_only
        PhoneMapMarkerStyle.TRIANGLE -> R.string.map_tools_maps_marker_style_triangle
    }

private fun PhoneMapZoomButtonsMode.labelResource(): Int =
    when (this) {
        PhoneMapZoomButtonsMode.BOTH -> R.string.map_tools_maps_zoom_buttons_both
        PhoneMapZoomButtonsMode.HIDE_BOTH -> R.string.map_tools_maps_zoom_buttons_hide_both
        PhoneMapZoomButtonsMode.HIDE_PLUS -> R.string.map_tools_maps_zoom_buttons_hide_plus
        PhoneMapZoomButtonsMode.HIDE_MINUS -> R.string.map_tools_maps_zoom_buttons_hide_minus
    }
