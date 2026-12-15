package com.glancemap.glancemapcompanionapp.map.camera

import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapScreenPoint
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapCameraSnapshot
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private const val EARTH_RADIUS_METERS = 6_371_008.8

/**
 * Where [point] appears in a map view of [widthPx] by [heightPx] pixels, from the camera's centre,
 * bearing and ground scale alone, so it works the same for both renderers. Accurate within the
 * visible area; returns null when the camera has no ground scale or the view has no size.
 * This is the inverse of [phoneMapCenterKeepingVisibleMap]'s screen-to-ground step.
 */
internal fun phoneMapScreenPoint(
    camera: PhoneMapCameraSnapshot,
    widthPx: Int,
    heightPx: Int,
    point: PhoneMapCoordinate,
): PhoneMapScreenPoint? {
    val scale = camera.groundResolutionMetersPerPixel?.takeIf { it > 0.0 && it.isFinite() }
    if (scale == null || widthPx <= 0 || heightPx <= 0) return null
    val northMeters = (point.latitude - camera.latitude) * PI / 180.0 * EARTH_RADIUS_METERS
    val eastMeters =
        (point.longitude - camera.longitude) * PI / 180.0 * EARTH_RADIUS_METERS * cos(camera.latitude * PI / 180.0)
    // The map bearing is the azimuth of screen-up.
    val bearing = camera.bearingDegrees * PI / 180.0
    val upPx = (northMeters * cos(bearing) + eastMeters * sin(bearing)) / scale
    val rightPx = (eastMeters * cos(bearing) - northMeters * sin(bearing)) / scale
    return PhoneMapScreenPoint(
        x = (widthPx / 2.0 + rightPx).toFloat(),
        y = (heightPx / 2.0 - upPx).toFloat(),
    )
}
