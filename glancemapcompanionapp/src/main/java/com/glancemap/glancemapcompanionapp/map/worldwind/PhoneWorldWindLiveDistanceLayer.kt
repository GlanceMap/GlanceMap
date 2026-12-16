package com.glancemap.glancemapcompanionapp.map.worldwind

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import com.glancemap.glancemapcompanionapp.map.location.LocalPhoneMapPickedStart
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.glancemapcompanionapp.map.settings.PhoneFullscreenControl
import com.glancemap.glancemapcompanionapp.map.tools.LocalMapFullscreenActive
import earth.worldwind.WorldWind
import earth.worldwind.geom.AltitudeMode
import earth.worldwind.geom.Position
import earth.worldwind.layer.RenderableLayer
import earth.worldwind.render.Color
import earth.worldwind.render.image.ImageSource
import earth.worldwind.shape.Path
import earth.worldwind.shape.ShapeAttributes

/**
 * The live distance guide in 3D: the 2D map's violet dotted line from your location to the pointer, laid over the
 * relief like the measure line. A part behind a ridge shows fainter and thinner in front of it, so the line does
 * not vanish into a mountain.
 */
internal class PhoneWorldWindLiveDistanceLayer(
    context: Context,
) {
    val layer = RenderableLayer("Live distance")
    private val density = context.resources.displayMetrics.density
    private val dots = ImageSource.fromLineStipple(LINE_STIPPLE_FACTOR, LINE_STIPPLE_PATTERN)
    private val line =
        ShapeAttributes().apply {
            outlineColor = Color().set(LIVE_DISTANCE_COLOR).apply { alpha = LINE_ALPHA }
            outlineWidth = LINE_WIDTH_DP * density
            outlineImageSource = dots
            isDrawInterior = false
        }
    private val hiddenLine =
        ShapeAttributes().apply {
            outlineColor = Color().set(LIVE_DISTANCE_COLOR).apply { alpha = HIDDEN_LINE_ALPHA }
            outlineWidth = LINE_WIDTH_DP * density * HIDDEN_LINE_WIDTH_SCALE
            outlineImageSource = dots
            isDrawInterior = false
            isDepthTest = false
        }

    fun update(ends: Pair<PhoneMapCoordinate, PhoneMapCoordinate>?) {
        layer.clearRenderables()
        if (ends == null) return
        // The faint line goes first, so the visible parts of the solid one cover it.
        listOf(hiddenLine, line).forEach { attributes ->
            layer.addRenderable(
                Path(
                    ends.toList().map { Position.fromDegrees(it.latitude, it.longitude, LINE_HEIGHT_METERS) },
                    attributes,
                ).apply {
                    altitudeMode = AltitudeMode.RELATIVE_TO_GROUND
                    isFollowTerrain = true
                },
            )
        }
    }
}

/**
 * Shows the guide while live distance is on and the map has moved away from your location, as on the 2D map, and
 * hides it with the live metrics in full screen when those are hidden there.
 */
@Composable
internal fun PhoneWorldWindLiveDistanceEffect(
    window: PhoneWorldWindWindow?,
    live: PhoneWorldWindLiveState,
    pointerGround: PhoneMapCoordinate?,
) {
    val fullscreen = LocalMapFullscreenActive.current
    val shown =
        live.mapSettings.liveDistanceEnabled &&
            live.mode.isDetachedFromLocation &&
            live.mapSettings.showsInFullscreen(PhoneFullscreenControl.METRICS, fullscreen)
    // A start picked on the map replaces GPS here too, as for the live-distance chips.
    val origin =
        LocalPhoneMapPickedStart.current?.point
            ?: live.location?.let { PhoneMapCoordinate(it.latitude, it.longitude) }
    val ends = if (shown && origin != null && pointerGround != null) origin to pointerGround else null
    DisposableEffect(window) {
        window?.engine?.layers?.addLayer(window.liveDistanceLayer.layer)
        onDispose { window?.engine?.layers?.removeLayer(window.liveDistanceLayer.layer) }
    }
    LaunchedEffect(window, ends) {
        val view = window ?: return@LaunchedEffect
        view.liveDistanceLayer.update(ends)
        WorldWind.requestRedraw()
    }
}

/** The 2D guide's violet (`PhoneMapLiveDistanceGuide`). */
private const val LIVE_DISTANCE_COLOR = 0xFF8B5CF6.toInt()
private const val LINE_ALPHA = 0.9f
private const val LINE_WIDTH_DP = 3f
private const val LINE_HEIGHT_METERS = 3.0
private const val HIDDEN_LINE_ALPHA = 0.45f
private const val HIDDEN_LINE_WIDTH_SCALE = 0.6f

/** Each stipple bit spans this many line widths' worth of texture; with the pattern below, dots and gaps. */
private const val LINE_STIPPLE_FACTOR = 4
private const val LINE_STIPPLE_PATTERN: Short = 0xF0F0.toShort()
