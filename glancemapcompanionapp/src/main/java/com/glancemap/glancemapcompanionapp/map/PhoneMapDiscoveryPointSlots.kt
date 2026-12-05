package com.glancemap.glancemapcompanionapp.map

import androidx.compose.runtime.MutableState
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPoi
import com.glancemap.glancemapcompanionapp.map.search.PhoneMapSearchResult
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapUiState

internal data class PhoneMapDiscoveryPointSlots(
    val pickingPoint: MutableState<Boolean>,
    val nearMePending: MutableState<Boolean>,
    val searchPoint: MutableState<PhoneMapCoordinate?>,
    val searchSelection: MutableState<PhoneMapSearchResult?>,
    val selectedPoi: MutableState<PhoneMapPoi?>,
    val hasFittedGpx: MutableState<Boolean>,
    val ui: MutableState<PhoneMapUiState>,
)

internal fun selectPhoneMapDiscoveryPoint(
    point: PhoneMapCoordinate,
    slots: PhoneMapDiscoveryPointSlots,
    submit: (PhoneMapCoordinate) -> Unit,
    bearing: () -> Float,
) {
    slots.pickingPoint.value = false
    slots.nearMePending.value = false
    slots.searchPoint.value = point
    slots.searchSelection.value = null
    slots.selectedPoi.value = null
    slots.hasFittedGpx.value = true
    submit(point)
    slots.ui.value = slots.ui.value.requestSearchTarget(point, bearing())
}
