package com.glancemap.glancemapcompanionapp.map

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import com.glancemap.glancemapcompanionapp.discovery.PublishedTrail
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.glancemapcompanionapp.map.tools.MapTool
import com.glancemap.glancemapcompanionapp.map.tools.MapToolPanelMode
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapUiState

internal data class PhoneMapDiscoveryState(
    val open: MutableState<Boolean>,
    val pickingPoint: MutableState<Boolean>,
    val nearMePending: MutableState<Boolean>,
    val searchPoint: MutableState<PhoneMapCoordinate?>,
    val preview: MutableState<PublishedTrail?>,
)

@Composable
internal fun rememberPhoneMapDiscoveryState(
    open: MutableState<Boolean>,
    pickingPoint: MutableState<Boolean>,
    nearMePending: MutableState<Boolean>,
): PhoneMapDiscoveryState {
    val searchPoint = remember { mutableStateOf<PhoneMapCoordinate?>(null) }
    val preview = remember { mutableStateOf<PublishedTrail?>(null) }
    return remember(open, pickingPoint, nearMePending) {
        PhoneMapDiscoveryState(open, pickingPoint, nearMePending, searchPoint, preview)
    }
}

@Composable
internal fun PhoneMapDiscoveryEffects(
    state: PhoneMapDiscoveryState,
    ui: MutableState<PhoneMapUiState>,
    initialRequest: Long?,
) {
    LaunchedEffect(initialRequest) {
        if (initialRequest != null) {
            state.open.value = true
            ui.value = ui.value.openToolPage(MapTool.GPX, featureSettings = false)
        }
    }
    LaunchedEffect(state.open.value, ui.value.toolPanel.activeTool, ui.value.toolPanel.mode) {
        if (
            !state.open.value ||
            ui.value.toolPanel.activeTool != MapTool.GPX ||
            ui.value.toolPanel.mode == MapToolPanelMode.CLOSED
        ) {
            state.pickingPoint.value = false
            state.nearMePending.value = false
        }
    }
}
