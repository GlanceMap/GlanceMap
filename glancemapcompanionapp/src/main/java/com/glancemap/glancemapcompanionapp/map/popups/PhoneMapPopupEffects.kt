package com.glancemap.glancemapcompanionapp.map.popups

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import com.glancemap.glancemapcompanionapp.diagnostics.PhoneDebugCapture
import com.glancemap.glancemapcompanionapp.map.mapsforge.PhoneOfflineMapFeature
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapSource
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPoi
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPoiSettings
import kotlinx.coroutines.delay

private const val POI_SELECTION_PREVIEW_DELAY_MS = 700L

internal data class PhoneMapPopupEffectInputs(
    val poisVisible: Boolean,
    val pois: List<PhoneMapPoi>,
    val captureSessionId: Long,
    val captureActive: Boolean,
    val source: PhoneMapSource,
    val settings: PhoneMapPoiSettings,
)

internal data class PhoneMapPopupEffectSlots(
    val selectedPoi: MutableState<PhoneMapPoi?>,
    val feature: MutableState<PhoneOfflineMapFeature?>,
    val pin: MutableState<PhoneMapCoordinate?>,
    val creationPoint: MutableState<PhoneMapCoordinate?>,
    val creationDialogVisible: MutableState<Boolean>,
)

internal data class PhoneMapPopupEffectActions(
    val currentVisibility: () -> Boolean,
    val currentSettings: () -> PhoneMapPoiSettings,
    val currentCaptureActive: () -> Boolean,
    val onVisibilityChanged: (Boolean) -> Unit,
    val onSourceChanged: () -> Unit,
)

@Composable
internal fun PhoneMapPopupEffects(
    inputs: PhoneMapPopupEffectInputs,
    slots: PhoneMapPopupEffectSlots,
    actions: PhoneMapPopupEffectActions,
) {
    LaunchedEffect(inputs.poisVisible) {
        actions.onVisibilityChanged(actions.currentVisibility())
        if (!actions.currentVisibility()) slots.selectedPoi.value = null
    }
    LaunchedEffect(inputs.pois) {
        if (slots.selectedPoi.value?.id !in inputs.pois.map(PhoneMapPoi::id).toSet()) slots.selectedPoi.value = null
    }
    LaunchedEffect(inputs.pois.size, inputs.captureSessionId, inputs.captureActive) {
        if (actions.currentCaptureActive()) {
            PhoneDebugCapture.log("PhoneMapFeature", "event=poi_result_state results=${inputs.pois.size}")
        }
    }
    LaunchedEffect(
        slots.selectedPoi.value?.id,
        inputs.settings.popupAutoCloseEnabled,
        inputs.settings.popupTimeoutSeconds,
    ) {
        if (slots.selectedPoi.value == null || !actions.currentSettings().popupAutoCloseEnabled) return@LaunchedEffect
        delay(actions.currentSettings().popupTimeoutSeconds * 1_000L)
        slots.selectedPoi.value = null
    }
    LaunchedEffect(inputs.source) {
        actions.onSourceChanged()
    }
    LaunchedEffect(slots.feature.value, inputs.settings.tapPinClosesWithPopup) {
        if (slots.feature.value == null && actions.currentSettings().tapPinClosesWithPopup) slots.pin.value = null
    }
    LaunchedEffect(slots.feature.value, inputs.settings.popupAutoCloseEnabled, inputs.settings.popupTimeoutSeconds) {
        if (slots.feature.value == null || !actions.currentSettings().popupAutoCloseEnabled) return@LaunchedEffect
        delay(actions.currentSettings().popupTimeoutSeconds * 1_000L)
        slots.feature.value = null
    }
    LaunchedEffect(slots.creationPoint.value) {
        val selectedPoint = slots.creationPoint.value ?: return@LaunchedEffect
        if (!slots.creationDialogVisible.value) {
            delay(POI_SELECTION_PREVIEW_DELAY_MS)
            if (slots.creationPoint.value == selectedPoint) slots.creationDialogVisible.value = true
        }
    }
}
