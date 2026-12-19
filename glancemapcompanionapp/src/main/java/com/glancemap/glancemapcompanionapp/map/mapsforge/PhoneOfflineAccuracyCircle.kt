package com.glancemap.glancemapcompanionapp.map.mapsforge

import com.glancemap.glancemapcompanionapp.map.overlays.PHONE_ACCURACY_CIRCLE_FILL_ARGB
import com.glancemap.glancemapcompanionapp.map.overlays.PHONE_ACCURACY_CIRCLE_OUTLINE_ARGB
import com.glancemap.glancemapcompanionapp.map.overlays.PHONE_ACCURACY_CIRCLE_OUTLINE_WIDTH_DP
import com.glancemap.glancemapcompanionapp.map.overlays.phoneAccuracyCircleVisible
import com.glancemap.glancemapcompanionapp.map.overlays.phoneMapMetersPerPixel
import org.mapsforge.core.graphics.Canvas
import org.mapsforge.core.graphics.Style
import org.mapsforge.core.model.BoundingBox
import org.mapsforge.core.model.LatLong
import org.mapsforge.core.model.Point
import org.mapsforge.core.model.Rotation
import org.mapsforge.map.android.graphics.AndroidGraphicFactory
import org.mapsforge.map.layer.overlay.Circle
import org.mapsforge.map.model.MapViewPosition
import kotlin.math.log2

/**
 * The offline accuracy circle. It is skipped in any frame where it would not reach past the location marker, which
 * keeps a constant size on screen, so pinching and zooming hide or show it without a new fix.
 */
internal class PhoneOfflineAccuracyCircle(
    latLong: LatLong,
    radiusMeters: Float,
    density: Float,
    private val mapViewPosition: MapViewPosition,
) : Circle(
        latLong,
        radiusMeters,
        AndroidGraphicFactory.INSTANCE.createPaint().apply {
            setColor(PHONE_ACCURACY_CIRCLE_FILL_ARGB)
            setStyle(Style.FILL)
        },
        AndroidGraphicFactory.INSTANCE.createPaint().apply {
            setColor(PHONE_ACCURACY_CIRCLE_OUTLINE_ARGB)
            setStrokeWidth(PHONE_ACCURACY_CIRCLE_OUTLINE_WIDTH_DP * density)
            setStyle(Style.STROKE)
        },
    ) {
    /** The location marker's radius on screen; updated when the marker style changes. */
    @Volatile var markerRadiusPx: Float = 0f

    override fun draw(
        boundingBox: BoundingBox,
        zoomLevel: Byte,
        canvas: Canvas,
        topLeftPoint: Point,
        rotation: Rotation,
    ) {
        val position = this.position ?: return
        val tileSize = displayModel?.tileSize ?: return
        // The map's scale factor is 2^zoom, fractional while pinching, so this is the zoom shown on screen.
        val metersPerPixel =
            phoneMapMetersPerPixel(position.latitude, log2(mapViewPosition.scaleFactor), tileSize.toDouble())
        if (phoneAccuracyCircleVisible(radius, metersPerPixel, markerRadiusPx)) {
            super.draw(boundingBox, zoomLevel, canvas, topLeftPoint, rotation)
        }
    }
}
