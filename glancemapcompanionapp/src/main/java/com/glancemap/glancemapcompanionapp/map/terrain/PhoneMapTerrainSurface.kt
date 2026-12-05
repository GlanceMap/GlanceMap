package com.glancemap.glancemapcompanionapp.map.terrain

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapCameraSnapshot
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapViewport
import com.glancemap.glancemapcompanionapp.map.worldwind.PhoneWorldWindCallbacks
import com.glancemap.glancemapcompanionapp.map.worldwind.PhoneWorldWindLiveState
import com.glancemap.glancemapcompanionapp.map.worldwind.PhoneWorldWindPreview
import com.glancemap.glancemapcompanionapp.map.worldwind.PhoneWorldWindTiltControl
import com.glancemap.glancemapcompanionapp.map.worldwind.phoneWorldWindPoiViewport
import com.glancemap.glancemapcompanionapp.map.worldwind.phoneWorldWindSurface
import kotlinx.coroutines.delay

private const val TERRAIN_POI_VIEWPORT_DELAY_MS = 300L

internal data class PhoneMapTerrainSurfaceState(
    val preview: PhoneWorldWindPreview,
    val onlineElevation: PhoneOnlineElevationRepository,
    val tiltControl: PhoneWorldWindTiltControl,
    val live: PhoneWorldWindLiveState,
    val callbacks: PhoneWorldWindCallbacks,
    val camera: PhoneMapCameraSnapshot,
    val poisVisible: Boolean,
)

internal data class PhoneMapTerrainSurfaceActions(
    val onHidden: () -> Unit,
    val currentCamera: () -> PhoneMapCameraSnapshot,
    val poisVisible: () -> Boolean,
    val onPoiViewportChanged: (PhoneMapViewport) -> Unit,
)

@Composable
internal fun phoneMapTerrainSurface(
    state: PhoneMapTerrainSurfaceState,
    actions: PhoneMapTerrainSurfaceActions,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(Modifier.fillMaxSize()) {
        DisposableEffect(Unit) {
            onDispose { actions.onHidden() }
        }
        phoneWorldWindSurface(
            preview = state.preview,
            onlineElevation = state.onlineElevation,
            tiltControl = state.tiltControl,
            live = state.live,
            callbacks = state.callbacks,
        )
        phoneMapTerrainViewportEffect(
            camera = state.camera,
            visible = state.poisVisible,
            currentCamera = actions.currentCamera,
            poisVisible = actions.poisVisible,
            onViewportChanged = actions.onPoiViewportChanged,
        )
        content()
    }
}

@Composable
internal fun phoneMapTerrainViewportEffect(
    camera: PhoneMapCameraSnapshot,
    visible: Boolean,
    currentCamera: () -> PhoneMapCameraSnapshot,
    poisVisible: () -> Boolean,
    onViewportChanged: (PhoneMapViewport) -> Unit,
) {
    LaunchedEffect(camera, visible) {
        if (poisVisible()) {
            delay(TERRAIN_POI_VIEWPORT_DELAY_MS)
            onViewportChanged(phoneWorldWindPoiViewport(currentCamera()))
        }
    }
}
