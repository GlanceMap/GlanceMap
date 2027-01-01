package com.glancemap.glancemapcompanionapp.map.terrain

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import com.glancemap.glancemapcompanionapp.map.layers.PhoneOverlayCoverage
import com.glancemap.glancemapcompanionapp.map.layers.rememberShownPhoneOverlaySources
import com.glancemap.glancemapcompanionapp.map.location.LocalPhoneMapPickedStart
import com.glancemap.glancemapcompanionapp.map.location.PhoneMapPickedStartState
import com.glancemap.glancemapcompanionapp.map.magnifier.phoneMapMagnifierBubble
import com.glancemap.glancemapcompanionapp.map.magnifier.phoneMapMagnifierGesture
import com.glancemap.glancemapcompanionapp.map.magnifier.rememberMapMagnifier
import com.glancemap.glancemapcompanionapp.map.maplibre.rememberShownPhoneNameLayers
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapCameraSnapshot
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapViewport
import com.glancemap.glancemapcompanionapp.map.tools.rememberHeldWhileMapCovered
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
    /** False while another tab covers the map: the view then stays loaded, but paused and without its overlays. */
    val visible: Boolean,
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

/**
 * The 3D view to keep: the current one, or while another tab covers the map the one shown last, so that 3D is still
 * loaded on return. A map or elevation changed meanwhile is loaded on return. Null once 3D is closed.
 */
internal class PhoneShownTerrainPreview {
    private var shown: PhoneWorldWindPreview? = null

    fun next(
        current: PhoneWorldWindPreview?,
        visible: Boolean,
    ): PhoneWorldWindPreview? {
        if (visible || current == null) shown = current
        return shown
    }
}

@Composable
internal fun rememberShownTerrainPreview(
    current: PhoneWorldWindPreview?,
    visible: Boolean,
): PhoneWorldWindPreview? = remember { PhoneShownTerrainPreview() }.next(current, visible)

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
    // What moves or changes the view is held as well, so a view nobody sees does no work until it is back.
    val live =
        rememberHeldWhileMapCovered(
            covered = !state.visible,
            state.live.copy(
                tileOverlays = rememberShownPhoneOverlaySources(),
                // Offline maps draw their own names, as in 2D.
                names = rememberShownPhoneNameLayers().takeIf { state.preview.onlineProvider != null }.orEmpty(),
            ),
        )
    val magnifier = rememberMapMagnifier(live.mapSettings, live.measure)
    Box(Modifier.fillMaxSize().phoneMapMagnifierBubble(magnifier)) {
        DisposableEffect(Unit) {
            onDispose { actions.onHidden() }
        }
        Box(Modifier.fillMaxSize().phoneMapMagnifierGesture(magnifier)) {
            PhoneWorldWindSurface(
                preview = state.preview,
                onlineElevation = state.onlineElevation,
                tiltControl = state.tiltControl,
                live = if (state.visible) live else live.copy(playback = null),
                callbacks = state.callbacks,
            )
        }
        if (state.visible) {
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
}

/**
 * Reports the area around the camera once it settles: always to the tile overlays, whose national services depend on
 * the countries in view, and to the POI reader while POIs are shown.
 */
@Composable
internal fun PhoneMapTerrainViewportEffect(
    camera: () -> PhoneMapCameraSnapshot,
    visible: Boolean,
    currentCamera: () -> PhoneMapCameraSnapshot,
    poisVisible: () -> Boolean,
    onViewportChanged: (PhoneMapViewport) -> Unit,
) {
    LaunchedEffect(camera(), visible) {
        delay(TERRAIN_POI_VIEWPORT_DELAY_MS)
        val viewport = phoneWorldWindPoiViewport(currentCamera())
        PhoneOverlayCoverage.updateView(viewport)
        if (poisVisible()) onViewportChanged(viewport)
    }
}
