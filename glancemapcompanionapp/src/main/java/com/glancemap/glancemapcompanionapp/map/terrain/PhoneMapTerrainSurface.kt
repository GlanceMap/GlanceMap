package com.glancemap.glancemapcompanionapp.map.terrain

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import com.glancemap.glancemapcompanionapp.map.location.LocalPhoneMapPickedStart
import com.glancemap.glancemapcompanionapp.map.location.PhoneMapPickedStartState
import com.glancemap.glancemapcompanionapp.map.magnifier.phoneMapMagnifierBubble
import com.glancemap.glancemapcompanionapp.map.magnifier.phoneMapMagnifierGesture
import com.glancemap.glancemapcompanionapp.map.magnifier.rememberMapMagnifier
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapCameraSnapshot
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapViewport
import com.glancemap.glancemapcompanionapp.map.worldwind.PhoneWorldWindCallbacks
import com.glancemap.glancemapcompanionapp.map.worldwind.PhoneWorldWindLiveState
import com.glancemap.glancemapcompanionapp.map.worldwind.PhoneWorldWindPreview
import com.glancemap.glancemapcompanionapp.map.worldwind.PhoneWorldWindSurface
import com.glancemap.glancemapcompanionapp.map.worldwind.PhoneWorldWindTiltControl
import com.glancemap.glancemapcompanionapp.map.worldwind.phoneWorldWindPoiViewport
import kotlinx.coroutines.delay

private const val TERRAIN_POI_VIEWPORT_DELAY_MS = 300L

internal data class PhoneMapTerrainSurfaceState(
    val preview: PhoneWorldWindPreview,
    val onlineElevation: PhoneOnlineElevationRepository,
    val tiltControl: PhoneWorldWindTiltControl,
    /** A start picked on the map: live distance, its chips and its 3D line start there instead of GPS. */
    val pickedStart: PhoneMapPickedStartState?,
    val live: PhoneWorldWindLiveState,
    val callbacks: PhoneWorldWindCallbacks,
    val camera: () -> PhoneMapCameraSnapshot,
    val poisVisible: Boolean,
)

internal data class PhoneMapTerrainSurfaceActions(
    val onHidden: () -> Unit,
    val currentCamera: () -> PhoneMapCameraSnapshot,
    val poisVisible: () -> Boolean,
    val onPoiViewportChanged: (PhoneMapViewport) -> Unit,
)

@Composable
internal fun PhoneMapTerrainSurface(
    state: PhoneMapTerrainSurfaceState,
    actions: PhoneMapTerrainSurfaceActions,
    content: @Composable BoxScope.() -> Unit,
) {
    CompositionLocalProvider(LocalPhoneMapPickedStart provides state.pickedStart) {
        PhoneMapTerrainSurfaceContent(state, actions, content)
    }
}

@Composable
private fun PhoneMapTerrainSurfaceContent(
    state: PhoneMapTerrainSurfaceState,
    actions: PhoneMapTerrainSurfaceActions,
    content: @Composable BoxScope.() -> Unit,
) {
    val magnifier = rememberMapMagnifier(state.live.mapSettings, state.live.measure)
    Box(Modifier.fillMaxSize().phoneMapMagnifierBubble(magnifier)) {
        DisposableEffect(Unit) {
            onDispose { actions.onHidden() }
        }
        Box(Modifier.fillMaxSize().phoneMapMagnifierGesture(magnifier)) {
            PhoneWorldWindSurface(
                preview = state.preview,
                onlineElevation = state.onlineElevation,
                tiltControl = state.tiltControl,
                live = state.live,
                callbacks = state.callbacks,
            )
        }
        PhoneMapTerrainViewportEffect(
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
internal fun PhoneMapTerrainViewportEffect(
    camera: () -> PhoneMapCameraSnapshot,
    visible: Boolean,
    currentCamera: () -> PhoneMapCameraSnapshot,
    poisVisible: () -> Boolean,
    onViewportChanged: (PhoneMapViewport) -> Unit,
) {
    LaunchedEffect(camera(), visible) {
        if (poisVisible()) {
            delay(TERRAIN_POI_VIEWPORT_DELAY_MS)
            onViewportChanged(phoneWorldWindPoiViewport(currentCamera()))
        }
    }
}
