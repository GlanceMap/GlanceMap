package com.glancemap.glancemapcompanionapp.map.gpx

import androidx.compose.runtime.MutableState
import com.glancemap.glancemapcompanionapp.map.routeanalysis.PhoneMapRouteAnalysis
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapUiState

internal data class PhoneMapGpxPanelDependencies(
    val ui: MutableState<PhoneMapUiState>,
    val settings: MutableState<PhoneMapGpxSettings>,
    val items: () -> List<PhoneMapGpxItem>,
    val analysis: () -> PhoneMapRouteAnalysis?,
    val clearAnalysis: () -> Unit,
    val invalidateAnalysis: () -> Unit,
    val toggleItem: (String) -> Unit,
    val saveSettings: (PhoneMapGpxSettings) -> PhoneMapGpxSettings,
    val applyAppearanceToAll: (PhoneMapGpxSettings, PhoneMapGpxSettings) -> PhoneMapGpxSettings,
)

internal class PhoneMapGpxPanelActions(
    private val dependencies: PhoneMapGpxPanelDependencies,
) {
    fun setVisibility(visible: Boolean) {
        if (!visible) dependencies.clearAnalysis()
        dependencies.ui.value =
            dependencies.ui.value.copy(
                contentVisibility =
                    dependencies.ui.value.contentVisibility
                        .copy(gpxTracks = visible),
            )
    }

    fun toggleItem(id: String) {
        val disablesRouteSource =
            dependencies.analysis()?.trackId == id &&
                dependencies.items().firstOrNull { item -> item.id == id }?.enabled == true
        if (disablesRouteSource) {
            dependencies.clearAnalysis()
        } else {
            dependencies.invalidateAnalysis()
        }
        dependencies.toggleItem(id)
    }

    fun updateSettings(settings: PhoneMapGpxSettings) {
        if (!settings.inspectionEnabled) dependencies.clearAnalysis() else dependencies.invalidateAnalysis()
        dependencies.settings.value = dependencies.saveSettings(settings)
    }

    fun applyAppearanceToAll(settings: PhoneMapGpxSettings) {
        dependencies.settings.value = dependencies.applyAppearanceToAll(dependencies.settings.value, settings)
    }
}
