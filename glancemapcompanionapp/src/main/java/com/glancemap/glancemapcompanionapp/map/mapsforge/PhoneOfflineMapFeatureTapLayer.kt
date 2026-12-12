package com.glancemap.glancemapcompanionapp.map.mapsforge

import org.mapsforge.core.model.BoundingBox
import org.mapsforge.core.model.LatLong
import org.mapsforge.core.model.Point
import org.mapsforge.core.model.Rotation
import org.mapsforge.core.util.MercatorProjection
import org.mapsforge.map.android.view.MapView
import org.mapsforge.map.layer.Layer

/** Finger tolerance for identifying drawn map features, matching common touch-target guidance. */
internal const val PHONE_OFFLINE_MAP_FEATURE_TAP_TOLERANCE_DP = 24f

/**
 * Invisible bottom layer that receives Mapsforge's confirmed single taps only when no layer above
 * it, such as a POI marker, consumed the tap. It never consumes the tap itself.
 */
internal class PhoneOfflineMapFeatureTapLayer(
    private val mapView: MapView,
    private val toleranceDp: Float,
    private val onFeatureTap: (LatLong, Double) -> Unit,
) : Layer() {
    override fun draw(
        boundingBox: BoundingBox,
        zoomLevel: Byte,
        canvas: org.mapsforge.core.graphics.Canvas,
        topLeftPoint: Point,
        rotation: Rotation,
    ) = Unit

    // Mapsforge passes layerXY = toPixels(getPosition()), which is null for a layer without a
    // position like this one, so the Java arguments must stay nullable here.
    override fun onTap(
        tapLatLong: LatLong?,
        layerXY: Point?,
        tapXY: Point?,
    ): Boolean {
        if (tapLatLong == null) return false
        runCatching {
            val metersPerPixel =
                MercatorProjection.calculateGroundResolutionWithScaleFactor(
                    tapLatLong.latitude,
                    mapView.model.mapViewPosition.scaleFactor,
                    mapView.model.displayModel.tileSize,
                )
            val tolerancePx = toleranceDp * mapView.resources.displayMetrics.density
            val toleranceMeters = metersPerPixel * tolerancePx
            if (toleranceMeters.isFinite() && toleranceMeters > 0.0) onFeatureTap(tapLatLong, toleranceMeters)
        }
        return false
    }
}
