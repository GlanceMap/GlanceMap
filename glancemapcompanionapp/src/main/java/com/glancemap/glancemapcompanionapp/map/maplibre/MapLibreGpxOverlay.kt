package com.glancemap.glancemapcompanionapp.map.maplibre

import com.glancemap.glancemapcompanionapp.map.gpx.PHONE_GPX_ARROW_MAX_WIDTH_DP
import com.glancemap.glancemapcompanionapp.map.gpx.PHONE_MAP_TRAIL_DASHES
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxOverlay
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxRenderSegment
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxSettings
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapRouteBounds
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapRouteSegment
import com.glancemap.glancemapcompanionapp.map.gpx.boundsOrNull
import com.glancemap.glancemapcompanionapp.map.gpx.phoneGpxArrowStyle
import com.glancemap.glancemapcompanionapp.map.gpx.phoneGpxDirectionArrowRuns
import com.glancemap.glancemapcompanionapp.map.gpx.toPhoneMapGpxRenderSegments
import com.glancemap.trailcore.geo.GeoPoint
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
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point
import java.util.Collections
import java.util.WeakHashMap

private val renderedPoints = Collections.synchronizedMap(WeakHashMap<GeoPoint, Point>())
private val featureCaches = Collections.synchronizedMap(WeakHashMap<Style, MapLibreGpxFeatureCache>())

internal class MapLibreGpxFeatureCache {
    private data class Entry(
        val overlay: PhoneMapGpxOverlay,
        val settings: PhoneMapGpxSettings,
        val features: List<Feature>,
        val arrowFeatures: List<Feature>,
    )

    private var entries = emptyList<Entry>()

    /** The direction-arrow runs of the overlays last passed to [features]. */
    val arrowFeatures: List<Feature> get() = entries.flatMap { it.arrowFeatures }

    fun features(
        overlays: List<PhoneMapGpxOverlay>,
        settings: PhoneMapGpxSettings,
    ): List<Feature> {
        val previous = entries
        entries =
            overlays.map { overlay ->
                val effective = overlay.settings ?: settings
                previous.firstOrNull { it.overlay == overlay && it.settings == effective }
                    ?: Entry(
                        overlay,
                        effective,
                        overlay.segments.toPhoneMapGpxRenderSegments(effective).map { segment ->
                            segment.toGeoJsonFeature(effective, overlay.renderRevision != null).also {
                                it.addBooleanProperty(GPX_TRACK_DASHED_PROPERTY, overlay.trailLook?.dashed == true)
                            }
                        },
                        overlay.segments.phoneGpxDirectionArrowRuns(effective).map { points ->
                            points.toArrowRunFeature(effective, overlay.renderRevision != null)
                        },
                    )
            }
        return entries.flatMap { it.features }
    }
}

internal fun Style.renderGpxOverlays(
    overlays: List<PhoneMapGpxOverlay>,
    isVisible: Boolean,
    settings: PhoneMapGpxSettings,
) {
    val cache = featureCaches.getOrPut(this) { MapLibreGpxFeatureCache() }
    val features = cache.features(overlays, settings)
    val featureCollection =
        FeatureCollection.fromFeatures(features)
    val source = getSourceAs<GeoJsonSource>(GPX_TRACK_SOURCE_ID)
    if (source == null) {
        addSource(GeoJsonSource(GPX_TRACK_SOURCE_ID, featureCollection))
    } else {
        source.setGeoJson(featureCollection)
    }

    val visibility = if (isVisible && features.isNotEmpty()) Property.VISIBLE else Property.NONE
    val layer = getLayerAs<LineLayer>(GPX_TRACK_LAYER_ID)
    if (layer == null) {
        addLayer(
            LineLayer(GPX_TRACK_LAYER_ID, GPX_TRACK_SOURCE_ID)
                .withProperties(
                    lineCap(Property.LINE_CAP_ROUND),
                    lineColor(Expression.get(GPX_TRACK_COLOR_PROPERTY)),
                    lineJoin(Property.LINE_JOIN_ROUND),
                    lineOpacity(Expression.get(GPX_TRACK_OPACITY_PROPERTY)),
                    lineWidth(Expression.get(GPX_TRACK_WIDTH_PROPERTY)),
                    visibility(visibility),
                ).withFilter(Expression.not(isDashed())),
        )
        // MapLibre has no dashes per line, so dashed lines have a layer of their own, over the whole ones.
        addLayerAbove(
            LineLayer(GPX_DASHED_LAYER_ID, GPX_TRACK_SOURCE_ID)
                .withProperties(
                    lineColor(Expression.get(GPX_TRACK_COLOR_PROPERTY)),
                    lineDasharray(PHONE_MAP_TRAIL_DASHES.toTypedArray()),
                    lineJoin(Property.LINE_JOIN_ROUND),
                    lineOpacity(Expression.get(GPX_TRACK_OPACITY_PROPERTY)),
                    lineWidth(Expression.get(GPX_TRACK_WIDTH_PROPERTY)),
                    visibility(visibility),
                ).withFilter(isDashed()),
            GPX_TRACK_LAYER_ID,
        )
    } else {
        getLayer(GPX_DASHED_LAYER_ID)?.setProperties(visibility(visibility))
        layer.setProperties(
            lineColor(Expression.get(GPX_TRACK_COLOR_PROPERTY)),
            lineOpacity(Expression.get(GPX_TRACK_OPACITY_PROPERTY)),
            lineWidth(Expression.get(GPX_TRACK_WIDTH_PROPERTY)),
            visibility(visibility),
        )
    }
    renderGpxDirectionArrows(cache.arrowFeatures, isVisible, GPX_TRACK_LAYER_ID)
}

private fun isDashed(): Expression = Expression.eq(Expression.get(GPX_TRACK_DASHED_PROPERTY), true)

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

private fun PhoneMapGpxRenderSegment.toGeoJsonFeature(
    settings: PhoneMapGpxSettings,
    isRecording: Boolean,
): Feature =
    Feature
        .fromGeometry(
            LineString.fromLngLats(
                if (isRecording) {
                    mapLibreRecordingPointView(points)
                } else {
                    points.map { point -> point.toMapLibrePoint() }
                },
            ),
        ).also { feature ->
            feature.addStringProperty(GPX_TRACK_COLOR_PROPERTY, colorToMapLibre(colorArgb))
            feature.addNumberProperty(GPX_TRACK_WIDTH_PROPERTY, settings.trackWidth)
            feature.addNumberProperty(GPX_TRACK_OPACITY_PROPERTY, settings.trackOpacityPercent / 100f)
        }

/** One arrowed run in GPX order, so the map turns each chevron along increasing distance. */
private fun List<GeoPoint>.toArrowRunFeature(
    settings: PhoneMapGpxSettings,
    isRecording: Boolean,
): Feature =
    Feature
        .fromGeometry(
            LineString.fromLngLats(
                if (isRecording) mapLibreRecordingPointView(this) else map { point -> point.toMapLibrePoint() },
            ),
        ).also { feature ->
            // MapLibre line widths are in dp, as is the arrow style.
            feature.addNumberProperty(
                GPX_ARROW_SIZE_PROPERTY,
                phoneGpxArrowStyle(settings.trackWidth).widthDp / PHONE_GPX_ARROW_MAX_WIDTH_DP,
            )
            feature.addNumberProperty(GPX_ARROW_OPACITY_PROPERTY, settings.trackOpacityPercent / 100f)
        }

private fun GeoPoint.toMapLibrePoint(): Point = renderedPoints.getOrPut(this) { Point.fromLngLat(longitude, latitude) }

internal fun mapLibreRecordingPointView(points: List<GeoPoint>): List<Point> =
    object : AbstractList<Point>() {
        override val size: Int get() = points.size

        override fun get(index: Int): Point = points[index].toMapLibrePoint()
    }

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
private const val GPX_TRACK_SOURCE_ID = "companion-gpx-track"
private const val GPX_TRACK_COLOR_PROPERTY = "gpx_color"
private const val GPX_TRACK_DASHED_PROPERTY = "gpx_dashed"
private const val GPX_TRACK_WIDTH_PROPERTY = "gpx_width"
private const val GPX_TRACK_OPACITY_PROPERTY = "gpx_opacity"
private const val MAP_LATITUDE_LIMIT_MAX = 85.0
private const val MAP_LATITUDE_LIMIT_MIN = -85.0
private const val MAP_LONGITUDE_LIMIT_MAX = 180.0
private const val MAP_LONGITUDE_LIMIT_MIN = -180.0
private const val MINIMUM_ROUTE_BOUND_PADDING_DEGREES = 0.005
private const val ROUTE_FIT_PADDING_DP = 48

private fun colorToMapLibre(colorArgb: Int): String =
    "#%02X%02X%02X".format(
        colorArgb shr 16 and 0xff,
        colorArgb shr 8 and 0xff,
        colorArgb and 0xff,
    )
