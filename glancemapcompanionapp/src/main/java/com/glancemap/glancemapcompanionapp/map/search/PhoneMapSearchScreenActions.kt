package com.glancemap.glancemapcompanionapp.map.search

import androidx.compose.runtime.MutableState
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapCameraSnapshot
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPoi
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPoiSource
import com.glancemap.glancemapcompanionapp.map.poi.enabledFileNames
import com.glancemap.glancemapcompanionapp.map.settings.PhoneGeneralSettingsPreferences
import com.glancemap.glancemapcompanionapp.map.tools.MapTool
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapUiState

/** What a chosen search result changes on the map. */
internal data class PhoneMapSearchSelectionSlots(
    val searchSelection: MutableState<PhoneMapSearchResult?>,
    val selectedPoi: MutableState<PhoneMapPoi?>,
    val hasFittedGpx: MutableState<Boolean>,
    val ui: MutableState<PhoneMapUiState>,
)

/** Where a chosen search result goes instead of its own card: the weather point being picked. */
internal data class PhoneMapSearchTargets(
    val weatherSelection: Boolean,
    val onWeatherPointSelected: (PhoneMapCoordinate, String?) -> Unit,
)

internal data class PhoneMapSearchInputs(
    val controller: PhoneMapSearchController,
    val camera: PhoneMapCameraSnapshot,
    val general: PhoneGeneralSettingsPreferences,
    val onlineEnabled: MutableState<Boolean>,
    val poiSources: List<PhoneMapPoiSource>,
    val open: MutableState<Boolean>,
    val selection: PhoneMapSearchSelectionSlots,
    val targets: PhoneMapSearchTargets,
    /** Gives the camera to the renderer that follows commands before the map moves to a result. */
    val takeCamera: () -> Unit,
)

internal fun phoneMapSearchActions(inputs: PhoneMapSearchInputs): PhoneMapSearchActions {
    val controller = inputs.controller
    val camera = inputs.camera
    return PhoneMapSearchActions(
        onFocus = { inputs.open.value = true },
        onQueryChanged = { query -> controller.edit(query, PhoneMapCoordinate(camera.latitude, camera.longitude)) },
        onOnlineChanged = { enabled ->
            inputs.general.setOnlineSearchEnabled(enabled)
            inputs.onlineEnabled.value = enabled
            controller.setContext(enabled, inputs.poiSources.enabledFileNames())
        },
        onSearch = { controller.submit(PhoneMapCoordinate(camera.latitude, camera.longitude)) },
        onResultSelected = { result ->
            if (controller.state.value.reply.results
                    .any { it.id == result.id }
            ) {
                inputs.selectResult(result)
            }
        },
        onDismiss = {
            inputs.open.value = false
            controller.cancel()
        },
    )
}

private fun PhoneMapSearchInputs.selectResult(result: PhoneMapSearchResult) {
    val slots = selection
    controller.cancel()
    open.value = false
    slots.selectedPoi.value = null
    // Find trails lists the trails around the place, so the place's own card would only cover them.
    val findingTrails = slots.ui.value.toolPanel.activeTool == MapTool.TRAILS
    slots.searchSelection.value = result.takeUnless { findingTrails }
    if (targets.weatherSelection) targets.onWeatherPointSelected(result.point, result.label)
    slots.hasFittedGpx.value = true
    takeCamera()
    slots.ui.value = slots.ui.value.requestSearchTarget(result.point, camera.bearingDegrees)
}
