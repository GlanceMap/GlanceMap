package com.glancemap.glancemapcompanionapp.map.worldwind

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.glancemap.glancemapcompanionapp.map.location.PhoneMapLocation
import com.glancemap.glancemapcompanionapp.map.overlays.PHONE_ACCURACY_CIRCLE_FILL_ARGB
import com.glancemap.glancemapcompanionapp.map.overlays.PHONE_ACCURACY_CIRCLE_OUTLINE_ARGB
import com.glancemap.glancemapcompanionapp.map.overlays.PHONE_ACCURACY_CIRCLE_OUTLINE_WIDTH_DP
import com.glancemap.glancemapcompanionapp.map.overlays.phoneAccuracyCircleRadiusMeters
import com.glancemap.glancemapcompanionapp.map.overlays.phoneAccuracyCircleVisible
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapSettings
import earth.worldwind.WorldWind
import earth.worldwind.geom.AltitudeMode
import earth.worldwind.geom.Position
import earth.worldwind.geom.Vec3
import earth.worldwind.layer.RenderableLayer
import earth.worldwind.render.Color
import earth.worldwind.render.RenderContext
import earth.worldwind.shape.Ellipse
import earth.worldwind.shape.ShapeAttributes

/** Where the 3D view draws the accuracy circle; null draws nothing. */
internal data class PhoneWorldWindAccuracyCircle(
    val latitude: Double,
    val longitude: Double,
    val radiusMeters: Float,
)

/** The circle follows the location marker: the setting is on and the shown fix has an accuracy. */
internal fun phoneWorldWindAccuracyCircle(
    fix: PhoneMapLocation?,
    mapSettings: PhoneMapSettings,
): PhoneWorldWindAccuracyCircle? {
    val radius = phoneAccuracyCircleRadiusMeters(fix?.accuracyMeters)
    if (!mapSettings.gpsAccuracyCircleEnabled || fix == null || radius == null) return null
    return PhoneWorldWindAccuracyCircle(fix.latitude, fix.longitude, radius)
}

/**
 * The accuracy circle draped on the relief under the location marker, in the 2D maps' blue. The shape is rebuilt
 * only when the fix or the setting changes; each frame only checks that it reaches past the marker.
 */
internal class PhoneWorldWindAccuracyCircleLayer(
    context: Context,
) : RenderableLayer("GPS accuracy") {
    private val attributes =
        ShapeAttributes().apply {
            interiorColor = Color().set(PHONE_ACCURACY_CIRCLE_FILL_ARGB)
            outlineColor = Color().set(PHONE_ACCURACY_CIRCLE_OUTLINE_ARGB)
            outlineWidth = PHONE_ACCURACY_CIRCLE_OUTLINE_WIDTH_DP * context.resources.displayMetrics.density
        }
    private val centerPoint = Vec3()

    // Set on the main thread and read by the GL thread's frame.
    @Volatile private var circle: PhoneWorldWindAccuracyCircle? = null

    @Volatile private var center: Position? = null

    init {
        isPickEnabled = false
    }

    fun update(next: PhoneWorldWindAccuracyCircle?) {
        if (next == circle) return
        circle = next
        clearRenderables()
        center = null
        next ?: return
        val position = Position.fromDegrees(next.latitude, next.longitude, 0.0).also { center = it }
        addRenderable(
            Ellipse(
                position,
                next.radiusMeters.toDouble(),
                next.radiusMeters.toDouble(),
                attributes,
            ).apply {
                altitudeMode = AltitudeMode.CLAMP_TO_GROUND
                isFollowTerrain = true
            },
        )
    }

    override fun doRender(rc: RenderContext) {
        val shown = circle ?: return
        val position = center ?: return
        rc.geographicToCartesian(position, AltitudeMode.CLAMP_TO_GROUND, centerPoint)
        val metersPerPixel = rc.pixelSizeAtDistance(rc.cameraPoint.distanceTo(centerPoint))
        if (phoneAccuracyCircleVisible(shown.radiusMeters, metersPerPixel, PHONE_WORLDWIND_MARKER_RADIUS_PX)) {
            super.doRender(rc)
        }
    }
}

@Composable
internal fun PhoneWorldWindAccuracyCircleEffect(
    window: PhoneWorldWindWindow?,
    live: PhoneWorldWindLiveState,
) {
    val context = LocalContext.current
    val layer = remember(window) { PhoneWorldWindAccuracyCircleLayer(context) }
    DisposableEffect(window, layer) {
        window?.engine?.layers?.addLayer(layer)
        onDispose { window?.engine?.layers?.removeLayer(layer) }
    }
    val circle = phoneWorldWindAccuracyCircle(live.fix, live.mapSettings)
    LaunchedEffect(window, layer, circle) {
        window ?: return@LaunchedEffect
        layer.update(circle)
        WorldWind.requestRedraw()
    }
}

/** Half the side of the 3D location marker, a 14 px square (`phoneWorldWindLocationMarker`). */
private const val PHONE_WORLDWIND_MARKER_RADIUS_PX = PHONE_WORLDWIND_LOCATION_MARKER_SIZE_PX / 2f
