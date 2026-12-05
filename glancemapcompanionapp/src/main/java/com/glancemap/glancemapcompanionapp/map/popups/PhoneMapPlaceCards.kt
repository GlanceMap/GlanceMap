package com.glancemap.glancemapcompanionapp.map.popups

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.ui.unit.IntSize
import com.glancemap.glancemapcompanionapp.hike.PhoneHikeUiState
import com.glancemap.glancemapcompanionapp.hike.PhoneHikeViewModel
import com.glancemap.glancemapcompanionapp.map.mapsforge.OfflineFeatureActions
import com.glancemap.glancemapcompanionapp.map.mapsforge.PhoneMapNavigationTarget
import com.glancemap.glancemapcompanionapp.map.mapsforge.PhoneOfflineMapFeature
import com.glancemap.glancemapcompanionapp.map.mapsforge.PhoneOfflineMapFeatureCard
import com.glancemap.glancemapcompanionapp.map.mapsforge.PhoneOfflineMapFeatureKind
import com.glancemap.glancemapcompanionapp.map.mapsforge.navigationTarget
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapCameraSnapshot
import com.glancemap.glancemapcompanionapp.map.overlays.PhoneMapCheckpointOverlay
import com.glancemap.glancemapcompanionapp.map.overlays.PhoneMapCheckpointOverlayState
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPoi
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPoiDetailsCard
import com.glancemap.glancemapcompanionapp.map.tools.MapTool
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapUiState

internal data class PhoneMapPlaceCardsState(
    val selectedPoi: PhoneMapPoi?,
    val feature: PhoneOfflineMapFeature?,
    val isMetric: Boolean,
    val hikeController: PhoneHikeViewModel?,
    val hikeAvailable: Boolean,
)

internal data class PhoneMapPlaceCardsActions(
    val onDismissPoi: () -> Unit,
    val onDismissFeature: () -> Unit,
    val onNavigateFeature: (PhoneOfflineMapFeature) -> Unit,
    val onSaveFeature: (PhoneOfflineMapFeature) -> Unit,
    val onPoiCheckpointAdded: () -> Unit,
    val onFeatureCheckpointAdded: () -> Unit,
)

internal data class PhoneMapPlaceCardSlots(
    val selectedPoi: MutableState<PhoneMapPoi?>,
    val feature: MutableState<PhoneOfflineMapFeature?>,
    val poiName: MutableState<String>,
    val ui: MutableState<PhoneMapUiState>,
)

internal data class PhoneMapPlaceOverlayInputs(
    val isMetric: Boolean,
    val hikeController: PhoneHikeViewModel?,
    val hike: PhoneHikeUiState,
    val camera: PhoneMapCameraSnapshot,
    val viewport: () -> IntSize,
)

internal data class PhoneMapPlaceOverlaySlots(
    val cards: PhoneMapPlaceCardSlots,
    val checkpoint: MutableState<String?>,
)

@Composable
internal fun BoxScope.PhoneMapPlaceOverlays(
    inputs: PhoneMapPlaceOverlayInputs,
    slots: PhoneMapPlaceOverlaySlots,
    navigate: (PhoneMapNavigationTarget) -> Unit,
    selectPoint: (PhoneMapCoordinate) -> Unit,
) {
    PhoneMapPlaceCards(
        state =
            PhoneMapPlaceCardsState(
                selectedPoi = slots.cards.selectedPoi.value,
                feature = slots.cards.feature.value,
                isMetric = inputs.isMetric,
                hikeController = inputs.hikeController,
                hikeAvailable = inputs.hike.model != null,
            ),
        actions = phoneMapPlaceCardActions(slots.cards, navigate, selectPoint),
    )
    slots.checkpoint.value?.let { checkpointId ->
        PhoneMapCheckpointOverlay(
            state =
                PhoneMapCheckpointOverlayState(
                    checkpointId = checkpointId,
                    hike = inputs.hike,
                    camera = inputs.camera,
                    viewport = inputs.viewport(),
                    isMetric = inputs.isMetric,
                ),
            onDismiss = { slots.checkpoint.value = null },
        )
    }
}

internal fun phoneMapPlaceCardActions(
    slots: PhoneMapPlaceCardSlots,
    navigate: (PhoneMapNavigationTarget) -> Unit,
    selectPoint: (PhoneMapCoordinate) -> Unit,
): PhoneMapPlaceCardsActions =
    PhoneMapPlaceCardsActions(
        onDismissPoi = { slots.selectedPoi.value = null },
        onDismissFeature = { slots.feature.value = null },
        onNavigateFeature = { feature -> navigate(feature.navigationTarget()) },
        onSaveFeature = { feature ->
            slots.poiName.value = feature.name
            selectPoint(PhoneMapCoordinate(feature.location.latitude, feature.location.longitude))
            slots.feature.value = null
        },
        onPoiCheckpointAdded = {
            slots.selectedPoi.value = null
            slots.ui.value = slots.ui.value.openToolPage(MapTool.HIKE, featureSettings = false)
        },
        onFeatureCheckpointAdded = {
            slots.feature.value = null
            slots.ui.value = slots.ui.value.openToolPage(MapTool.HIKE, featureSettings = false)
        },
    )

@Composable
internal fun BoxScope.PhoneMapPlaceCards(
    state: PhoneMapPlaceCardsState,
    actions: PhoneMapPlaceCardsActions,
) {
    state.selectedPoi?.let { poi ->
        PhoneMapPoiDetailsCard(
            poi = poi,
            isMetric = state.isMetric,
            onDismiss = actions.onDismissPoi,
            onUseAsCheckpoint =
                state.hikeController?.takeIf { state.hikeAvailable }?.let { controller ->
                    {
                        controller.checkpointAt(
                            poi.location,
                            poi.label.orEmpty(),
                            "poi/${poi.sourceId}/${poi.id}",
                            requireOnRoute = false,
                        )
                        actions.onPoiCheckpointAdded()
                    }
                },
        )
    }
    state.feature?.takeIf { state.selectedPoi == null }?.let { feature ->
        PhoneOfflineMapFeatureCard(
            feature = feature,
            isMetric = state.isMetric,
            onDismiss = actions.onDismissFeature,
            actions =
                OfflineFeatureActions(
                    onNavigate = { actions.onNavigateFeature(feature) },
                    onSavePoi = { actions.onSaveFeature(feature) },
                    onUseAsCheckpoint =
                        state.hikeController
                            ?.takeIf { state.hikeAvailable && feature.kind == PhoneOfflineMapFeatureKind.POINT }
                            ?.let { controller ->
                                {
                                    controller.checkpointAt(
                                        feature.location,
                                        feature.name,
                                        "map-feature/${feature.location.latitude},${feature.location.longitude}",
                                        requireOnRoute = false,
                                    )
                                    actions.onFeatureCheckpointAdded()
                                }
                            },
                ),
        )
    }
}
