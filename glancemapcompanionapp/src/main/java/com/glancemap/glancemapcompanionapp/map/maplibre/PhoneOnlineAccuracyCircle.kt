package com.glancemap.glancemapcompanionapp.map.maplibre

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import com.glancemap.glancemapcompanionapp.map.overlays.PHONE_ACCURACY_CIRCLE_FILL_ARGB
import com.glancemap.glancemapcompanionapp.map.overlays.PHONE_ACCURACY_CIRCLE_OUTLINE_ARGB
import com.glancemap.glancemapcompanionapp.map.overlays.PHONE_ACCURACY_CIRCLE_OUTLINE_WIDTH_DP
import com.glancemap.glancemapcompanionapp.map.overlays.PHONE_MAPLIBRE_WORLD_SIZE_DP
import com.glancemap.glancemapcompanionapp.map.overlays.phoneAccuracyCircleMinZoom
import com.glancemap.glancemapcompanionapp.map.overlays.phoneAccuracyCircleRadiusMeters
import com.glancemap.glancemapcompanionapp.map.overlays.phoneAccuracyCircleRing
import com.glancemap.glancemapcompanionapp.map.overlays.phoneLocationMarkerRadiusDp
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapSettings
import org.maplibre.android.location.LocationComponentConstants
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.FillLayer
import org.maplibre.android.style.layers.Layer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory.fillColor
import org.maplibre.android.style.layers.PropertyFactory.lineColor
import org.maplibre.android.style.layers.PropertyFactory.lineWidth
import org.maplibre.android.style.layers.PropertyFactory.visibility
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.Point
import org.maplibre.geojson.Polygon

/** What the online map draws for the accuracy circle; null draws nothing. */
internal data class PhoneOnlineAccuracyCircle(
    val latitude: Double,
    val longitude: Double,
    val radiusMeters: Float,
    /** Below this zoom the circle would hide under the marker. */
    val minZoom: Float,
)

/**
 * The circle is shown with the location marker only: the setting is on, the marker is shown and there is a fix with
 * an accuracy.
 */
internal fun phoneOnlineAccuracyCircle(
    locationState: MapLocationState,
    mapSettings: PhoneMapSettings,
    showLocationMarker: Boolean,
): PhoneOnlineAccuracyCircle? {
    val location = locationState.location?.takeIf { showLocationMarker && locationState.hasPermission }
    val radius = phoneAccuracyCircleRadiusMeters(location?.accuracyMeters)
    if (!mapSettings.gpsAccuracyCircleEnabled || location == null || radius == null) return null
    return PhoneOnlineAccuracyCircle(
        latitude = location.latitude,
        longitude = location.longitude,
        radiusMeters = radius,
        minZoom =
            phoneAccuracyCircleMinZoom(
                accuracyMeters = radius,
                latitudeDegrees = location.latitude,
                markerRadiusPx = phoneLocationMarkerRadiusDp(mapSettings.markerStyle),
                worldSizePx = PHONE_MAPLIBRE_WORLD_SIZE_DP,
            ).toFloat()
                .coerceAtLeast(0f),
    )
}

/**
 * MapLibre's own accuracy circle has a colour and an opacity but no outline, so the circle is drawn as a GeoJSON fill
 * and line under the location puck. A style reload drops both layers; the effect adds them again on the new style.
 */
@Composable
internal fun SynchronizeOnlineAccuracyCircle(
    runtime: MapRuntime,
    locationState: MapLocationState,
    mapSettings: PhoneMapSettings,
    showLocationMarker: Boolean,
) {
    val currentRuntime by rememberUpdatedState(runtime)
    val circle = phoneOnlineAccuracyCircle(locationState, mapSettings, showLocationMarker)
    LaunchedEffect(runtime.map, runtime.generation.styleReplayKey, circle) {
        runtime.withCurrentLoadedStyle(latestRuntime = { currentRuntime }) { _, _, style ->
            style.renderAccuracyCircle(circle)
        }
    }
}

private fun Style.renderAccuracyCircle(circle: PhoneOnlineAccuracyCircle?) {
    val features =
        circle
            ?.let { value ->
                val ring =
                    phoneAccuracyCircleRing(value.latitude, value.longitude, value.radiusMeters.toDouble())
                        .map { (longitude, latitude) -> Point.fromLngLat(longitude, latitude) }
                listOf(Feature.fromGeometry(Polygon.fromLngLats(listOf(ring))))
            }.orEmpty()
    val source = getSourceAs<GeoJsonSource>(ACCURACY_SOURCE_ID)
    if (source == null) {
        addSource(GeoJsonSource(ACCURACY_SOURCE_ID, FeatureCollection.fromFeatures(features)))
    } else {
        source.setGeoJson(FeatureCollection.fromFeatures(features))
    }
    val layerVisibility = if (circle == null) Property.NONE else Property.VISIBLE
    val fill =
        (getLayerAs<FillLayer>(ACCURACY_FILL_LAYER_ID) ?: FillLayer(ACCURACY_FILL_LAYER_ID, ACCURACY_SOURCE_ID))
            .withProperties(fillColor(PHONE_ACCURACY_CIRCLE_FILL_ARGB), visibility(layerVisibility))
    val outline =
        (getLayerAs<LineLayer>(ACCURACY_LINE_LAYER_ID) ?: LineLayer(ACCURACY_LINE_LAYER_ID, ACCURACY_SOURCE_ID))
            .withProperties(
                lineColor(PHONE_ACCURACY_CIRCLE_OUTLINE_ARGB),
                lineWidth(PHONE_ACCURACY_CIRCLE_OUTLINE_WIDTH_DP),
                visibility(layerVisibility),
            )
    circle?.let { value -> listOf<Layer>(fill, outline).forEach { it.minZoom = value.minZoom } }
    if (getLayer(ACCURACY_FILL_LAYER_ID) == null) addBelowLocationPuck(fill)
    if (getLayer(ACCURACY_LINE_LAYER_ID) == null) addLayerAbove(outline, ACCURACY_FILL_LAYER_ID)
}

/** Under the location component's lowest layer when it is there; otherwise on top, and the puck is added above. */
private fun Style.addBelowLocationPuck(layer: Layer) {
    val puckLayer = PUCK_LAYER_IDS.firstOrNull { getLayer(it) != null }
    if (puckLayer == null) addLayer(layer) else addLayerBelow(layer, puckLayer)
}

private val PUCK_LAYER_IDS =
    listOf(
        LocationComponentConstants.ACCURACY_LAYER,
        LocationComponentConstants.SHADOW_LAYER,
        LocationComponentConstants.BACKGROUND_LAYER,
        LocationComponentConstants.BEARING_LAYER,
        LocationComponentConstants.FOREGROUND_LAYER,
    )

private const val ACCURACY_SOURCE_ID = "companion-gps-accuracy"
private const val ACCURACY_FILL_LAYER_ID = "companion-gps-accuracy-fill"
private const val ACCURACY_LINE_LAYER_ID = "companion-gps-accuracy-outline"
