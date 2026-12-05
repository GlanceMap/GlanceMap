package com.glancemap.glancemapcompanionapp.map.worldwind

import android.content.Context
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapCameraSnapshot
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPoi
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPoiIcon
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPoiSettings
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapViewport
import com.glancemap.glancemapcompanionapp.map.poi.phoneMapPoiMarkerBitmap
import com.glancemap.glancemapcompanionapp.map.tools.icon
import earth.worldwind.geom.AltitudeMode
import earth.worldwind.geom.Position
import earth.worldwind.layer.RenderableLayer
import earth.worldwind.render.Color
import earth.worldwind.render.image.ImageSource
import earth.worldwind.shape.Placemark
import earth.worldwind.shape.PlacemarkAttributes
import kotlin.math.cos

/**
 * How far around the 3D centre POIs are loaded, as a multiple of the camera distance. A tilted view shows
 * ground well beyond the distance to its centre, so this is wider than the area straight below.
 */
private const val PHONE_WORLDWIND_POI_REACH = 1.5
private const val METERS_PER_DEGREE_LATITUDE = 111_320.0
private const val PHONE_WORLDWIND_POI_MAX_LATITUDE = 85.0

/** The area the shared POI reader loads for a 3D camera, which has no flat viewport of its own. */
internal fun phoneWorldWindPoiViewport(camera: PhoneMapCameraSnapshot): PhoneMapViewport {
    val zoom = camera.zoom.coerceAtLeast(0.0)
    val reach = phoneWorldWindRangeMeters(camera.latitude, zoom) * PHONE_WORLDWIND_POI_REACH
    val latitudeSpan = reach / METERS_PER_DEGREE_LATITUDE
    val latitude = camera.latitude.coerceIn(-PHONE_WORLDWIND_POI_MAX_LATITUDE, PHONE_WORLDWIND_POI_MAX_LATITUDE)
    val longitudeSpan = latitudeSpan / cos(Math.toRadians(latitude))
    return PhoneMapViewport(
        minLat = (camera.latitude - latitudeSpan).coerceAtLeast(-PHONE_WORLDWIND_POI_MAX_LATITUDE),
        maxLat = (camera.latitude + latitudeSpan).coerceAtMost(PHONE_WORLDWIND_POI_MAX_LATITUDE),
        minLon = (camera.longitude - longitudeSpan).coerceAtLeast(-180.0),
        maxLon = (camera.longitude + longitudeSpan).coerceAtMost(180.0),
        zoom = zoom,
    )
}

/** Draws POIs with the same markers as the 2D map, plus the point being chosen for a new POI. */
internal class PhoneWorldWindPoiLayer(
    private val context: Context,
) {
    val layer = RenderableLayer("POIs")
    private var markerSettings: PhoneMapPoiSettings? = null
    private val markers = mutableMapOf<PhoneMapPoiIcon, PlacemarkAttributes>()
    private val selectedPointMarker =
        PlacemarkAttributes().apply {
            imageColor = Color(0.18f, 0.42f, 0.31f, 1f)
            imageScale = 14.0
        }

    fun update(
        pois: List<PhoneMapPoi>,
        settings: PhoneMapPoiSettings,
        selectedPoint: PhoneMapCoordinate?,
    ) {
        if (settings != markerSettings) {
            markers.clear()
            markerSettings = settings
        }
        layer.clearRenderables()
        pois.forEach { poi ->
            val marker =
                markers.getOrPut(poi.icon) {
                    PlacemarkAttributes.createWithImage(
                        ImageSource.fromBitmap(context.phoneMapPoiMarkerBitmap(poi.icon, settings)),
                    )
                }
            layer.addRenderable(groundPlacemark(poi.location.latitude, poi.location.longitude, marker))
        }
        selectedPoint?.let { point ->
            layer.addRenderable(groundPlacemark(point.latitude, point.longitude, selectedPointMarker))
        }
    }

    private fun groundPlacemark(
        latitude: Double,
        longitude: Double,
        attributes: PlacemarkAttributes,
    ) = Placemark(Position.fromDegrees(latitude, longitude, 0.0), attributes).apply {
        altitudeMode = AltitudeMode.CLAMP_TO_GROUND
    }
}
