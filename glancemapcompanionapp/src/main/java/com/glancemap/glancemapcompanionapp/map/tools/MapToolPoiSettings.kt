package com.glancemap.glancemapcompanionapp.map.tools

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.controls.labelResource
import com.glancemap.glancemapcompanionapp.map.layers.summary
import com.glancemap.glancemapcompanionapp.map.offline.bundle.labelResource
import com.glancemap.glancemapcompanionapp.map.poi.MAX_PHONE_MAP_POI_POPUP_TIMEOUT_SECONDS
import com.glancemap.glancemapcompanionapp.map.poi.MIN_PHONE_MAP_POI_POPUP_TIMEOUT_SECONDS
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPoiIconSize
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPoiMarkerStyle
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPoiSettings
import com.glancemap.glancemapcompanionapp.map.storage.labelResource
import kotlin.math.roundToInt

@Composable
internal fun MapToolsPoiSettingsPanel(
    section: MapToolFeatureSettingsSection,
    state: MapToolsPoiState,
    actions: MapToolsPanelActions,
) {
    when (section) {
        MapToolFeatureSettingsSection.ROOT ->
            MapToolPanelColumn {
                MapToolsPoiAppearanceSettings(
                    settings = state.settings,
                    onSettingsChanged = actions.onPoiSettingsChanged,
                )
                HorizontalDivider()
                MapToolsSettingsSection(
                    title = stringResource(R.string.map_tools_poi_settings_sources_heading),
                    summary = stringResource(R.string.map_tools_poi_settings_sources_summary),
                    onClick = { actions.onFeatureSettingsSection(MapToolFeatureSettingsSection.POI_SOURCES) },
                )
            }

        MapToolFeatureSettingsSection.POI_SOURCES -> MapToolsPoiSourceSettings(state)
        else -> Unit
    }
}

@Composable
private fun MapToolsPoiSourceSettings(state: MapToolsPoiState) {
    MapToolPanelColumn {
        MapToolsPoiFolderSettings()
        HorizontalDivider()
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
private fun MapToolsPoiAppearanceSettings(
    settings: PhoneMapPoiSettings,
    onSettingsChanged: (PhoneMapPoiSettings) -> Unit,
) {
    val minPopupTimeout = MIN_PHONE_MAP_POI_POPUP_TIMEOUT_SECONDS.toFloat()
    val maxPopupTimeout = MAX_PHONE_MAP_POI_POPUP_TIMEOUT_SECONDS.toFloat()
    MapToolsMapSettingPicker(
        label = stringResource(R.string.map_tools_poi_icon_size),
        selectedLabel = stringResource(settings.iconSize.labelResource()),
        options =
            PhoneMapPoiIconSize.entries.map { size ->
                size to stringResource(size.labelResource())
            },
        onSelect = { size -> onSettingsChanged(settings.copy(iconSize = size)) },
    )
    MapToolsMapSettingPicker(
        label = stringResource(R.string.map_tools_poi_marker_style),
        selectedLabel = stringResource(settings.markerStyle.labelResource()),
        options =
            PhoneMapPoiMarkerStyle.entries.map { style ->
                style to stringResource(style.labelResource())
            },
        onSelect = { style -> onSettingsChanged(settings.copy(markerStyle = style)) },
    )
    MapToolsMapsToggle(
        label = stringResource(R.string.map_tools_poi_show_from_far),
        checked = settings.showFromFar,
        onCheckedChange = { enabled -> onSettingsChanged(settings.copy(showFromFar = enabled)) },
    )
    val listTapOptions =
        listOf(
            true to stringResource(R.string.phone_poi_list_tap_show),
            false to stringResource(R.string.phone_settings_disabled),
        )
    MapToolsMapSettingPicker(
        label = stringResource(R.string.phone_poi_list_tap_to_center),
        selectedLabel = listTapOptions.first { it.first == settings.poiListTapToCenterEnabled }.second,
        options = listTapOptions,
        onSelect = { enabled -> onSettingsChanged(settings.copy(poiListTapToCenterEnabled = enabled)) },
    )
    MapToolsMapsToggle(
        label = stringResource(R.string.map_tools_poi_link_gpx_waypoint_folders),
        checked = settings.linkGpxWaypointPoiFolders,
        onCheckedChange = { enabled -> onSettingsChanged(settings.copy(linkGpxWaypointPoiFolders = enabled)) },
    )
    MapToolsMapsToggle(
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
    MapToolsMapsToggle(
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
