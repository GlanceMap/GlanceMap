package com.glancemap.glancemapcompanionapp.map.tools

import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import com.glancemap.glancemapcompanionapp.diagnostics.PhonePerformanceTelemetry
import com.glancemap.glancemapcompanionapp.diagnostics.phonePerformanceScreenName

/** Names the open panel for the debug capture's frame summaries and screen-open timings. */
@Composable
internal fun MapToolPerformanceScreen(state: MapToolPanelState) {
    val name = state.performanceScreenName()
    SideEffect { PhonePerformanceTelemetry.setScreen(name) }
}

internal fun MapToolPanelState.performanceScreenName(): String =
    phonePerformanceScreenName(
        tool = (if (hasFeatureSettingsBack) settingsTool ?: activeTool else activeTool)?.name,
        mode = mode.name,
        settingsPage = featureSettingsSection.takeIf { hasFeatureSettingsBack }?.name,
    )
