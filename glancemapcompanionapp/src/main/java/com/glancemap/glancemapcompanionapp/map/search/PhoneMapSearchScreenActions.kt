package com.glancemap.glancemapcompanionapp.map.search

import androidx.compose.runtime.MutableState
import com.glancemap.glancemapcompanionapp.discovery.TrailDiscoveryQuery
import com.glancemap.glancemapcompanionapp.discovery.TrailDiscoveryViewModel
import com.glancemap.glancemapcompanionapp.map.PhoneMapDiscoveryPointSlots
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapCameraSnapshot
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPoiSource
import com.glancemap.glancemapcompanionapp.map.poi.enabledFileNames
import com.glancemap.glancemapcompanionapp.map.settings.PhoneGeneralSettingsPreferences
import com.glancemap.glancemapcompanionapp.map.tools.MapTool
import com.glancemap.trailcore.geo.GeoPoint

/** Where a chosen search result goes: the weather point being picked, or the open route discovery. */
internal data class PhoneMapSearchTargets(
    val weatherSelection: Boolean,
    val onWeatherPointSelected: (PhoneMapCoordinate, String?) -> Unit,
    val discoveryOpen: MutableState<Boolean>,
    val discovery: TrailDiscoveryViewModel,
)

internal data class PhoneMapSearchInputs(
    val controller: PhoneMapSearchController,
    val camera: PhoneMapCameraSnapshot,
    val general: PhoneGeneralSettingsPreferences,
    val onlineEnabled: MutableState<Boolean>,
    val poiSources: List<PhoneMapPoiSource>,
    val open: MutableState<Boolean>,
    val selection: PhoneMapDiscoveryPointSlots,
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
    slots.searchSelection.value = result
    val ui = slots.ui.value
    if (targets.weatherSelection) {
        targets.onWeatherPointSelected(result.point, result.label)
    } else if (targets.discoveryOpen.value && ui.toolPanel.activeTool == MapTool.GPX) {
        slots.pickingPoint.value = false
        slots.nearMePending.value = false
        slots.searchPoint.value = result.point
        targets.discovery.controller.submit(
            TrailDiscoveryQuery(GeoPoint(result.point.latitude, result.point.longitude)),
            targets.discovery.settings.value.enabled,
        )
    }
    slots.hasFittedGpx.value = true
    takeCamera()
    slots.ui.value = slots.ui.value.requestSearchTarget(result.point, camera.bearingDegrees)
}
