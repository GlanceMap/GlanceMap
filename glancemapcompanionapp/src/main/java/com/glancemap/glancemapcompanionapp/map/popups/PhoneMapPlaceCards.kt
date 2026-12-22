package com.glancemap.glancemapcompanionapp.map.popups

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntSize
import com.glancemap.glancemapcompanionapp.hike.PhoneHikeUiState
import com.glancemap.glancemapcompanionapp.hike.PhoneHikeViewModel
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxTrackTapState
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
import com.glancemap.glancemapcompanionapp.map.overlays.PhoneMapCheckpointPlace
import com.glancemap.glancemapcompanionapp.map.overlays.PhoneMapCheckpointSelection
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPoi
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPoiDetailsCard
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPoiStack
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPoiStackPosition
import com.glancemap.glancemapcompanionapp.map.poi.canSaveAsUserPoi
import com.glancemap.glancemapcompanionapp.map.poi.labelResource
import com.glancemap.glancemapcompanionapp.map.poi.phoneMapPoiStacks
import com.glancemap.glancemapcompanionapp.map.poi.stackOf
import com.glancemap.glancemapcompanionapp.map.poi.stepFrom
import com.glancemap.glancemapcompanionapp.map.tools.MapTool
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapUiState

internal data class PhoneMapPlaceCardsState(
    val selectedPoi: PhoneMapPoi?,
    val feature: PhoneOfflineMapFeature?,
    val isMetric: Boolean,
    val hikeController: PhoneHikeViewModel?,
    val hikeAvailable: Boolean,
    /** The POIs drawn at the selected POI's place, itself included, in the card's order. */
    val poiStack: PhoneMapPoiStack? = null,
)

internal data class PhoneMapPlaceCardsActions(
    val onDismissPoi: () -> Unit,
    val onNavigatePoi: (PhoneMapNavigationTarget) -> Unit,
    val onSavePoi: (PhoneMapPoi) -> Unit,
    val onDismissFeature: () -> Unit,
    val onNavigateFeature: (PhoneOfflineMapFeature) -> Unit,
    val onSaveFeature: (PhoneOfflineMapFeature) -> Unit,
    val onPoiCheckpointAdded: () -> Unit,
    val onFeatureCheckpointAdded: () -> Unit,
    /** Shows another POI at the same place, as a tap on its marker would. */
    val onSelectPoi: (PhoneMapPoi) -> Unit = {},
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
    val camera: () -> PhoneMapCameraSnapshot,
    val viewport: () -> IntSize,
    /** The POIs on the map, so the card can step through those at the selected POI's place. */
    val pois: List<PhoneMapPoi> = emptyList(),
    /** Whether the Activity's route is drawn on the map; its checkpoints are only offered then. */
    val routeOnMap: Boolean = true,
    /** The drawn GPX tracks a tap can open a card for; null leaves tracks untappable. */
    val gpxTracks: PhoneMapGpxTrackCardInputs? = null,
) {
    /** "Use as checkpoint" only where it visibly adds a flag: a route is loaded and shown on this map. */
    val checkpointsAvailable: Boolean get() = hike.model != null && routeOnMap
}

internal data class PhoneMapPlaceOverlaySlots(
    val cards: PhoneMapPlaceCardSlots,
    val checkpoint: PhoneMapCheckpointSelection,
    val gpxTrack: PhoneMapGpxTrackTapState? = null,
)

@Composable
internal fun BoxScope.PhoneMapPlaceOverlays(
    inputs: PhoneMapPlaceOverlayInputs,
    slots: PhoneMapPlaceOverlaySlots,
    navigate: (PhoneMapNavigationTarget) -> Unit,
    selectPoint: (PhoneMapCoordinate) -> Unit,
) {
    val selectedPoi = slots.cards.selectedPoi.value
    // The same grouping the markers use, so the card counts what the badge shows.
    val poiStacks = remember(inputs.pois) { inputs.pois.phoneMapPoiStacks() }
    PhoneMapPlaceCards(
        state =
            PhoneMapPlaceCardsState(
                selectedPoi = selectedPoi,
                feature = slots.cards.feature.value,
                isMetric = inputs.isMetric,
                hikeController = inputs.hikeController,
                hikeAvailable = inputs.checkpointsAvailable,
                poiStack = selectedPoi?.let(poiStacks::stackOf),
            ),
        actions = phoneMapPlaceCardActions(slots.cards, navigate, selectPoint),
    )
    val gpxTracks = inputs.gpxTracks
    val gpxTrack = slots.gpxTrack
    if (gpxTracks != null && gpxTrack != null) PhoneMapGpxTrackCardHost(gpxTracks, inputs, gpxTrack, slots.cards.ui)
    slots.checkpoint.id.value?.let { checkpointId ->
        val place =
            slots.checkpoint.currentPoi?.let { poi ->
                PhoneMapCheckpointPlace(poi.label, poi.type.labelResource()) {
                    slots.checkpoint.id.value = null
                    slots.cards.selectedPoi.value = poi
                }
            }
        PhoneMapCheckpointOverlay(
            state =
                PhoneMapCheckpointOverlayState(
                    checkpointId = checkpointId,
                    hike = inputs.hike,
                    camera = inputs.camera,
                    viewport = inputs.viewport(),
                    isMetric = inputs.isMetric,
                ),
            place = place,
            onDismiss = { slots.checkpoint.id.value = null },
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
        // The same routing and POI creation as an offline map feature's Navigate and Save.
        onNavigatePoi = navigate,
        onSavePoi = { poi ->
            slots.poiName.value = poi.label.orEmpty()
            selectPoint(PhoneMapCoordinate(poi.location.latitude, poi.location.longitude))
            slots.selectedPoi.value = null
        },
        onSelectPoi = { poi -> slots.selectedPoi.value = poi },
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
        val name = poi.label ?: stringResource(poi.type.labelResource())
        PhoneMapPoiDetailsCard(
            poi = poi,
            isMetric = state.isMetric,
            onDismiss = actions.onDismissPoi,
            actions =
                OfflineFeatureActions(
                    onNavigate = { actions.onNavigatePoi(PhoneMapNavigationTarget(name, poi.location)) },
                    onSavePoi = { actions.onSavePoi(poi) }.takeIf { poi.canSaveAsUserPoi },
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
                ),
            stack = state.poiStack?.position(poi, actions.onSelectPoi),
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

/** "1 of N" for [poi] when other POIs share its place; null for a lone POI, whose card has no arrows. */
internal fun PhoneMapPoiStack.position(
    poi: PhoneMapPoi,
    onSelectPoi: (PhoneMapPoi) -> Unit,
): PhoneMapPoiStackPosition? {
    val index = pois.indexOfFirst { it.id == poi.id }
    return if (pois.size < 2 || index < 0) {
        null
    } else {
        PhoneMapPoiStackPosition(
            index = index,
            count = pois.size,
            onPrevious = { onSelectPoi(stepFrom(poi, -1)) },
            onNext = { onSelectPoi(stepFrom(poi, 1)) },
        )
    }
}
