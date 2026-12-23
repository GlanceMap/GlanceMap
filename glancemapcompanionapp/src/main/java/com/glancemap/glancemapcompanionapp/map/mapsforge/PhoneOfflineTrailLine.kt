package com.glancemap.glancemapcompanionapp.map.mapsforge

import com.glancemap.glancemapcompanionapp.map.gpx.PHONE_MAP_TRAIL_DASHES
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxOverlay
import org.mapsforge.core.graphics.Canvas
import org.mapsforge.core.graphics.Paint
import org.mapsforge.core.model.BoundingBox
import org.mapsforge.core.model.Point
import org.mapsforge.core.model.Rotation
import org.mapsforge.map.android.graphics.AndroidGraphicFactory
import org.mapsforge.map.layer.Layer
import org.mapsforge.map.layer.Layers
import org.mapsforge.map.layer.overlay.Polyline
import org.mapsforge.map.model.MapViewPosition

/**
 * A line of Find trails. Mapsforge stretches its drawing up to 2x between two zoom levels, which would make these thin
 * lines and their casings twice as wide, so the width is scaled back as for [PhoneOfflineScreenMarker].
 */
internal class PhoneOfflineTrailLine(
    paint: Paint,
    private val mapViewPosition: MapViewPosition,
) : Polyline(paint, AndroidGraphicFactory.INSTANCE) {
    private var widthPx = 0f
    private var dashed = false

    @Synchronized
    fun setLook(
        paint: Paint,
        widthPx: Float,
        dashed: Boolean,
    ) {
        this.widthPx = widthPx
        this.dashed = dashed
        setPaintStroke(paint)
    }

    @Synchronized
    override fun draw(
        boundingBox: BoundingBox,
        zoomLevel: Byte,
        canvas: Canvas,
        topLeftPoint: Point,
        rotation: Rotation,
    ) {
        val width = widthPx * phoneOfflineMarkerBitmapScale(zoomLevel, mapViewPosition.scaleFactor)
        paintStroke.setStrokeWidth(width)
        if (dashed) paintStroke.setDashPathEffect(PHONE_MAP_TRAIL_DASHES.map { it * width }.toFloatArray())
        super.draw(boundingBox, zoomLevel, canvas, topLeftPoint, rotation)
    }
}

internal fun PhoneMapGpxOverlay.newOfflineLine(
    paint: Paint,
    position: MapViewPosition,
): Polyline {
    val isTrail = trailLook != null
    return if (isTrail) PhoneOfflineTrailLine(paint, position) else Polyline(paint, AndroidGraphicFactory.INSTANCE)
}

internal fun PhoneMapGpxOverlay.styleOfflineLine(
    line: Polyline,
    paint: Paint,
    density: Float,
) {
    // The lines of Find trails always bring their own settings.
    if (line is PhoneOfflineTrailLine && settings != null) {
        line.setLook(paint, settings.trackWidth * density, trailLook?.dashed == true)
    } else {
        line.setPaintStroke(paint)
    }
}

/**
 * Puts the lines of Find trails in the order of [overlays], as on the online map: casings under the lines, and the
 * trails that matter over the faded ones. New lines always enter at the bottom, so the order has to be made afterwards.
 */
internal fun orderPhoneOfflineTrailLines(
    layers: Layers,
    overlays: List<PhoneMapGpxOverlay>,
    linesById: Map<String, List<Layer>>,
) {
    val wanted = overlays.filter { it.trailLook != null }.flatMap { linesById[it.id].orEmpty() }
    val places = wanted.map(layers::indexOf)
    if (places.isInOrder()) return
    wanted.forEach(layers::remove)
    wanted.forEachIndexed { index, line -> layers.add(places.min() + index, line) }
}

/** Lines may have others between them, such as a saved track, as long as each lies over the one before it. */
internal fun List<Int>.isInOrder(): Boolean = zipWithNext().all { (below, above) -> below < above }
