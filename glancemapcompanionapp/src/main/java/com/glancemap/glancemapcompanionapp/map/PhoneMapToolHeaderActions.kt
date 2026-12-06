package com.glancemap.glancemapcompanionapp.map

import android.content.res.Resources
import android.widget.Toast
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsBike
import androidx.compose.material.icons.filled.Hiking
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.controls.PhoneMapFullscreenHeaderButton
import com.glancemap.glancemapcompanionapp.map.layers.asComparisonLayer
import com.glancemap.glancemapcompanionapp.map.layers.comparisonLayerLabel
import com.glancemap.glancemapcompanionapp.map.layers.summary
import com.glancemap.glancemapcompanionapp.map.recording.PhoneRecordingPauseSource
import com.glancemap.glancemapcompanionapp.map.recording.PhoneRecordingSessionStore
import com.glancemap.glancemapcompanionapp.map.recording.PhoneRecordingSettingsPreferences
import com.glancemap.glancemapcompanionapp.map.recording.PhoneRecordingSettingsState
import com.glancemap.glancemapcompanionapp.map.recording.phoneRecordingStopAction
import com.glancemap.glancemapcompanionapp.map.recording.rememberPhoneRecordingStartAction
import com.glancemap.glancemapcompanionapp.map.recording.requestPhoneRecordingPauseOrResume
import com.glancemap.glancemapcompanionapp.map.settings.PhoneActivityProfile
import com.glancemap.glancemapcompanionapp.map.settings.PhoneGeneralSettings
import com.glancemap.glancemapcompanionapp.map.tools.MapTool
import com.glancemap.glancemapcompanionapp.map.tools.MapToolContentMode
import com.glancemap.glancemapcompanionapp.map.tools.MapToolsLayerState
import com.glancemap.glancemapcompanionapp.map.tools.MapToolsPanelState
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapComparisonLayer
import com.glancemap.trailcore.recording.RecordingSessionPhase

internal data class PhoneMapToolHeaderActions(
    val onGeneralSettingsChanged: (PhoneGeneralSettings) -> Unit,
    val hikeHeaderAction: @Composable () -> Unit,
    val libraryHeaderContent: @Composable () -> Unit,
    val onMapLegend: (List<PhoneMapLegendView>) -> Unit,
    val onRouteToolSettings: () -> Unit,
    val onEnterFullscreen: () -> Unit = {},
)

@Composable
internal fun PhoneMapToolHeader(
    tool: MapTool,
    state: MapToolsPanelState,
    contentMode: MapToolContentMode,
    resources: Resources,
    actions: PhoneMapToolHeaderActions,
) {
    when (tool) {
        MapTool.REC -> PhoneRecordingHeaderActions(state.general.settings, actions.onGeneralSettingsChanged)
        MapTool.HIKE -> actions.hikeHeaderAction()
        MapTool.LIBRARY -> {
            if (contentMode == MapToolContentMode.MAIN) actions.libraryHeaderContent()
        }

        MapTool.LAYER -> {
            // Full screen sits left of Legend, with an "A" while auto mode is on.
            PhoneMapFullscreenHeaderButton(state.maps.settings.fullscreenAutoEnabled, actions.onEnterFullscreen)
            PhoneMapLegendHeader(state.layer, resources, actions.onMapLegend)
        }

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
private fun PhoneMapLegendHeader(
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

@Composable
internal fun PhoneRecordingHeaderActions(
    settings: PhoneGeneralSettings,
    onSettingsChanged: (PhoneGeneralSettings) -> Unit,
) {
    val context = LocalContext.current
    val recording by PhoneRecordingSessionStore.state.collectAsStateWithLifecycle()
    val recordingSettings by PhoneRecordingSettingsState.state.collectAsStateWithLifecycle()
    val preferences = remember(context) { PhoneRecordingSettingsPreferences(context) }
    val start =
        rememberPhoneRecordingStartAction { granted ->
            if (!granted) Toast.makeText(context, R.string.phone_rec_status_permission, Toast.LENGTH_LONG).show()
        }
    val stop = phoneRecordingStopAction(recording)
    val active = recording.session.isActive
    val paused = recording.session.phase == RecordingSessionPhase.PAUSED
    val busy = recording.session.phase == RecordingSessionPhase.SAVING
    val profile = if (active) recording.activityProfile else settings.activityProfile
    val hiking = profile == PhoneActivityProfile.HIKE
    val profileIcon = if (hiking) Icons.Filled.Hiking else Icons.AutoMirrored.Filled.DirectionsBike
    val profileLabel =
        if (hiking) R.string.map_tools_settings_activity_hike else R.string.map_tools_settings_activity_bike
    IconButton(enabled = !busy, onClick = {
        if (!active) {
            start()
        } else {
            requestPhoneRecordingPauseOrResume(context, paused, PhoneRecordingPauseSource.BUTTON)
        }
    }) {
        Icon(
            imageVector = if (active && !paused) Icons.Filled.Pause else Icons.Filled.PlayArrow,
            contentDescription =
                stringResource(
                    when {
                        !active -> R.string.phone_rec_start
                        paused -> R.string.phone_rec_resume
                        else -> R.string.phone_rec_pause
                    },
                ),
        )
    }
    IconButton(enabled = active && !busy, onClick = stop) {
        Icon(Icons.Filled.Stop, contentDescription = stringResource(R.string.phone_rec_stop))
    }
    IconButton(enabled = !active, onClick = {
        val next = if (hiking) PhoneActivityProfile.BIKE else PhoneActivityProfile.HIKE
        onSettingsChanged(settings.copy(activityProfile = next))
        PhoneRecordingSettingsState.publish(
            preferences.applyGpsPreset(recordingSettings, next, recordingSettings.gpsUsageProfile),
        )
    }) {
        Icon(
            imageVector = profileIcon,
            contentDescription = stringResource(profileLabel),
        )
    }
}
