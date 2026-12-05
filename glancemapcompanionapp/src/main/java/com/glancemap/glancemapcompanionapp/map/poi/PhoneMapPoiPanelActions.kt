package com.glancemap.glancemapcompanionapp.map.poi

import androidx.compose.runtime.MutableState
import com.glancemap.glancemapcompanionapp.map.PhoneMapCoordinate
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapCameraSnapshot
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapUiState

internal data class PhoneMapPoiPanelDependencies(
    val ui: MutableState<PhoneMapUiState>,
    val selectedPoi: MutableState<PhoneMapPoi?>,
    val settings: MutableState<PhoneMapPoiSettings>,
    val currentCamera: () -> PhoneMapCameraSnapshot,
    val saveSettings: (PhoneMapPoiSettings) -> PhoneMapPoiSettings,
)

internal class PhoneMapPoiPanelActions(
    private val dependencies: PhoneMapPoiPanelDependencies,
) {
    fun setVisibility(visible: Boolean) {
        dependencies.ui.value =
            dependencies.ui.value.copy(
                contentVisibility =
                    dependencies.ui.value.contentVisibility
                        .copy(pois = visible),
            )
    }

    fun showPoi(poi: PhoneMapPoi) {
        dependencies.selectedPoi.value = poi
        val target = PhoneMapCoordinate(poi.location.latitude, poi.location.longitude)
        dependencies.ui.value =
            dependencies.ui.value.requestSearchTarget(target, dependencies.currentCamera().bearingDegrees)
    }

    fun updateSettings(settings: PhoneMapPoiSettings) {
        dependencies.settings.value = dependencies.saveSettings(settings)
    }
}
