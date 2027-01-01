package com.glancemap.glancemapcompanionapp.map.camera

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.IntSize
import com.glancemap.glancemapcompanionapp.map.controls.PhoneMapFollowMode
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapCameraSnapshot
import com.glancemap.glancemapcompanionapp.map.search.isValidSearchPoint
import com.glancemap.glancemapcompanionapp.map.tools.MapToolPanelMode
import com.glancemap.glancemapcompanionapp.map.tools.MapToolPanelState
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapUiState
import com.glancemap.glancemapcompanionapp.map.tools.mapToolsUseHalfScreen
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private const val EARTH_RADIUS_METERS = 6_371_008.8

/**
 * Keeps a browsed map where it is when a full panel beside it, in a wide window, changes the size of the renderer.
 * A docked portrait panel leaves the renderer at its size, so there each renderer keeps its own map in place: a
 * camera command would arrive a frame or two after the panel, and the map would shake while the panel is dragged.
 */
@Composable
internal fun PhoneMapPanelViewportEffect(
    viewport: IntSize,
    ui: MutableState<PhoneMapUiState>,
    camera: () -> PhoneMapCameraSnapshot,
    in3d: Boolean,
) {
    // The map size and tool panel layout the camera was last kept for.
    var kept by remember { mutableStateOf<Pair<IntSize, PhoneMapPanelLayoutKey?>>(IntSize.Zero to null) }
    val rendererResizes = mapToolsUseHalfScreen() || !PHONE_MAP_FULL_HEIGHT_RENDERER_ENABLED
    val panelLayoutKey = ui.value.toolPanel.layoutKey()
    LaunchedEffect(viewport) {
        val (oldSize, oldPanelLayout) = kept
        kept = viewport to panelLayoutKey
        val panelResized = oldPanelLayout != null && oldPanelLayout != panelLayoutKey
        val browsing = ui.value.mapMode.follow == PhoneMapFollowMode.FREE && !in3d
        if (!panelResized || !browsing || !rendererResizes) return@LaunchedEffect
        phoneMapCenterKeepingVisibleMap(camera(), oldSize.width, oldSize.height, viewport.width, viewport.height)
            ?.let { center -> ui.value = ui.value.requestPanelViewportCenter(center) }
    }
}

/**
 * A tool panel resizes the map from its top-left corner while the renderer keeps the camera center,
 * so the visible map would slide by half the size change. Returns the center that keeps the map in
 * place, or null when nothing moved or the camera has no ground scale.
 */
internal fun phoneMapCenterKeepingVisibleMap(
    camera: PhoneMapCameraSnapshot,
    oldWidthPx: Int,
    oldHeightPx: Int,
    newWidthPx: Int,
    newHeightPx: Int,
): PhoneMapCoordinate? {
    val metersPerPixel = camera.groundResolutionMetersPerPixel?.takeIf { it > 0.0 }
    val sizesKnown = listOf(oldWidthPx, oldHeightPx, newWidthPx, newHeightPx).all { it > 0 }
    // Screen offset from the old center to the new one; y grows downward.
    val rightPx = (newWidthPx - oldWidthPx) / 2.0
    val upPx = -(newHeightPx - oldHeightPx) / 2.0
    val moved = rightPx != 0.0 || upPx != 0.0
    return metersPerPixel?.takeIf { sizesKnown && moved }?.let { scale ->
        phoneMapCoordinateMovedOnScreen(
            PhoneMapCoordinate(camera.latitude, camera.longitude),
            camera.bearingDegrees,
            scale,
            rightPx,
            upPx,
        )
    }
}

/**
 * Camera centre that shows [target] at [targetYPx] when the renderer keeps its camera centre at [centerYPx]
 * (a lower location-marker anchor or a docked panel moves that centre). Same zoom and bearing; y grows downward.
 */
internal fun phoneMapCenterShowingTargetAt(
    target: PhoneMapCoordinate,
    bearingDegrees: Float,
    metersPerPixel: Double,
    centerYPx: Double,
    targetYPx: Double,
): PhoneMapCoordinate {
    val offsetPx = centerYPx - targetYPx
    if (offsetPx == 0.0 || !metersPerPixel.isFinite() || metersPerPixel <= 0.0) return target
    // The target sits offsetPx above the centre, so the centre is that far below the target.
    return phoneMapCoordinateMovedOnScreen(
        target,
        bearingDegrees,
        metersPerPixel,
        rightPx = 0.0,
        upPx = -offsetPx,
    ) ?: target
}

/** The coordinate [rightPx]/[upPx] screen pixels away; the map bearing is the azimuth of screen-up. */
private fun phoneMapCoordinateMovedOnScreen(
    origin: PhoneMapCoordinate,
    bearingDegrees: Float,
    metersPerPixel: Double,
    rightPx: Double,
    upPx: Double,
): PhoneMapCoordinate? {
    val bearing = bearingDegrees * PI / 180.0
    val northMeters = (upPx * cos(bearing) - rightPx * sin(bearing)) * metersPerPixel
    val eastMeters = (upPx * sin(bearing) + rightPx * cos(bearing)) * metersPerPixel
    val latitude = origin.latitude + northMeters / EARTH_RADIUS_METERS * 180.0 / PI
    val longitude =
        origin.longitude + eastMeters / (EARTH_RADIUS_METERS * cos(origin.latitude * PI / 180.0)) * 180.0 / PI
    return PhoneMapCoordinate(latitude, longitude).takeIf(PhoneMapCoordinate::isValidSearchPoint)
}

/** The parts of the tool panel that change the map size; a resize without a panel change is a rotation. */
internal data class PhoneMapPanelLayoutKey(
    val open: Boolean,
    val mode: MapToolPanelMode,
    val splitFraction: Float,
)

internal fun MapToolPanelState.layoutKey(): PhoneMapPanelLayoutKey =
    PhoneMapPanelLayoutKey(
        activeTool != null && mode != MapToolPanelMode.CLOSED,
        mode,
        splitFraction,
    )
