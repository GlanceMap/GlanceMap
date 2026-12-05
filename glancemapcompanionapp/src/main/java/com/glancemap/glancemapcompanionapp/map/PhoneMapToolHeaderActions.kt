package com.glancemap.glancemapcompanionapp.map

import android.content.res.Resources
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.recording.phoneRecordingHeaderActions
import com.glancemap.glancemapcompanionapp.map.tools.MapTool
import com.glancemap.glancemapcompanionapp.map.tools.MapToolContentMode
import com.glancemap.glancemapcompanionapp.map.tools.MapToolsLayerState
import com.glancemap.glancemapcompanionapp.map.tools.MapToolsPanelState
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapComparisonLayer

internal data class PhoneMapToolHeaderActions(
    val onGeneralSettingsChanged: (PhoneGeneralSettings) -> Unit,
    val hikeHeaderAction: @Composable () -> Unit,
    val libraryHeaderContent: @Composable () -> Unit,
    val onMapLegend: (List<PhoneMapLegendView>) -> Unit,
    val onRouteToolSettings: () -> Unit,
)

@Composable
internal fun phoneMapToolHeader(
    tool: MapTool,
    state: MapToolsPanelState,
    contentMode: MapToolContentMode,
    resources: Resources,
    actions: PhoneMapToolHeaderActions,
) {
    when (tool) {
        MapTool.REC -> phoneRecordingHeaderActions(state.general.settings, actions.onGeneralSettingsChanged)
        MapTool.HIKE -> actions.hikeHeaderAction()
        MapTool.LIBRARY -> {
            if (contentMode == MapToolContentMode.MAIN) actions.libraryHeaderContent()
        }

        MapTool.LAYER -> phoneMapLegendHeader(state.layer, resources, actions.onMapLegend)

        MapTool.GPX_TOOLS ->
            IconButton(onClick = actions.onRouteToolSettings) {
                Icon(
                    imageVector = Icons.Filled.Settings,
                    contentDescription = stringResource(R.string.map_tool_action_settings_content_description),
                )
            }

        else -> Unit
    }
}

@Composable
private fun phoneMapLegendHeader(
    layer: MapToolsLayerState,
    resources: Resources,
    onMapLegend: (List<PhoneMapLegendView>) -> Unit,
) {
    val baseLabel = stringResource(R.string.map_layer_base_source)
    val comparisonLabel = stringResource(R.string.map_layer_comparison)
    val base = layer.base.asComparisonLayer(layer.baseOnlineSource)
    val baseSourceLabel = comparisonLayerLabel(base)
    val comparisonSourceLabel = layer.comparison.layer?.let { comparisonLayerLabel(it) }
    val views =
        buildList {
            add(
                PhoneMapLegendView(
                    label = baseLabel,
                    sourceLabel =
                        if (base is PhoneMapComparisonLayer.Offline) {
                            layer.baseThemeConfig.summary(resources::getString)
                        } else {
                            baseSourceLabel
                        },
                    themeId =
                        layer.baseThemeConfig.themeId.takeIf {
                            base is PhoneMapComparisonLayer.Offline
                        },
                ),
            )
            layer.comparison.layer?.let { comparison ->
                add(
                    PhoneMapLegendView(
                        label = comparisonLabel,
                        sourceLabel =
                            if (comparison is PhoneMapComparisonLayer.Offline) {
                                layer.comparisonThemeConfig.summary(resources::getString)
                            } else {
                                comparisonSourceLabel.orEmpty()
                            },
                        themeId =
                            layer.comparisonThemeConfig.themeId.takeIf {
                                comparison is PhoneMapComparisonLayer.Offline
                            },
                    ),
                )
            }
        }
    IconButton(onClick = { onMapLegend(views) }) {
        Icon(
            painter = painterResource(R.drawable.ic_map_legend),
            contentDescription = stringResource(R.string.map_legend_title),
        )
    }
}
