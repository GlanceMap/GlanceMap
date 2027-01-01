package com.glancemap.glancemapcompanionapp.map.mapsforge

import org.mapsforge.core.model.Point
import org.mapsforge.core.util.MercatorProjection

/** View pixels the camera centre is shown at and the map is turned around; a lower marker anchor sets them apart. */
internal data class PhoneMapsforgeViewCentre(
    val centre: Point,
    val pivot: Point,
)

internal fun PhoneOfflineMapsforgeMapView.phoneViewCentre(): PhoneMapsforgeViewCentre =
    PhoneMapsforgeViewCentre(
        centre = Point(mapViewCenterX.toDouble() * width, mapViewCenterY.toDouble() * height),
        pivot = phoneMapRotationPivot(),
    )

/** Map pixels the camera has to move by to leave a map turned by [rotationDegrees] where it was on screen. */
internal fun phoneMapsforgeShiftKeepingMap(
    from: PhoneMapsforgeViewCentre,
    to: PhoneMapsforgeViewCentre,
    rotationDegrees: Double,
): Point {
    val turned = phoneMapsforgeMapPointFromScreen(to.pivot, from.pivot, rotationDegrees, offsetX = 0.0, offsetY = 0.0)
    return Point(
        to.centre.x - from.centre.x - to.pivot.x + turned.x,
        to.centre.y - from.centre.y - to.pivot.y + turned.y,
    )
}

/** Moves the camera so that the map stays where it was on screen when the view's centre was [previous]. */
internal fun PhoneOfflineMapsforgeMapView.keepMapInPlace(previous: PhoneMapsforgeViewCentre) {
    val position = model.mapViewPosition
    val shift = phoneMapsforgeShiftKeepingMap(previous, phoneViewCentre(), mapRotation.degrees.toDouble())
    val tileSize = model.displayModel.tileSize
    val scale = position.scaleFactor
    val mapSizePx = MercatorProjection.getMapSizeWithScaleFactor(scale, tileSize).toDouble()
    val centre = MercatorProjection.getPixelWithScaleFactor(position.center, scale, tileSize)
    position.center =
        MercatorProjection.fromPixelsWithScaleFactor(
            (centre.x + shift.x).coerceIn(0.0, mapSizePx),
            (centre.y + shift.y).coerceIn(0.0, mapSizePx),
            scale,
            tileSize,
        )
}
