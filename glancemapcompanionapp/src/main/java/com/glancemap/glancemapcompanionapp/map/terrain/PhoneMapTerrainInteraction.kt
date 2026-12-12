package com.glancemap.glancemapcompanionapp.map.terrain

import androidx.compose.runtime.MutableState
import com.glancemap.glancemapcompanionapp.map.camera.PhoneMapCameraState
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapLiveMetricsPosition
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapCameraSnapshot
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapUiState
import com.glancemap.glancemapcompanionapp.map.worldwind.PhoneWorldWindCallbacks
import com.glancemap.trailcore.geo.GeoPoint

internal data class PhoneMapTerrainInteractionDependencies(
    val currentMapCamera: () -> PhoneMapCameraSnapshot,
    val location: GeoPoint?,
    val onUserMapPan: () -> Unit,
    val poiCreationActive: () -> Boolean,
    val selectPoiPoint: (PhoneMapCoordinate) -> Unit,
)

internal class PhoneMapTerrainInteraction(
    private val terrain: PhoneMapTerrainPanelSlots,
    private val ui: MutableState<PhoneMapUiState>,
    private val camera: MutableState<PhoneMapCameraState>,
    private val position: MutableState<PhoneMapLiveMetricsPosition?>,
    private val dependencies: PhoneMapTerrainInteractionDependencies,
) {
    fun callbacks(): PhoneWorldWindCallbacks =
        PhoneWorldWindCallbacks(
            onCameraChanged = ::onCameraChanged,
            onUserPan = ::onUserPan,
            onUserRotation = { bearing ->
                ui.value = ui.value.copy(mapMode = ui.value.mapMode.detachAfterManualRotation(bearing))
            },
            onCommandHandled = { commandId -> ui.value = ui.value.consumeCommand(commandId) },
            onTerrainTap = { point -> if (dependencies.poiCreationActive()) dependencies.selectPoiPoint(point) },
            onPointerGround = ::onPointerGround,
        )

    fun onHidden() {
        terrain.preview.value = terrain.preview.value?.copy(camera = camera.value.camera, tiltDegrees = terrain.tilt[0])
    }

    private fun onCameraChanged(
        changed: PhoneMapCameraSnapshot,
        tilt: Double,
    ) {
        terrain.center[0] = GeoPoint(changed.latitude, changed.longitude)
        terrain.tilt[0] = tilt
        camera.value = PhoneMapCameraState(changed)
    }

    /** On a steep view a ridge can hide the camera's target, so the pointer reads the ground that is visible. */
    private fun onPointerGround(ground: PhoneMapCoordinate) {
        position.value =
            PhoneMapLiveMetricsPosition(
                target = ground,
                userScreenPoint = null,
                origin = dependencies.location?.let { PhoneMapCoordinate(it.latitude, it.longitude) },
            )
    }

    private fun onUserPan() {
        dependencies.onUserMapPan()
        ui.value =
            ui.value.copy(mapMode = ui.value.mapMode.detachFromLocation(dependencies.currentMapCamera().bearingDegrees))
    }
}
