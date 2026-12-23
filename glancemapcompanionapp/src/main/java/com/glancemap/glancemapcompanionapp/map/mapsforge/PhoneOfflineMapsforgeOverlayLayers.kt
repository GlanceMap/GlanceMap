package com.glancemap.glancemapcompanionapp.map.mapsforge

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import com.glancemap.glancemapcompanionapp.discovery.TrailSign
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxColorMode
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxOverlay
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxSettings
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapRouteSegment
import com.glancemap.glancemapcompanionapp.map.gpx.toPhoneMapGpxRenderSegments
import com.glancemap.glancemapcompanionapp.map.layers.PhoneMapLayerMutationCoordinator
import com.glancemap.glancemapcompanionapp.map.location.PhoneMapLocation
import com.glancemap.glancemapcompanionapp.map.measure.PHONE_MAP_MEASUREMENT_CASING_WIDTH
import com.glancemap.glancemapcompanionapp.map.measure.PHONE_MAP_MEASUREMENT_LINE_WIDTH
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapDistanceMeasurement
import com.glancemap.glancemapcompanionapp.map.measure.phoneMapMeasurementPalette
import com.glancemap.glancemapcompanionapp.map.overlays.phoneAccuracyCircleRadiusMeters
import com.glancemap.glancemapcompanionapp.map.overlays.phoneLocationMarkerRadiusDp
import com.glancemap.glancemapcompanionapp.map.poi.PHONE_MAP_KEPT_MARKER_IMAGES
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPoi
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPoiIcon
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPoiMarkerAppearanceKey
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPoiSettings
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPoiStack
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPointSelectionMarker
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPointSelectionMarkerKind
import com.glancemap.glancemapcompanionapp.map.poi.createBitmap
import com.glancemap.glancemapcompanionapp.map.poi.markerAppearanceKey
import com.glancemap.glancemapcompanionapp.map.poi.phoneMapPoiMarkerBitmap
import com.glancemap.glancemapcompanionapp.map.poi.phoneMapPoiStacks
import com.glancemap.glancemapcompanionapp.map.routeanalysis.PhoneMapRouteAnalysis
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapSettings
import com.glancemap.glancemapcompanionapp.map.tools.icon
import org.mapsforge.core.model.LatLong
import org.mapsforge.core.model.Point
import org.mapsforge.map.android.graphics.AndroidBitmap
import org.mapsforge.map.android.graphics.AndroidGraphicFactory
import org.mapsforge.map.android.view.MapView
import org.mapsforge.map.layer.Layer
import org.mapsforge.map.layer.Layers
import org.mapsforge.map.layer.overlay.Marker
import org.mapsforge.map.layer.overlay.Polyline

/** Keeps semantic GPX and POI overlays above the persistent base renderer layer. */
internal class PhoneOfflineMapsforgeOverlayLayers(
    private val mapView: MapView,
    private val baseLayer: () -> Layer?,
    private val onPoiSelected: (PhoneMapPoi) -> Unit,
) {
    private val gpxLayersById = mutableMapOf<String, MutableList<Polyline>>()
    private val gpxArrowLayer =
        PhoneOfflineGpxArrowLayer(mapView.resources.displayMetrics.density, mapView.model.mapViewPosition)
    private val poiMarkersById = mutableMapOf<String, PhoneOfflinePoiMarker>()
    private val poiMarkerBitmapCache =
        mutableMapOf<PhoneMapPoiMarkerAppearanceKey, MutableMap<PoiMarkerBitmapKey, AndroidBitmap>>()
    private val routeAnalysisMarkerBitmaps =
        mapOf(
            "A" to AndroidBitmap(createRouteAnalysisMarkerBitmap("A", Color.rgb(250, 204, 21))),
            "B" to AndroidBitmap(createRouteAnalysisMarkerBitmap("B", Color.rgb(251, 146, 60))),
        )
    private val routeAnalysisMarkers = mutableMapOf<String, Marker>()
    private val pointSelectionMarkerBitmaps = mutableMapOf<PointSelectionMarkerKey, AndroidBitmap>()
    private val pointSelectionMarkers = mutableListOf<Layer>()
    private val distanceMeasurementLines = mutableListOf<Polyline>()
    private val measurementPalette = mapView.resources.phoneMapMeasurementPalette()
    private val density = mapView.resources.displayMetrics.density
    private var locationAccuracyCircle: PhoneOfflineAccuracyCircle? = null
    private var appliedGpxOverlays: List<PhoneMapGpxOverlay> = emptyList()
    private var appliedGpxSettings = PhoneMapGpxSettings()
    private var appliedRouteAnalysis: PhoneMapRouteAnalysis? = null
    private var appliedPointSelectionMarkers: List<PhoneMapPointSelectionMarker> = emptyList()
    private var appliedDistanceMeasurement: PhoneMapDistanceMeasurement? = null
    private var appliedPois: List<PhoneMapPoi> = emptyList()
    private var appliedPoiSettings = PhoneMapPoiSettings()
    private var appliedMapSettings = PhoneMapSettings()
    private var appliedLocation: PhoneMapLocation? = null
    private var updatePending = false
    private var disposed = false

    fun update(state: PhoneOfflineMapSurfaceState) {
        // Marker bitmaps are released on dispose, so a late update must not add markers again.
        if (disposed || (!updatePending && matchesAppliedState(state))) return
        // Even a return to the applied state must replace an older gesture-deferred update.
        updatePending = true
        PhoneMapLayerMutationCoordinator.mutateLayers(mapView, OVERLAY_MUTATION_KEY) { layers ->
            if (disposed) return@mutateLayers
            if (appliedGpxOverlays != state.gpxOverlays || appliedGpxSettings != state.gpxSettings) {
                syncGpxLayers(layers, state.gpxOverlays, state.gpxSettings)
            }
            if (appliedRouteAnalysis != state.routeAnalysis) {
                syncRouteAnalysisMarkers(layers, state.routeAnalysis)
            }
            if (appliedDistanceMeasurement != state.distanceMeasurement) {
                syncDistanceMeasurementLine(layers, state.distanceMeasurement)
            }
            if (appliedPois != state.pois || appliedPoiSettings != state.poiSettings) {
                syncPoiMarkers(layers, state.pois, state.poiSettings)
            }
            if (appliedPointSelectionMarkers != state.pointSelectionMarkers) {
                syncPointSelectionMarkers(layers, state.pointSelectionMarkers)
            }
            if (appliedMapSettings != state.mapSettings || appliedLocation != state.location) {
                syncLocationAccuracyCircle(layers, state.mapSettings, state.location)
            }
            appliedGpxOverlays = state.gpxOverlays
            appliedGpxSettings = state.gpxSettings
            appliedRouteAnalysis = state.routeAnalysis
            appliedPointSelectionMarkers = state.pointSelectionMarkers
            appliedDistanceMeasurement = state.distanceMeasurement
            appliedPois = state.pois
            appliedPoiSettings = state.poiSettings
            appliedMapSettings = state.mapSettings
            appliedLocation = state.location
            updatePending = false
        }
    }

    private fun matchesAppliedState(state: PhoneOfflineMapSurfaceState): Boolean =
        appliedGpxOverlays == state.gpxOverlays &&
            appliedGpxSettings == state.gpxSettings &&
            appliedRouteAnalysis == state.routeAnalysis &&
            appliedPointSelectionMarkers == state.pointSelectionMarkers &&
            appliedDistanceMeasurement == state.distanceMeasurement &&
            appliedPois == state.pois &&
            appliedPoiSettings == state.poiSettings &&
            appliedMapSettings == state.mapSettings &&
            appliedLocation == state.location

    fun dispose() {
        if (disposed) return
        disposed = true
        PhoneMapLayerMutationCoordinator.mutateLayersImmediately(mapView) { layers ->
            gpxLayersById.values.flatten().forEach { layer ->
                layers.remove(layer)
                layer.latLongs.clear()
            }
            gpxLayersById.clear()
            if (layers.contains(gpxArrowLayer)) layers.remove(gpxArrowLayer)
            routeAnalysisMarkers.values.forEach(layers::remove)
            routeAnalysisMarkers.clear()
            // These markers are removed without onDestroy, so the cached bitmaps hold the only reference.
            routeAnalysisMarkerBitmaps.values.forEach(AndroidBitmap::decrementRefCount)
            clearDistanceMeasurementLines(layers)
            pointSelectionMarkers.forEach(layers::remove)
            pointSelectionMarkers.clear()
            pointSelectionMarkerBitmaps.values.forEach(AndroidBitmap::decrementRefCount)
            pointSelectionMarkerBitmaps.clear()
            poiMarkersById.values.forEach { marker -> removePoiMarker(layers, marker) }
            poiMarkersById.clear()
            poiMarkerBitmapCache.values.forEach { bitmaps -> bitmaps.values.forEach { it.decrementRefCount() } }
            poiMarkerBitmapCache.clear()
            locationAccuracyCircle?.let { circle -> layers.remove(circle) }
            locationAccuracyCircle = null
        }
    }

    private fun syncGpxLayers(
        layers: Layers,
        gpxOverlays: List<PhoneMapGpxOverlay>,
        gpxSettings: PhoneMapGpxSettings,
    ) {
        val overlaysById = gpxOverlays.associateBy(PhoneMapGpxOverlay::id)
        (gpxLayersById.keys - overlaysById.keys).forEach { id ->
            gpxLayersById.remove(id)?.forEach { layer ->
                layers.remove(layer)
                layer.latLongs.clear()
            }
        }
        overlaysById.values.forEach { overlay ->
            val settings = overlay.settings ?: gpxSettings
            val segments = overlay.segments.toPhoneMapGpxRenderSegments(settings)
            val current = gpxLayersById.getOrPut(overlay.id) { mutableListOf() }
            val previousOverlay = appliedGpxOverlays.firstOrNull { previous -> previous.id == overlay.id }
            val canAppendLiveTail =
                canAppendPhoneLiveGpxTail(
                    overlay = overlay,
                    previousOverlay = previousOverlay,
                    appliedSettings = previousOverlay?.settings ?: appliedGpxSettings,
                    currentSettings = settings,
                    layerCountMatchesSegments = current.size == segments.size,
                )
            while (current.size > segments.size) {
                val layer = current.removeAt(current.lastIndex)
                layers.remove(layer)
                layer.latLongs.clear()
            }
            while (current.size < segments.size) {
                val paint = createTrackPaint(settings, density)
                current +=
                    if (overlay.trailLook == null) {
                        Polyline(paint, AndroidGraphicFactory.INSTANCE)
                    } else {
                        PhoneOfflineTrailLine(paint, mapView.model.mapViewPosition)
                    }
            }
            var pointsBeforeSegment = 0
            current.forEachIndexed { index, layer ->
                val live = overlay.renderRevision != null
                addPhoneGpxLayer(layers, layer, baseLayer(), gpxLayersById.values, live)
                val segment = segments[index]
                val paint = createTrackPaint(settings, density, segment.colorArgb)
                if (layer is PhoneOfflineTrailLine) {
                    layer.setLook(paint, settings.trackWidth * density, overlay.trailLook?.dashed == true)
                } else {
                    layer.setPaintStroke(paint)
                }
                val originalStartIndex =
                    overlay.segments.getOrNull(index)?.recordingStartIndex ?: pointsBeforeSegment
                val firstChangedInSegment =
                    (overlay.renderStartIndex - originalStartIndex).coerceIn(0, segment.points.size)
                if (canAppendLiveTail && firstChangedInSegment <= layer.latLongs.size) {
                    while (layer.latLongs.size > firstChangedInSegment) {
                        layer.latLongs.removeAt(layer.latLongs.lastIndex)
                    }
                    for (pointIndex in firstChangedInSegment until segment.points.size) {
                        val point = segment.points[pointIndex]
                        layer.latLongs.add(LatLong(point.latitude, point.longitude))
                    }
                } else {
                    val points = segment.points.map { point -> LatLong(point.latitude, point.longitude) }
                    if (layer.latLongs != points) {
                        layer.latLongs.clear()
                        layer.latLongs.addAll(points)
                    }
                }
                pointsBeforeSegment += segment.points.size
            }
        }
        orderPhoneOfflineTrailLines(layers, gpxOverlays, gpxLayersById)
        gpxArrowLayer.sync(layers, gpxOverlays, gpxSettings, gpxLayersById.values)
    }

    private fun syncRouteAnalysisMarkers(
        layers: Layers,
        analysis: PhoneMapRouteAnalysis?,
    ) {
        routeAnalysisMarkers.values.forEach(layers::remove)
        routeAnalysisMarkers.clear()
        analysis ?: return

        fun addMarker(
            label: String,
            point: PhoneMapCoordinate,
        ) {
            routeAnalysisMarkers[label] =
                Marker(
                    LatLong(point.latitude, point.longitude),
                    requireNotNull(routeAnalysisMarkerBitmaps[label]),
                    0,
                    0,
                ).also(layers::add)
        }
        addMarker("A", analysis.pointA)
        analysis.pointB?.let { point -> addMarker("B", point) }
    }

    private fun syncDistanceMeasurementLine(
        layers: Layers,
        measurement: PhoneMapDistanceMeasurement?,
    ) {
        if (measurement == null) {
            clearDistanceMeasurementLines(layers)
            return
        }
        if (distanceMeasurementLines.isEmpty()) {
            val density = mapView.resources.displayMetrics.density
            distanceMeasurementLines +=
                Polyline(
                    createDistanceMeasurementPaint(
                        measurementPalette.casing,
                        PHONE_MAP_MEASUREMENT_CASING_WIDTH * density,
                    ),
                    AndroidGraphicFactory.INSTANCE,
                )
            distanceMeasurementLines +=
                Polyline(
                    createDistanceMeasurementPaint(
                        measurementPalette.accent,
                        PHONE_MAP_MEASUREMENT_LINE_WIDTH * density,
                    ),
                    AndroidGraphicFactory.INSTANCE,
                )
            distanceMeasurementLines.forEach(layers::add)
        }
        val points =
            listOf(
                LatLong(measurement.first.latitude, measurement.first.longitude),
                LatLong(measurement.second.latitude, measurement.second.longitude),
            )
        distanceMeasurementLines.forEach { it.setPoints(points) }
    }

    private fun clearDistanceMeasurementLines(layers: Layers) {
        distanceMeasurementLines.forEach { line ->
            layers.remove(line)
            line.clear()
        }
        distanceMeasurementLines.clear()
    }

    private fun syncPointSelectionMarkers(
        layers: Layers,
        markers: List<PhoneMapPointSelectionMarker>,
    ) {
        pointSelectionMarkers.forEach(layers::remove)
        pointSelectionMarkers.clear()
        // Every region has other trail signs. The map may still be drawing these, so they are left to be collected.
        if (pointSelectionMarkerBitmaps.size > PHONE_MAP_KEPT_MARKER_IMAGES) {
            pointSelectionMarkerBitmaps.keys.removeAll { it.kind == PhoneMapPointSelectionMarkerKind.TRAIL_SIGN }
        }
        markers.forEach { marker ->
            val latLong = LatLong(marker.point.latitude, marker.point.longitude)
            val bitmapKey =
                PointSelectionMarkerKey(
                    marker.kind,
                    marker.label,
                    marker.isDraggedMeasurementEndpoint,
                    marker.colorArgb,
                    marker.trailSign,
                )
            val bitmap =
                pointSelectionMarkerBitmaps.getOrPut(bitmapKey) {
                    AndroidBitmap(marker.createBitmap(measurementPalette))
                }
            // A plain Mapsforge marker would grow and blur between zoom levels.
            pointSelectionMarkers +=
                PhoneOfflineScreenMarker(
                    place = latLong,
                    bitmap = bitmap,
                    mapViewPosition = mapView.model.mapViewPosition,
                    displayFrameOwner = mapView as? PhoneOfflineMapsforgeMapView,
                ).also(layers::add)
        }
    }

    private fun syncPoiMarkers(
        layers: Layers,
        pois: List<PhoneMapPoi>,
        settings: PhoneMapPoiSettings,
    ) {
        val appearanceKey = settings.markerAppearanceKey
        val markerBitmaps = poiMarkerBitmapCache.getOrPut(appearanceKey) { mutableMapOf() }
        // POIs at the same place would hide each other, so each stack gets one marker with its count.
        val stacksById = pois.phoneMapPoiStacks().associateBy { stack -> stack.top.id }
        (poiMarkersById.keys - stacksById.keys).forEach { id ->
            poiMarkersById.remove(id)?.let { marker -> removePoiMarker(layers, marker) }
        }
        stacksById.forEach { (id, stack) ->
            val existing = poiMarkersById[id]
            if (existing?.stack == stack && existing.appearanceKey == appearanceKey) return@forEach
            if (existing != null) removePoiMarker(layers, existing)
            val bitmapKey = PoiMarkerBitmapKey(stack.top.icon, stack.badgeText)
            poiMarkersById[id] =
                PhoneOfflinePoiMarker(
                    stack = stack,
                    mapView = mapView,
                    appearanceKey = appearanceKey,
                    bitmap =
                        markerBitmaps.getOrPut(bitmapKey) {
                            AndroidBitmap(
                                mapView.context.phoneMapPoiMarkerBitmap(bitmapKey.icon, settings, bitmapKey.badgeText),
                            )
                        },
                    onPoiSelected = onPoiSelected,
                ).also(layers::add)
        }
        // Every remaining marker now uses the current appearance; markers own their own references.
        (poiMarkerBitmapCache.keys - appearanceKey).forEach { staleKey ->
            poiMarkerBitmapCache.remove(staleKey)?.values?.forEach(AndroidBitmap::decrementRefCount)
        }
    }

    private fun syncLocationAccuracyCircle(
        layers: Layers,
        mapSettings: PhoneMapSettings,
        location: PhoneMapLocation?,
    ) {
        val accuracyMeters = phoneAccuracyCircleRadiusMeters(location?.accuracyMeters)
        if (!mapSettings.gpsAccuracyCircleEnabled || location == null || accuracyMeters == null) {
            locationAccuracyCircle?.let { circle -> layers.remove(circle) }
            locationAccuracyCircle = null
            return
        }
        val latLong = LatLong(location.latitude, location.longitude)
        val circle =
            locationAccuracyCircle
                ?: PhoneOfflineAccuracyCircle(
                    latLong = latLong,
                    radiusMeters = accuracyMeters,
                    density = density,
                    mapViewPosition = mapView.model.mapViewPosition,
                ).also { created ->
                    locationAccuracyCircle = created
                    layers.add(created)
                }
        circle.markerRadiusPx = phoneLocationMarkerRadiusDp(mapSettings.markerStyle) * density
        circle.setLatLong(latLong)
        circle.setRadius(accuracyMeters)
    }

    private companion object {
        const val OVERLAY_MUTATION_KEY = "phone_mapsforge_overlays"
    }
}

/**
 * A live recording only appends points, so its last segment can be extended in place while the
 * appearance and the number of segments stay the same.
 */
internal fun canAppendPhoneLiveGpxTail(
    overlay: PhoneMapGpxOverlay,
    previousOverlay: PhoneMapGpxOverlay?,
    appliedSettings: PhoneMapGpxSettings,
    currentSettings: PhoneMapGpxSettings,
    layerCountMatchesSegments: Boolean,
): Boolean =
    overlay.renderRevision != null &&
        previousOverlay?.renderRevision == overlay.renderBaseRevision &&
        appliedSettings == currentSettings &&
        currentSettings.colorMode == PhoneMapGpxColorMode.SOLID &&
        layerCountMatchesSegments

/** Adds [layer] unless it is already drawn; a [live] recording goes above the other [tracks]. */
private fun addPhoneGpxLayer(
    layers: Layers,
    layer: Layer,
    baseLayer: Layer?,
    tracks: Collection<List<Layer>>,
    live: Boolean,
) {
    if (layers.contains(layer)) return
    val below = if (live) tracks.flatten() else emptyList()
    val index =
        phoneGpxInsertionIndex(
            baseIndex =
                phoneGpxBaseIndex(
                    baseLayer?.let(layers::indexOf) ?: -1,
                    layers.getLayers().indexOfLast { it is PhoneTileOverlayDownloadLayer },
                ),
            layerCount = layers.size(),
            belowIndices = below.map(layers::indexOf),
        )
    layers.add(index, layer)
}

/** GPX goes above the base map and above every tile overlay drawn over it. */
internal fun phoneGpxBaseIndex(
    baseIndex: Int,
    topTileOverlayIndex: Int,
): Int = maxOf(baseIndex, topTileOverlayIndex)

/**
 * GPX tracks go just above the base map layer, or on top when there is none. The live recording also goes
 * above [belowIndices], the GPX lines already drawn (-1 for one not drawn yet), to stay over a followed route.
 */
internal fun phoneGpxInsertionIndex(
    baseIndex: Int,
    layerCount: Int,
    belowIndices: List<Int> = emptyList(),
): Int = if (baseIndex >= 0) maxOf(baseIndex, belowIndices.maxOrNull() ?: -1) + 1 else layerCount

private fun removePoiMarker(
    layers: Layers,
    marker: PhoneOfflinePoiMarker,
) {
    layers.remove(marker)
    marker.onDestroy()
}

internal fun List<PhoneMapRouteSegment>.toMapsforgeSegments(): List<List<LatLong>> =
    map { segment -> segment.points.map { point -> LatLong(point.latitude, point.longitude) } }
        .filter { points -> points.size >= MINIMUM_RENDERABLE_SEGMENT_POINTS }

/** One marker per stack of POIs at the same place, at its first POI's real position; a tap opens that POI. */
private class PhoneOfflinePoiMarker(
    val stack: PhoneMapPoiStack,
    private val mapView: MapView,
    val appearanceKey: PhoneMapPoiMarkerAppearanceKey,
    bitmap: AndroidBitmap,
    private val onPoiSelected: (PhoneMapPoi) -> Unit,
) : Marker(
        LatLong(stack.top.location.latitude, stack.top.location.longitude),
        bitmap,
        0,
        0,
    ) {
    init {
        // The cache and each marker own separate references to this shared bitmap.
        bitmap.incrementRefCount()
    }

    override fun onTap(
        tapLatLong: LatLong,
        tapXY: Point,
        viewXY: Point,
    ): Boolean {
        if (!contains(tapXY, viewXY, mapView)) return false
        onPoiSelected(stack.top)
        return true
    }
}

/** [PhoneMapGpxSettings.trackWidth] is in dp, as on the online map, so the line is as wide on both. */
private fun createTrackPaint(
    settings: PhoneMapGpxSettings,
    density: Float,
    colorArgb: Int = settings.trackColorArgb,
): org.mapsforge.core.graphics.Paint =
    AndroidGraphicFactory.INSTANCE.createPaint().apply {
        setColor(colorArgb.withAlphaPercent(settings.trackOpacityPercent))
        setStrokeWidth(settings.trackWidth * density)
        setStyle(org.mapsforge.core.graphics.Style.STROKE)
    }

private fun createDistanceMeasurementPaint(
    color: Int,
    width: Float,
): org.mapsforge.core.graphics.Paint =
    AndroidGraphicFactory.INSTANCE.createPaint().apply {
        setColor(color)
        setStrokeWidth(width)
        setStrokeCap(org.mapsforge.core.graphics.Cap.ROUND)
        setStyle(org.mapsforge.core.graphics.Style.STROKE)
    }

private fun Int.withAlphaPercent(percent: Int): Int =
    Color.argb(
        (Color.alpha(this) * percent.coerceIn(0, 100)) / 100,
        Color.red(this),
        Color.green(this),
        Color.blue(this),
    )

private fun createRouteAnalysisMarkerBitmap(
    label: String,
    fillColor: Int,
): Bitmap {
    val size = 64
    val center = size / 2f
    val textPaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textAlign = Paint.Align.CENTER
            textSize = 26f
            typeface = Typeface.DEFAULT_BOLD
        }
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    Canvas(bitmap).apply {
        drawCircle(
            center,
            center,
            24f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = fillColor },
        )
        drawCircle(
            center,
            center,
            24f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                style = Paint.Style.STROKE
                strokeWidth = 4f
            },
        )
        drawText(
            label,
            center,
            center - (textPaint.fontMetrics.ascent + textPaint.fontMetrics.descent) / 2f,
            textPaint,
        )
    }
    return bitmap
}

private const val MINIMUM_RENDERABLE_SEGMENT_POINTS = 2

/** A POI marker bitmap is cached per icon and stack count, for each marker appearance. */
private data class PoiMarkerBitmapKey(
    val icon: PhoneMapPoiIcon,
    val badgeText: String?,
)

/** A point-selection bitmap is cached per kind, label and measurement drag state. */
private data class PointSelectionMarkerKey(
    val kind: PhoneMapPointSelectionMarkerKind,
    val label: String?,
    val isDraggedMeasurementEndpoint: Boolean,
    val colorArgb: Int?,
    val trailSign: TrailSign?,
)
