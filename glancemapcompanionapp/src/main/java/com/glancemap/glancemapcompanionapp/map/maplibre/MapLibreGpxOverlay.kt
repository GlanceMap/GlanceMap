package com.glancemap.glancemapcompanionapp.map.maplibre

import com.glancemap.glancemapcompanionapp.map.gpx.PHONE_MAP_TRAIL_DASHES
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxOverlay
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxSettings
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapRouteBounds
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapRouteSegment
import com.glancemap.glancemapcompanionapp.map.gpx.boundsOrNull
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory.lineCap
import org.maplibre.android.style.layers.PropertyFactory.lineColor
import org.maplibre.android.style.layers.PropertyFactory.lineDasharray
import org.maplibre.android.style.layers.PropertyFactory.lineJoin
import org.maplibre.android.style.layers.PropertyFactory.lineOpacity
import org.maplibre.android.style.layers.PropertyFactory.lineWidth
import org.maplibre.android.style.layers.PropertyFactory.visibility
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import java.util.Collections
import java.util.WeakHashMap

private val isDashed by lazy { Expression.eq(Expression.get(GPX_TRACK_DASHED_PROPERTY), true) }
private val featureCaches = Collections.synchronizedMap(WeakHashMap<Style, MapLibreGpxFeatureCache>())

internal fun Style.renderGpxOverlays(
    overlays: List<PhoneMapGpxOverlay>,
    isVisible: Boolean,
    settings: PhoneMapGpxSettings,
) {
    val cache = featureCaches.getOrPut(this) { MapLibreGpxFeatureCache() }
    cache.update(overlays, settings)
    val features = cache.features
    val tailFeatures = cache.tailFeatures
    setGpxFeatures(GPX_TRACK_SOURCE_ID, features, cache.changed)
    setGpxFeatures(GPX_RECORDING_TAIL_SOURCE_ID, tailFeatures, cache.tailChanged)
    val lines = visibility(if (isVisible && features.isNotEmpty()) Property.VISIBLE else Property.NONE)
    val tailLine = visibility(if (isVisible && tailFeatures.isNotEmpty()) Property.VISIBLE else Property.NONE)
    if (getLayer(GPX_TRACK_LAYER_ID) == null) {
        addLayer(
            gpxLineLayer(GPX_TRACK_LAYER_ID, GPX_TRACK_SOURCE_ID)
                .withProperties(lineCap(Property.LINE_CAP_ROUND), lines)
                .withFilter(Expression.not(isDashed)),
        )
        // MapLibre has no dashes per line, so dashed lines have a layer of their own, over the whole ones.
        addLayerAbove(
            gpxLineLayer(GPX_DASHED_LAYER_ID, GPX_TRACK_SOURCE_ID)
                .withProperties(lineDasharray(PHONE_MAP_TRAIL_DASHES.toTypedArray()), lines)
                .withFilter(isDashed),
            GPX_TRACK_LAYER_ID,
        )
        addLayerAbove(
            gpxLineLayer(GPX_RECORDING_TAIL_LAYER_ID, GPX_RECORDING_TAIL_SOURCE_ID)
                .withProperties(lineCap(Property.LINE_CAP_ROUND), tailLine),
            GPX_TRACK_LAYER_ID,
        )
    } else {
        getLayer(GPX_TRACK_LAYER_ID)?.setProperties(lines)
        getLayer(GPX_DASHED_LAYER_ID)?.setProperties(lines)
        getLayer(GPX_RECORDING_TAIL_LAYER_ID)?.setProperties(tailLine)
    }
    renderGpxDirectionArrows(cache, isVisible, GPX_TRACK_LAYER_ID)
}

private fun gpxLineLayer(
    id: String,
    sourceId: String,
): LineLayer =
    LineLayer(id, sourceId).withProperties(
        lineColor(Expression.get(GPX_TRACK_COLOR_PROPERTY)),
        lineJoin(Property.LINE_JOIN_ROUND),
        lineOpacity(Expression.get(GPX_TRACK_OPACITY_PROPERTY)),
        lineWidth(Expression.get(GPX_TRACK_WIDTH_PROPERTY)),
    )

/** Sending a source converts every point of it on the main thread, so an unchanged one is left alone. */
internal fun Style.setGpxFeatures(
    sourceId: String,
    features: List<Feature>,
    changed: Boolean,
) {
    val source = getSourceAs<GeoJsonSource>(sourceId)
    when {
        source == null -> addSource(GeoJsonSource(sourceId, FeatureCollection.fromFeatures(features)))
        changed -> source.setGeoJson(FeatureCollection.fromFeatures(features))
    }
}

internal fun MapLibreMap.fitGpxTrackBounds(
    mapView: MapView,
    segments: List<PhoneMapRouteSegment>,
    isCurrent: () -> Boolean,
    onFitted: () -> Unit,
    onCameraInput: () -> Unit,
) {
    val bounds = segments.boundsOrNull()?.toMapLibreBounds() ?: return
    mapView.fitBoundsWhenLaidOut(this, bounds, isCurrent, onFitted, onCameraInput)
}

internal fun phoneMapGpxFitIsStillEligible(
    rendererIsCurrent: Boolean,
    fitOwner: Boolean,
    alreadyFitted: Boolean,
): Boolean = rendererIsCurrent && fitOwner && !alreadyFitted

private fun PhoneMapRouteBounds.toMapLibreBounds(): LatLngBounds {
    val latitudePadding = ((north - south) / 20.0).coerceAtLeast(MINIMUM_ROUTE_BOUND_PADDING_DEGREES)
    val longitudePadding = ((east - west) / 20.0).coerceAtLeast(MINIMUM_ROUTE_BOUND_PADDING_DEGREES)
    return LatLngBounds
        .Builder()
        .include(
            LatLng(
                (south - latitudePadding).coerceAtLeast(MAP_LATITUDE_LIMIT_MIN),
                (west - longitudePadding).coerceAtLeast(MAP_LONGITUDE_LIMIT_MIN),
            ),
        ).include(
            LatLng(
                (north + latitudePadding).coerceAtMost(MAP_LATITUDE_LIMIT_MAX),
                (east + longitudePadding).coerceAtMost(MAP_LONGITUDE_LIMIT_MAX),
            ),
        ).build()
}

private fun MapView.fitBoundsWhenLaidOut(
    map: MapLibreMap,
    bounds: LatLngBounds,
    isCurrent: () -> Boolean,
    onFitted: () -> Unit,
    onCameraInput: () -> Unit,
) {
    post {
        if (isDestroyed || !isCurrent()) return@post
        if (width == 0 || height == 0) {
            fitBoundsWhenLaidOut(map, bounds, isCurrent, onFitted, onCameraInput)
            return@post
        }
        onCameraInput()
        val fitPadding = (ROUTE_FIT_PADDING_DP * resources.displayMetrics.density).toInt()
        // Fit into the part of the map that the docked or half-screen panel leaves visible.
        val bottomInset = map.phoneMapVisibleBottomInsetPx
        val sides = map.phoneMapVisibleSideInsets
        map.moveCamera(
            CameraUpdateFactory.newLatLngBounds(
                bounds,
                fitPadding + sides.leftPx,
                fitPadding,
                fitPadding + sides.rightPx,
                fitPadding + bottomInset,
            ),
        )
        onFitted()
    }
}

private const val GPX_TRACK_LAYER_ID = "companion-gpx-track-line"
private const val GPX_DASHED_LAYER_ID = "companion-gpx-track-dashed"
private const val GPX_RECORDING_TAIL_LAYER_ID = "companion-gpx-recording-tail-line"
private const val GPX_TRACK_SOURCE_ID = "companion-gpx-track"
private const val GPX_RECORDING_TAIL_SOURCE_ID = "companion-gpx-recording-tail"
internal const val GPX_TRACK_COLOR_PROPERTY = "gpx_color"
internal const val GPX_TRACK_DASHED_PROPERTY = "gpx_dashed"
internal const val GPX_TRACK_WIDTH_PROPERTY = "gpx_width"
internal const val GPX_TRACK_OPACITY_PROPERTY = "gpx_opacity"
private const val MAP_LATITUDE_LIMIT_MAX = 85.0
private const val MAP_LATITUDE_LIMIT_MIN = -85.0
private const val MAP_LONGITUDE_LIMIT_MAX = 180.0
private const val MAP_LONGITUDE_LIMIT_MIN = -180.0
private const val MINIMUM_ROUTE_BOUND_PADDING_DEGREES = 0.005
private const val ROUTE_FIT_PADDING_DP = 48
