package com.glancemap.glancemapcompanionapp.map.mapsforge

import android.view.MotionEvent
import com.glancemap.glancemapcompanionapp.map.camera.PhoneMapSideInsets
import com.glancemap.glancemapcompanionapp.map.camera.phoneMapVisibleCenterXPx
import com.glancemap.glancemapcompanionapp.map.camera.phoneMapVisibleCenterYPx
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapScreenPoint
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapViewport
import org.mapsforge.core.model.BoundingBox
import org.mapsforge.core.model.LatLong
import org.mapsforge.core.model.Point
import org.mapsforge.map.android.view.MapView
import kotlin.math.cos
import kotlin.math.sin

internal fun mapsforgeViewportOrNull(
    bounds: BoundingBox?,
    zoom: Byte,
): PhoneMapViewport? =
    runCatching {
        val activeBounds = bounds ?: return null
        PhoneMapViewport(
            minLat = activeBounds.minLatitude,
            maxLat = activeBounds.maxLatitude,
            minLon = activeBounds.minLongitude,
            maxLon = activeBounds.maxLongitude,
            zoom = zoom.toInt().toDouble(),
        )
    }.getOrNull()

internal fun phoneMapsforgeScreenPointForMapPoint(
    point: Point,
    pivot: Point,
    rotationDegrees: Double,
    offsetX: Double = 0.0,
    offsetY: Double = 0.0,
): PhoneMapScreenPoint {
    val radians = Math.toRadians(rotationDegrees)
    val cosine = cos(radians)
    val sine = sin(radians)
    val deltaX = point.x - pivot.x
    val deltaY = point.y - pivot.y
    return PhoneMapScreenPoint(
        x = (pivot.x + deltaX * cosine - deltaY * sine + offsetX).toFloat(),
        y = (pivot.y + deltaX * sine + deltaY * cosine + offsetY).toFloat(),
    )
}

internal fun phoneMapsforgeMapPointFromScreen(
    point: Point,
    pivot: Point,
    rotationDegrees: Double,
    offsetX: Double = 0.0,
    offsetY: Double = 0.0,
): Point {
    val radians = Math.toRadians(rotationDegrees)
    val cosine = cos(radians)
    val sine = sin(radians)
    val deltaX = point.x - offsetX - pivot.x
    val deltaY = point.y - offsetY - pivot.y
    return Point(
        pivot.x + deltaX * cosine + deltaY * sine,
        pivot.y - deltaX * sine + deltaY * cosine,
    )
}

// Centre of the visible area: below a docked panel the full-height view extends out of sight, and a half-screen
// panel covers one side of the window-wide view.
internal fun MapView.phoneMapRotationPivot(): Point =
    Point(
        phoneMapVisibleCenterXPx(
            width,
            (this as? PhoneOfflineMapsforgeMapView)?.visibleSideInsets ?: PhoneMapSideInsets.NONE,
        ).toDouble(),
        phoneMapVisibleCenterYPx(height, (this as? PhoneOfflineMapsforgeMapView)?.visibleBottomInsetPx ?: 0).toDouble(),
    )

private fun MapView.phoneMapPointFromScreen(
    x: Float,
    y: Float,
): Point =
    phoneMapsforgeMapPointFromScreen(
        point = Point(x.toDouble(), y.toDouble()),
        pivot = phoneMapRotationPivot(),
        rotationDegrees = mapRotation.degrees.toDouble(),
        offsetX = offsetX.toDouble(),
        offsetY = offsetY.toDouble(),
    )

internal fun MapView.phoneMapLatLongFromScreen(
    x: Float,
    y: Float,
): LatLong {
    val mapPoint = phoneMapPointFromScreen(x, y)
    return mapViewProjection.fromPixels(mapPoint.x, mapPoint.y)
}

internal fun MotionEvent.toPhoneMapsforgeTouchAction(): PhoneMapsforgeTouchAction? =
    when (actionMasked) {
        MotionEvent.ACTION_DOWN -> PhoneMapsforgeTouchAction.DOWN
        MotionEvent.ACTION_POINTER_DOWN -> PhoneMapsforgeTouchAction.POINTER_DOWN
        MotionEvent.ACTION_MOVE -> PhoneMapsforgeTouchAction.MOVE
        MotionEvent.ACTION_POINTER_UP -> PhoneMapsforgeTouchAction.POINTER_UP
        MotionEvent.ACTION_UP -> PhoneMapsforgeTouchAction.UP
        MotionEvent.ACTION_CANCEL -> PhoneMapsforgeTouchAction.CANCEL
        else -> null
    }

internal fun MapView.phoneMapViewportOrNull(): PhoneMapViewport? =
    mapsforgeViewportOrNull(
        bounds = runCatching { boundingBox }.getOrNull(),
        zoom = model.mapViewPosition.zoomLevel,
    )
