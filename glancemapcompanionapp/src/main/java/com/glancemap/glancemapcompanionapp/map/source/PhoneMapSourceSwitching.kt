package com.glancemap.glancemapcompanionapp.map.source

import androidx.compose.runtime.MutableState
import com.glancemap.glancemapcompanionapp.map.camera.PhoneMapCameraRenderer
import com.glancemap.glancemapcompanionapp.map.camera.PhoneMapCameraState
import com.glancemap.glancemapcompanionapp.map.maplibre.MapRuntime
import com.glancemap.glancemapcompanionapp.map.maplibre.cameraSnapshotOrNull
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapLiveMetricsPosition
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapSource
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMap
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMapError
import com.glancemap.glancemapcompanionapp.map.render.PhoneMapRendererCatalog
import com.glancemap.glancemapcompanionapp.map.render.PhoneOnlineMapSource
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapSourcePreference
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapSourcePreferences
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapComparisonLayer
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapUiState

/** The map state that changes when the base map moves between an offline map and an online source. */
internal data class PhoneMapSourceSlots(
    val ui: MutableState<PhoneMapUiState>,
    val preference: MutableState<PhoneMapSourcePreference>,
    val missingStartupMap: MutableState<Boolean>,
    val camera: MutableState<PhoneMapCameraState>,
    val runtime: MutableState<MapRuntime>,
    val livePosition: MutableState<PhoneMapLiveMetricsPosition?>,
    val offlineMaps: MutableState<List<PhoneOfflineMap>>,
    val offlineError: MutableState<PhoneOfflineMapError?>,
    val locationMessage: MutableState<Int?>,
)

/** Switches the base map, saves the choice and clears what belonged to the previous map. */
internal class PhoneMapSourceSwitching(
    private val slots: PhoneMapSourceSlots,
    private val preferences: PhoneMapSourcePreferences,
) {
    fun switchToOffline(selectedMap: PhoneOfflineMap) {
        slots.ui.value = slots.ui.value.nextComparisonSelectionRequest()
        slots.preference.value = preferences.saveOffline(selectedMap)
        switchToOfflineRenderer(PhoneMapSource.Offline(selectedMap))
    }

    /** Shows No map; Compare turns off, since No map is never compared. */
    fun switchToNoMap() {
        slots.ui.value = slots.ui.value.nextComparisonSelectionRequest()
        slots.preference.value = preferences.saveNoMap()
        switchToOfflineRenderer(PhoneMapSource.NoMap)
    }

    /** No map draws on the offline renderer, so it takes over the camera exactly like an offline map. */
    private fun switchToOfflineRenderer(source: PhoneMapSource) {
        slots.missingStartupMap.value = false
        val camera = slots.camera.value
        if (camera.publisher == PhoneMapCameraRenderer.BASE) {
            val runtime = slots.runtime.value
            runtime.map
                ?.cameraSnapshotOrNull(runtime.mapView?.pixelRatio?.toDouble() ?: 1.0)
                ?.let { slots.camera.value = PhoneMapCameraState(it) }
        }
        slots.livePosition.value = null
        slots.runtime.value = slots.runtime.value.invalidate()
        slots.ui.value =
            slots.ui.value
                .changeBaseSource(source)
                .clearUnavailableComparison(slots.offlineMaps.value)
        slots.offlineError.value = null
        slots.locationMessage.value = null
    }

    /** Shows [requestedSource] when it is available; [persistSelection] also saves it as the user's choice. */
    fun activateOnline(
        requestedSource: PhoneOnlineMapSource,
        persistSelection: Boolean,
    ) {
        val onlineSource = requestedSource.takeIf(PhoneMapRendererCatalog::isOnlineSourceAvailable) ?: return
        if (persistSelection) {
            slots.preference.value = preferences.saveOnline(onlineSource)
        }
        slots.missingStartupMap.value = false
        slots.livePosition.value = null
        slots.ui.value =
            slots.ui.value
                .nextComparisonSelectionRequest()
                .copy(source = PhoneMapSource.Online)
                .let { state ->
                    val comparisonLayer =
                        state.comparison.layer.takeUnless { layer ->
                            layer == PhoneMapComparisonLayer.Online(onlineSource)
                        }
                    if (comparisonLayer == state.comparison.layer) {
                        state
                    } else {
                        state.selectComparisonLayer(comparisonLayer)
                    }
                }.clearUnavailableComparison(slots.offlineMaps.value)
        slots.offlineError.value = null
        slots.locationMessage.value = null
    }

    fun selectOnline(requestedSource: PhoneOnlineMapSource) {
        activateOnline(requestedSource, true)
    }

    /** Returns to the saved online source; [selectedOnlineSource] is the one the screen shows now. */
    fun switchToOnline(selectedOnlineSource: PhoneOnlineMapSource) {
        slots.preference.value = preferences.restoreOnline()
        activateOnline(selectedOnlineSource, false)
    }
}
