package com.glancemap.glancemapcompanionapp.map.mapsforge

import com.glancemap.glancemapcompanionapp.map.camera.PHONE_MAPLIBRE_CAMERA_TILE_SIZE_PX
import com.glancemap.glancemapcompanionapp.map.camera.phoneMapsforgeZoomForGroundResolution
import com.glancemap.glancemapcompanionapp.map.camera.phoneMapsforgeZoomForMapLibreZoom
import com.glancemap.glancemapcompanionapp.map.controls.PHONE_MAP_DEFAULT_ZOOM
import com.glancemap.glancemapcompanionapp.map.controls.requestedZoom
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapCameraSnapshot
import org.mapsforge.core.model.BoundingBox
import org.mapsforge.core.model.LatLong
import org.mapsforge.core.model.MapPosition
import org.mapsforge.core.model.Rotation

internal enum class PhoneOfflineInitialCameraReason {
    CURRENT_VIEWPORT,
    MAP_METADATA,
    DEFAULT,
}

internal data class PhoneOfflineInitialCameraSelection(
    val camera: PhoneMapCameraSnapshot,
    val reason: PhoneOfflineInitialCameraReason,
    val zoomClamped: Boolean,
    val rendererZoom: Double = camera.zoom,
)

internal data class PhoneOfflineMapCameraContext(
    val bounds: BoundingBox,
    val mapStart: org.mapsforge.core.model.LatLong?,
    val mapStartZoom: Byte?,
    val zoomMin: Byte,
    val zoomMax: Byte,
)

internal fun phoneOfflineInitialCameraSelection(
    requested: PhoneMapCameraSnapshot,
    context: PhoneOfflineMapCameraContext,
    mapsforgeTileSizePx: Double = PHONE_MAPLIBRE_CAMERA_TILE_SIZE_PX,
    mapLibrePixelRatio: Double = 1.0,
): PhoneOfflineInitialCameraSelection {
    val rangeMin = minOf(context.zoomMin.toInt(), context.zoomMax.toInt())
    val rangeMax = maxOf(context.zoomMin.toInt(), context.zoomMax.toInt())
    if (context.bounds.contains(requested.latitude, requested.longitude)) {
        val requestedRendererZoom =
            requested.groundResolutionMetersPerPixel?.let { resolution ->
                phoneMapsforgeZoomForGroundResolution(
                    requested.latitude,
                    resolution,
                    mapsforgeTileSizePx,
                )
            } ?: phoneMapsforgeZoomForMapLibreZoom(
                requested.zoom,
                mapsforgeTileSizePx,
                mapLibrePixelRatio,
            )
        val rendererZoom = requestedRendererZoom.coerceIn(rangeMin.toDouble(), rangeMax.toDouble())
        val cameraZoom = requested.zoom.coerceIn(rangeMin.toDouble(), rangeMax.toDouble())
        return PhoneOfflineInitialCameraSelection(
            camera = requested.copy(zoom = cameraZoom),
            reason = PhoneOfflineInitialCameraReason.CURRENT_VIEWPORT,
            zoomClamped = rendererZoom != requestedRendererZoom,
            rendererZoom = rendererZoom,
        )
    }
    val hasMapStart = context.mapStart != null
    val start = context.mapStart ?: context.bounds.centerPoint
    val requestedZoom = context.mapStartZoom?.toInt() ?: PHONE_MAP_DEFAULT_ZOOM.toInt()
    val zoom = requestedZoom.coerceIn(rangeMin, rangeMax)
    return PhoneOfflineInitialCameraSelection(
        camera =
            PhoneMapCameraSnapshot(
                latitude = start.latitude,
                longitude = start.longitude,
                zoom = zoom.toDouble(),
            ),
        reason =
            if (hasMapStart) {
                PhoneOfflineInitialCameraReason.MAP_METADATA
            } else {
                PhoneOfflineInitialCameraReason.DEFAULT
            },
        zoomClamped = zoom != requestedZoom,
        rendererZoom = zoom.toDouble(),
    )
}

internal fun PhoneMapCameraSnapshot.toRendererMapPosition(
    mapsforgeTileSizePx: Double = PHONE_MAPLIBRE_CAMERA_TILE_SIZE_PX,
    mapLibrePixelRatio: Double = 1.0,
    rotation: Rotation = Rotation.NULL_ROTATION,
): MapPosition {
    val mapsforgeZoom =
        groundResolutionMetersPerPixel?.let { resolution ->
            phoneMapsforgeZoomForGroundResolution(latitude, resolution, mapsforgeTileSizePx)
        } ?: phoneMapsforgeZoomForMapLibreZoom(zoom, mapsforgeTileSizePx, mapLibrePixelRatio)
    return MapPosition(
        LatLong(latitude, longitude),
        mapsforgeZoom.coerceIn(0.0, Byte.MAX_VALUE.toDouble()),
        rotation,
    )
}
