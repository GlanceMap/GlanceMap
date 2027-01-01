package com.glancemap.glancemapwearos.presentation.features.maps

import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.map.TrackLineArea
import com.glancemap.trailcore.map.TrackLinePen
import com.glancemap.trailcore.map.TrackLineShape
import com.glancemap.trailcore.map.TrackLineView
import org.mapsforge.core.graphics.Canvas
import org.mapsforge.core.graphics.GraphicFactory
import org.mapsforge.core.graphics.Paint
import org.mapsforge.core.graphics.Path
import org.mapsforge.core.model.BoundingBox
import org.mapsforge.core.model.Point
import org.mapsforge.core.model.Rotation
import org.mapsforge.core.util.MercatorProjection
import org.mapsforge.map.android.graphics.AndroidGraphicFactory
import org.mapsforge.map.layer.Layer
import org.mapsforge.map.layer.Layers

/**
 * The segments of one track. Unlike the Mapsforge polyline it draws only the stretches in view, and a live
 * recording replaces just its tail.
 */
internal class TrackLineLayer(
    private val paint: Paint,
    private val graphicFactory: GraphicFactory = AndroidGraphicFactory.INSTANCE,
) : Layer() {
    private var shapes = emptyList<TrackLineShape>()

    var segments: List<List<GeoPoint>> = emptyList()
        private set

    /** Shows [segments]. Their first [unchangedPoints] points together are the ones already shown. */
    @Synchronized
    fun setSegments(
        segments: List<List<GeoPoint>>,
        unchangedPoints: Int = 0,
    ) {
        this.segments = segments
        var pointsBefore = 0
        shapes =
            segments.mapIndexed { index, points ->
                val shape = shapes.getOrNull(index) ?: TrackLineShape()
                shape.setPoints(points, firstChanged = unchangedPoints - pointsBefore)
                pointsBefore += points.size
                shape
            }
    }

    /** Shows [segments] on the map, or nothing when there are none. Returns whether that changed the map. */
    fun sync(
        layers: Layers,
        segments: List<List<GeoPoint>>,
    ): Boolean {
        val differs = segments != this.segments
        if (differs) setSegments(segments)
        val isShown = layers.contains(this)
        return when {
            segments.isEmpty() -> layers.remove(this)
            isShown -> differs
            else -> {
                layers.add(this)
                true
            }
        }
    }

    @Synchronized
    override fun draw(
        boundingBox: BoundingBox,
        zoomLevel: Byte,
        canvas: Canvas,
        topLeft: Point,
        mapViewRotation: Rotation,
    ) {
        if (!isVisible || shapes.isEmpty()) return
        val mapSize = MercatorProjection.getMapSize(zoomLevel, displayModel.tileSize)
        val view = boundingBox.trackLineView(mapSize, topLeft, marginPx = paint.strokeWidth.toDouble())
        shapes.forEach { shape ->
            val path = graphicFactory.createPath()
            if (shape.trace(view, PathPen(path))) canvas.drawPath(path, paint)
        }
    }

    private class PathPen(
        private val path: Path,
    ) : TrackLinePen {
        override fun moveTo(
            x: Float,
            y: Float,
        ) = path.moveTo(x, y)

        override fun lineTo(
            x: Float,
            y: Float,
        ) = path.lineTo(x, y)
    }
}

/** [marginPx] keeps the edge of a wide line whose middle is just out of view. */
private fun BoundingBox.trackLineView(
    mapSize: Long,
    topLeft: Point,
    marginPx: Double,
): TrackLineView =
    TrackLineView(
        mapSize = mapSize.toDouble(),
        originX = topLeft.x,
        originY = topLeft.y,
        area =
            TrackLineArea(
                left = MercatorProjection.longitudeToPixelX(minLongitude, mapSize) - marginPx,
                top = MercatorProjection.latitudeToPixelY(maxLatitude, mapSize) - marginPx,
                right = MercatorProjection.longitudeToPixelX(maxLongitude, mapSize) + marginPx,
                bottom = MercatorProjection.latitudeToPixelY(minLatitude, mapSize) + marginPx,
            ),
    )
