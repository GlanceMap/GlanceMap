package com.glancemap.glancemapcompanionapp.map

import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import com.glancemap.glancemapcompanionapp.discovery.PublishedTrail
import com.glancemap.glancemapcompanionapp.discovery.TrailDiscoveryContent
import com.glancemap.glancemapcompanionapp.discovery.TrailDiscoveryQuery
import com.glancemap.glancemapcompanionapp.discovery.TrailDiscoverySearchActions
import com.glancemap.glancemapcompanionapp.discovery.TrailDiscoveryViewModel
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapCameraSnapshot
import com.glancemap.glancemapcompanionapp.map.tools.MapTool
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapUiState
import com.glancemap.trailcore.geo.GeoPoint

internal data class PhoneMapDiscoveryPanelSlots(
    val ui: MutableState<PhoneMapUiState>,
    val open: MutableState<Boolean>,
    val pickingPoint: MutableState<Boolean>,
    val nearMePending: MutableState<Boolean>,
    val preview: MutableState<PublishedTrail?>,
    val hasFittedGpx: MutableState<Boolean>,
)

internal data class PhoneMapDiscoveryPanelDependencies(
    val currentCamera: () -> PhoneMapCameraSnapshot,
    val hasLocationPermission: () -> Boolean,
    val requestLocationPermission: () -> Unit,
    val currentPointer: () -> PhoneMapCoordinate,
    val selectPoint: (PhoneMapCoordinate) -> Unit,
    val searchPlace: () -> Unit,
)

@Composable
internal fun PhoneMapDiscoveryPanel(
    viewModel: TrailDiscoveryViewModel,
    camera: PhoneMapCameraSnapshot,
    slots: PhoneMapDiscoveryPanelSlots,
    dependencies: PhoneMapDiscoveryPanelDependencies,
) {
    val actions = PhoneMapDiscoveryPanelActions(slots, dependencies)
    TrailDiscoveryContent(
        viewModel = viewModel,
        query = TrailDiscoveryQuery(GeoPoint(camera.latitude, camera.longitude)),
        onSearchPlace = actions::openSearchPlace,
        onPreview = actions::preview,
        onLibrary = actions::openLibrary,
        mapActions = actions.mapActions(),
    )
}

internal class PhoneMapDiscoveryPanelActions(
    private val slots: PhoneMapDiscoveryPanelSlots,
    private val dependencies: PhoneMapDiscoveryPanelDependencies,
) {
    fun openSearchPlace() = dependencies.searchPlace()

    fun preview(trail: PublishedTrail?) {
        val hadPreview = slots.preview.value != null
        slots.preview.value = trail
        if (trail != null && trail.geometry.isNotEmpty()) {
            slots.hasFittedGpx.value = false
            slots.ui.value =
                slots.ui.value.copy(
                    mapMode =
                        slots.ui.value.mapMode
                            .detachFromLocation(dependencies.currentCamera().bearingDegrees),
                )
        } else if (hadPreview) {
            slots.hasFittedGpx.value = true
        }
    }

    fun openLibrary() {
        slots.open.value = false
        slots.ui.value = slots.ui.value.openToolPage(MapTool.LIBRARY, featureSettings = false)
    }

    fun mapActions(): TrailDiscoverySearchActions =
        TrailDiscoverySearchActions(
            onNearMe = ::nearMe,
            onChoosePoint = ::choosePoint,
            onUseMapCenter = { dependencies.selectPoint(dependencies.currentPointer()) },
            onCancelPoint = ::cancelPoint,
            onDismiss = ::cancelPoint,
            pickingPoint = slots.pickingPoint.value,
            waitingForLocation = slots.nearMePending.value,
        )

    private fun nearMe() {
        slots.pickingPoint.value = false
        slots.nearMePending.value = true
        if (!dependencies.hasLocationPermission()) dependencies.requestLocationPermission()
    }

    private fun choosePoint() {
        slots.nearMePending.value = false
        slots.pickingPoint.value = true
        slots.ui.value = slots.ui.value.collapseTool()
    }

    private fun cancelPoint() {
        slots.pickingPoint.value = false
        slots.nearMePending.value = false
    }
}
