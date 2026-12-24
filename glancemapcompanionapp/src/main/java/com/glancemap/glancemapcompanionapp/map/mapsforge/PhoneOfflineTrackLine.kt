package com.glancemap.glancemapcompanionapp.map.mapsforge

import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.map.TrackLineArea
import com.glancemap.trailcore.map.TrackLinePen
import com.glancemap.trailcore.map.TrackLineShape
import com.glancemap.trailcore.map.TrackLineView
import org.mapsforge.core.graphics.Canvas
import org.mapsforge.core.graphics.Paint
import org.mapsforge.core.graphics.Path
import org.mapsforge.core.model.BoundingBox
import org.mapsforge.core.model.Point
import org.mapsforge.core.model.Rotation
import org.mapsforge.core.util.MercatorProjection
import org.mapsforge.map.android.graphics.AndroidGraphicFactory
import org.mapsforge.map.layer.Layer

/**
 * A GPX line. Unlike the Mapsforge polyline it draws only the stretches in view, and a live recording replaces
 * just its tail. The stretches share one path, so a translucent line has no darker joints.
 */
internal open class PhoneOfflineTrackLine(
    @get:Synchronized @set:Synchronized var paintStroke: Paint,
) : Layer() {
    private val shape = TrackLineShape()
    private var points: List<GeoPoint> = emptyList()

    /** Dashes are measured from the start of the line, so it has to be drawn from there. */
    protected open val drawnWhole: Boolean get() = false

    /** Shows [points], which must not change afterwards. Those before [firstChanged] are the ones already shown. */
    fun setPoints(
        points: List<GeoPoint>,
        firstChanged: Int = 0,
    ) {
        if (this.points === points) return
        this.points = points
        shape.setPoints(points, firstChanged)
    }

    @Synchronized
    override fun draw(
        boundingBox: BoundingBox,
        zoomLevel: Byte,
        canvas: Canvas,
        topLeftPoint: Point,
        rotation: Rotation,
    ) {
        val path = AndroidGraphicFactory.INSTANCE.createPath()
        val mapSize = MercatorProjection.getMapSize(zoomLevel, displayModel.tileSize)
        val view = boundingBox.trackLineView(mapSize, topLeftPoint, marginPx = paintStroke.strokeWidth.toDouble())
        if (shape.trace(view, PathPen(path), drawnWhole)) canvas.drawPath(path, paintStroke)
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
