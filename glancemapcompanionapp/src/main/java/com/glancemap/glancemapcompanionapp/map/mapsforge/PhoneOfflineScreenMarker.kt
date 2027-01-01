package com.glancemap.glancemapcompanionapp.map.mapsforge

import org.mapsforge.core.graphics.Bitmap
import org.mapsforge.core.graphics.Canvas
import org.mapsforge.core.model.BoundingBox
import org.mapsforge.core.model.LatLong
import org.mapsforge.core.model.Point
import org.mapsforge.core.model.Rotation
import org.mapsforge.core.util.MercatorProjection
import org.mapsforge.core.util.Parameters
import org.mapsforge.map.android.graphics.AndroidGraphicFactory
import org.mapsforge.map.layer.Layer
import org.mapsforge.map.model.MapViewPosition

/**
 * A marker that keeps a constant on-screen size and stays sharp: every point-selection marker, such
 * as the tapped-feature pin, route points and hike checkpoints. A plain Mapsforge marker is drawn
 * into the frame buffer, which is stretched up to 2x at fractional zoom, so it grew and blurred. Like the
 * location marker, this one is counter-scaled and, where the map view supports it, drawn on the
 * displayed frame. It stays upright when the map rotates. The bitmap's centre is the anchor.
 */
internal class PhoneOfflineScreenMarker(
    /** Playback moves its marker; every other one stays where it was added. */
    @Volatile var place: LatLong,
    internal val bitmap: Bitmap,
    private val mapViewPosition: MapViewPosition,
    private val displayFrameOwner: PhoneOfflineMapsforgeMapView?,
    /** Whether it is also drawn outside the last rendered picture; see [phoneOfflineScreenMarkerIsDrawn]. */
    private val outlivesFrame: Boolean = false,
) : Layer() {
    private val bitmapMatrix = AndroidGraphicFactory.INSTANCE.createMatrix()

    override fun onAdd() {
        super.onAdd()
        displayFrameOwner?.addScreenMarker(this)
    }

    override fun onRemove() {
        displayFrameOwner?.removeScreenMarker(this)
        super.onRemove()
    }

    override fun draw(
        boundingBox: BoundingBox,
        zoomLevel: Byte,
        canvas: Canvas,
        topLeftPoint: Point,
        rotation: Rotation,
    ) {
        if (displayFrameOwner == null || !Parameters.ROTATION_MATRIX) {
            drawDisplayFrame(boundingBox, zoomLevel, canvas, topLeftPoint, rotation)
        }
    }

    fun drawDisplayFrame(
        boundingBox: BoundingBox,
        zoomLevel: Byte,
        canvas: Canvas,
        topLeftPoint: Point,
        rotation: Rotation,
    ) {
        val position = place
        if (!phoneOfflineScreenMarkerIsDrawn(position, boundingBox, outlivesFrame)) return
        val mapSize = MercatorProjection.getMapSize(zoomLevel, displayModel.tileSize)
        val pivotX = (MercatorProjection.longitudeToPixelX(position.longitude, mapSize) - topLeftPoint.x).toFloat()
        val pivotY = (MercatorProjection.latitudeToPixelY(position.latitude, mapSize) - topLeftPoint.y).toFloat()
        val scale = phoneOfflineMarkerBitmapScale(zoomLevel, mapViewPosition.scaleFactor)
        bitmapMatrix.reset()
        bitmapMatrix.translate(pivotX, pivotY)
        bitmapMatrix.scale(scale, scale)
        bitmapMatrix.translate(-bitmap.width / 2f, -bitmap.height / 2f)
        // Screen angle = drawn angle + map rotation, so an upright pin is drawn at minus the map rotation.
        val uprightDegrees = -rotation.degrees
        canvas.save()
        if (uprightDegrees != 0f) canvas.rotate(uprightDegrees, pivotX, pivotY)
        canvas.drawBitmap(bitmap, bitmapMatrix)
        canvas.restore()
    }
}

/**
 * Whether a marker at [place] is drawn over the last rendered picture, which covers [frame]. That picture is only as
 * large as the view and stays until the next one is ready, so a followed flyover can carry its marker past the edge.
 * Skipped there, the marker vanished and came back with every new picture; the playback marker [outlivesFrame].
 */
internal fun phoneOfflineScreenMarkerIsDrawn(
    place: LatLong,
    frame: BoundingBox,
    outlivesFrame: Boolean,
): Boolean = outlivesFrame || frame.contains(place)
