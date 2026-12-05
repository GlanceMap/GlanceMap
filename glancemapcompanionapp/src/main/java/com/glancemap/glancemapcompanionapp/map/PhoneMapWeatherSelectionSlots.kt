package com.glancemap.glancemapcompanionapp.map

import androidx.compose.runtime.MutableState
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPoi
import com.glancemap.glancemapcompanionapp.map.search.PhoneMapSearchResult
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapUiState

internal data class PhoneMapWeatherSelectionSlots(
    val toolbarHidden: MutableState<Boolean>,
    val searchOpen: MutableState<Boolean>,
    val fittedGpx: MutableState<Boolean>,
    val discoveryPicking: MutableState<Boolean>,
    val discoveryPending: MutableState<Boolean>,
    val discoveryOpen: MutableState<Boolean>,
    val poiActive: MutableState<Boolean>,
    val poiPoint: MutableState<PhoneMapCoordinate?>,
    val poiDialog: MutableState<Boolean>,
    val selectedPoi: MutableState<PhoneMapPoi?>,
    val searchSelection: MutableState<PhoneMapSearchResult?>,
    val ui: MutableState<PhoneMapUiState>,
)

internal fun enterPhoneMapWeatherSelection(
    slots: PhoneMapWeatherSelectionSlots,
    clearRouteAnalysis: () -> Unit,
    cancelSearch: () -> Unit,
    bearing: () -> Float,
) {
    clearRouteAnalysis()
    slots.toolbarHidden.value = false
    slots.searchOpen.value = false
    cancelSearch()
    slots.fittedGpx.value = true
    slots.discoveryPicking.value = false
    slots.discoveryPending.value = false
    slots.discoveryOpen.value = false
    slots.poiActive.value = false
    slots.poiPoint.value = null
    slots.poiDialog.value = false
    slots.selectedPoi.value = null
    slots.searchSelection.value = null
    slots.ui.value =
        slots.ui.value
            .closeTool()
            .copy(
                toolLauncherExpanded = false,
                mapMode =
                    slots.ui.value.mapMode
                        .detachFromLocation(bearing()),
            )
}
