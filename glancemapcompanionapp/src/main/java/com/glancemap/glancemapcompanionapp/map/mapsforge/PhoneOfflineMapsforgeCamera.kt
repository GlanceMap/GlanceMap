package com.glancemap.glancemapcompanionapp.map.mapsforge

import com.glancemap.glancemapcompanionapp.map.camera.PHONE_MAPLIBRE_CAMERA_TILE_SIZE_PX
import com.glancemap.glancemapcompanionapp.map.camera.phoneGroundResolutionMetersPerPixel
import com.glancemap.glancemapcompanionapp.map.camera.phoneMapCenterShowingTargetAt
import com.glancemap.glancemapcompanionapp.map.camera.phoneMapLibreZoomForGroundResolution
import com.glancemap.glancemapcompanionapp.map.camera.phoneMapRendererCenterFraction
import com.glancemap.glancemapcompanionapp.map.camera.phoneMapVisibleCenterXPx
import com.glancemap.glancemapcompanionapp.map.camera.phoneMapVisibleCenterYPx
import com.glancemap.glancemapcompanionapp.map.camera.phoneMapVisibleHeightPx
import com.glancemap.glancemapcompanionapp.map.camera.phoneMapsforgeZoomForMapLibreZoom
import com.glancemap.glancemapcompanionapp.map.compass.normalizePhoneHeadingDegrees
import com.glancemap.glancemapcompanionapp.map.controls.PhoneMapCameraCommand
import com.glancemap.glancemapcompanionapp.map.controls.phoneMapZoomForScale
import com.glancemap.glancemapcompanionapp.map.controls.requestedZoom
import com.glancemap.glancemapcompanionapp.map.defaultPhoneMapCamera
import com.glancemap.glancemapcompanionapp.map.location.PhoneMapLocation
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapDistanceMeasurement
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapLiveMetricsPosition
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapScreenPoint
import com.glancemap.glancemapcompanionapp.map.measure.phoneMapMeasurementHandleIndex
import com.glancemap.glancemapcompanionapp.map.measure.resolvePhoneMapLiveMetricsOrigin
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapCameraSnapshot
import com.glancemap.glancemapcompanionapp.map.settings.PHONE_MAP_CLOSEST_SCALE_METERS
import com.glancemap.glancemapcompanionapp.map.settings.PHONE_MAP_DEFAULT_SCALE_METERS
import com.glancemap.glancemapcompanionapp.map.settings.PHONE_MAP_FARTHEST_SCALE_METERS
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapMarkerAnchor
import org.mapsforge.core.model.LatLong
import org.mapsforge.core.model.MapPosition
import kotlin.math.abs
import kotlin.math.roundToInt

/** Limits zoom to the map's levels and the scale settings, and applies the default scale to a fresh camera. */
internal fun PhoneOfflineMapsforgeMapView.applyPhoneMapZoomSettings(
    initialCamera: PhoneMapCameraSnapshot,
    baseZoomMin: Int?,
    baseZoomMax: Int?,
) {
    val viewportWidthPx = width.toDouble()
    val tileSizePx =
        model.displayModel.tileSize
            .toDouble()
    if (baseZoomMin != null && baseZoomMax != null && viewportWidthPx > 0.0) {
        val center = model.mapViewPosition.center
        val settingsZoomMin =
            phoneMapZoomForScale(
                latitudeDegrees = center.latitude,
                scaleMeters = PHONE_MAP_FARTHEST_SCALE_METERS,
                viewportWidthPx = viewportWidthPx,
                tileSizePx = tileSizePx,
            )?.roundToInt()
        val settingsZoomMax =
            phoneMapZoomForScale(
                latitudeDegrees = center.latitude,
                scaleMeters = PHONE_MAP_CLOSEST_SCALE_METERS,
                viewportWidthPx = viewportWidthPx,
                tileSizePx = tileSizePx,
            )?.roundToInt()
        val zoomMin = maxOf(baseZoomMin, settingsZoomMin ?: baseZoomMin)
        val zoomMax = minOf(baseZoomMax, settingsZoomMax ?: baseZoomMax)
        val mapViewPosition = model.mapViewPosition
        if (zoomMin <= zoomMax) {
            mapViewPosition.setZoomLevelRange(zoomMin.toByte(), zoomMax.toByte())
        }
        if (initialCamera == defaultPhoneMapCamera) {
            phoneMapZoomForScale(
                latitudeDegrees = center.latitude,
                scaleMeters = PHONE_MAP_DEFAULT_SCALE_METERS,
                viewportWidthPx = viewportWidthPx,
                tileSizePx = tileSizePx,
            )?.let { defaultZoom ->
                model.mapViewPosition.setZoom(defaultZoom, false)
            }
        }
    }
}

/** Moves the camera centre for [anchor] within the visible map. Returns whether the centre moved on screen. */
internal fun PhoneOfflineMapsforgeMapView.applyOfflineMapMarkerAnchor(anchor: PhoneMapMarkerAnchor): Boolean {
    val rendererHeightPx = height
    if (rendererHeightPx <= 0) return false
    val heightPx = phoneMapVisibleHeightPx(rendererHeightPx, visibleBottomInsetPx)
    val density = resources.displayMetrics.density
    val visibleCenterY =
        if (anchor == PhoneMapMarkerAnchor.LOWER) {
            (0.82f - 10f * density / heightPx).coerceIn(0.74f, 0.86f)
        } else {
            0.5f
        }
    val desiredCenterY = phoneMapRendererCenterFraction(visibleCenterY, rendererHeightPx, visibleBottomInsetPx)
    val movedY = abs(mapViewCenterY - desiredCenterY) > 0.001f
    if (movedY) setMapViewCenterY(desiredCenterY)
    // Beside a half-screen panel the centre moves into the half the panel leaves; otherwise it stays mid-width.
    val desiredCenterX = if (width > 0) phoneMapVisibleCenterXPx(width, visibleSideInsets) / width else 0.5f
    val movedX = abs(mapViewCenterX - desiredCenterX) > 0.001f
    if (movedX) setMapViewCenterX(desiredCenterX)
    return movedY || movedX
}

/** Renderer zoom a camera command asks for, within the map's zoom limits. */
internal fun PhoneOfflineMapsforgeMapView.phoneCameraCommandZoom(
    command: PhoneMapCameraCommand,
): Double {
    val position = model.mapViewPosition
    val requestedZoom =
        command.requestedZoom(
            currentZoom = position.zoom,
            viewportWidthPx = width.toDouble(),
            tileSizePx =
                model.displayModel.tileSize
                    .toDouble(),
        )
    val rendererZoom =
        command.restoredZoom?.let {
            phoneMapsforgeZoomForMapLibreZoom(
                it,
                model.displayModel.tileSize
                    .toDouble(),
                resources.displayMetrics.density.toDouble(),
            )
        } ?: requestedZoom
    return rendererZoom.coerceIn(position.zoomLevelMin.toDouble(), position.zoomLevelMax.toDouble())
}

/** Camera centre that puts [target] mid-way up the visible map, above [extraBottomInsetPx] of bar. */
internal fun PhoneOfflineMapsforgeMapView.phoneVisibleCenterFor(
    target: PhoneMapCoordinate,
    zoom: Double,
    extraBottomInsetPx: Int,
): PhoneMapCoordinate {
    val rendererHeightPx = height
    if (rendererHeightPx <= 0) return target
    val metersPerPixel =
        phoneGroundResolutionMetersPerPixel(
            latitudeDegrees = target.latitude,
            zoom = zoom,
            tileSizePx =
                model.displayModel.tileSize
                    .toDouble(),
        )
    return phoneMapCenterShowingTargetAt(
        target = target,
        bearingDegrees = mapsforgeMapBearingDegrees(model.mapViewPosition.mapPosition.rotation.degrees),
        metersPerPixel = metersPerPixel,
        centerYPx = mapViewCenterY.toDouble() * rendererHeightPx,
        targetYPx =
            phoneMapVisibleCenterYPx(rendererHeightPx, visibleBottomInsetPx + extraBottomInsetPx)
                .toDouble(),
    )
}

/** The map point under the visible centre, and where the user's marker is on screen. */
internal fun PhoneOfflineMapsforgeMapView.phoneLiveMapPositionOrNull(
    markerLatLong: LatLong?,
    location: PhoneMapLocation?,
): PhoneMapLiveMetricsPosition? {
    if (width <= 0 || height <= 0) return null
    val rotationDegrees = mapRotation.degrees.toDouble()
    val pivot = phoneMapRotationPivot()
    val mapSpaceCenter =
        phoneMapsforgeMapPointFromScreen(
            point = pivot,
            pivot = pivot,
            rotationDegrees = rotationDegrees,
            offsetX = offsetX.toDouble(),
            offsetY = offsetY.toDouble(),
        )
    val target = runCatching { mapViewProjection.fromPixels(mapSpaceCenter.x, mapSpaceCenter.y) }.getOrNull()
    return target?.let { resolvedTarget ->
        val originLatLong =
            resolvePhoneMapLiveMetricsOrigin(
                markerPosition = markerLatLong?.let { marker -> PhoneMapCoordinate(marker.latitude, marker.longitude) },
                locationFallback = location?.let { PhoneMapCoordinate(it.latitude, it.longitude) },
            )?.let { marker -> LatLong(marker.latitude, marker.longitude) }
        val userScreenPoint =
            originLatLong?.let { origin ->
                runCatching {
                    phoneMapsforgeScreenPointForMapPoint(
                        point = mapViewProjection.toPixels(origin),
                        pivot = pivot,
                        rotationDegrees = rotationDegrees,
                        offsetX = offsetX.toDouble(),
                        offsetY = offsetY.toDouble(),
                    )
                }.getOrNull()
            }
        PhoneMapLiveMetricsPosition(
            target = PhoneMapCoordinate(resolvedTarget.latitude, resolvedTarget.longitude),
            userScreenPoint = userScreenPoint,
            origin = originLatLong?.let { origin -> PhoneMapCoordinate(origin.latitude, origin.longitude) },
        )
    }
}

/** Index of the measurement end point under ([x], [y]), if a finger there would grab it. */
internal fun PhoneOfflineMapsforgeMapView.phoneMeasurementHandleAt(
    measurement: PhoneMapDistanceMeasurement,
    x: Float,
    y: Float,
): Int? {
    val rotationDegrees = mapRotation.degrees.toDouble()
    val pivot = phoneMapRotationPivot()

    fun screenPoint(point: PhoneMapCoordinate): PhoneMapScreenPoint? =
        runCatching {
            phoneMapsforgeScreenPointForMapPoint(
                point = mapViewProjection.toPixels(LatLong(point.latitude, point.longitude)),
                pivot = pivot,
                rotationDegrees = rotationDegrees,
                offsetX = offsetX.toDouble(),
                offsetY = offsetY.toDouble(),
            )
        }.getOrNull()?.let { value -> PhoneMapScreenPoint(value.x, value.y) }
    return phoneMapMeasurementHandleIndex(
        first = screenPoint(measurement.first),
        second = screenPoint(measurement.second),
        x = x,
        y = y,
        maxDistancePx = 36f * resources.displayMetrics.density,
    )
}

internal fun MapPosition.toPhoneMapCameraSnapshotOrNull(
    mapsforgeTileSizePx: Double = PHONE_MAPLIBRE_CAMERA_TILE_SIZE_PX,
    mapLibrePixelRatio: Double = 1.0,
): PhoneMapCameraSnapshot? =
    runCatching {
        val groundResolution =
            phoneGroundResolutionMetersPerPixel(
                latitudeDegrees = latLong.latitude,
                zoom = zoom,
                tileSizePx = mapsforgeTileSizePx,
            )
        PhoneMapCameraSnapshot(
            latitude = latLong.latitude,
            longitude = latLong.longitude,
            zoom = phoneMapLibreZoomForGroundResolution(latLong.latitude, groundResolution, mapLibrePixelRatio),
            bearingDegrees = mapsforgeMapBearingDegrees(rotation.degrees),
            groundResolutionMetersPerPixel = groundResolution,
        )
    }.getOrNull()

internal fun mapsforgeMapBearingDegrees(rotationDegrees: Float): Float = normalizePhoneHeadingDegrees(-rotationDegrees)
