package com.glancemap.glancemapcompanionapp.map.maplibre

import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapMeasurementPalette
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPointSelectionMarker
import com.glancemap.glancemapcompanionapp.map.poi.createPhoneMapPointSelectionMarkerBitmap
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory.iconAllowOverlap
import org.maplibre.android.style.layers.PropertyFactory.iconAnchor
import org.maplibre.android.style.layers.PropertyFactory.iconIgnorePlacement
import org.maplibre.android.style.layers.PropertyFactory.iconImage
import org.maplibre.android.style.layers.PropertyFactory.visibility
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.Point

/** Renders temporary point-selection markers above persistent POIs and GPX overlays. */
internal fun Style.renderPointSelectionMarkers(
    markers: List<PhoneMapPointSelectionMarker>,
    measurementPalette: PhoneMapMeasurementPalette,
) {
    val markersWithImages = markers.map { marker -> marker to imageIdFor(marker, measurementPalette) }
    markersWithImages.distinctBy { (_, id) -> id }.forEach { (marker, imageId) ->
        if (getImage(imageId) == null) {
            addImage(
                imageId,
                createPhoneMapPointSelectionMarkerBitmap(
                    marker.kind,
                    marker.label,
                    measurementPalette,
                    marker.isDraggedMeasurementEndpoint,
                    marker.colorArgb ?: marker.kind.colorArgb,
                ),
            )
        }
    }
    val features =
        markersWithImages.map { (marker, imageId) ->
            Feature.fromGeometry(Point.fromLngLat(marker.point.longitude, marker.point.latitude)).also { feature ->
                feature.addStringProperty(IMAGE_PROPERTY, imageId)
            }
        }
    val source = getSourceAs<GeoJsonSource>(SOURCE_ID)
    if (source == null) {
        addSource(GeoJsonSource(SOURCE_ID, FeatureCollection.fromFeatures(features)))
    } else {
        source.setGeoJson(FeatureCollection.fromFeatures(features))
    }

    val layerVisibility = if (markers.isEmpty()) Property.NONE else Property.VISIBLE
    val existingLayer = getLayer(POINT_SELECTION_LAYER_ID)
    if (existingLayer != null && existingLayer !is SymbolLayer) removeLayer(existingLayer)
    val layer = getLayerAs<SymbolLayer>(POINT_SELECTION_LAYER_ID)
    if (layer == null) {
        addLayer(
            SymbolLayer(POINT_SELECTION_LAYER_ID, SOURCE_ID).withProperties(
                iconImage("{$IMAGE_PROPERTY}"),
                iconAnchor("center"),
                iconAllowOverlap(true),
                iconIgnorePlacement(true),
                visibility(layerVisibility),
            ),
        )
    } else {
        layer.setProperties(
            iconImage("{$IMAGE_PROPERTY}"),
            iconAnchor("center"),
            iconAllowOverlap(true),
            iconIgnorePlacement(true),
            visibility(layerVisibility),
        )
    }
}

/** One image per kind, label and colour, so each checkpoint number and night colour gets its own image. */
private fun imageIdFor(
    marker: PhoneMapPointSelectionMarker,
    measurementPalette: PhoneMapMeasurementPalette,
): String {
    val suffix = marker.label?.let { "-$it" }.orEmpty()
    val dragSuffix = if (marker.isDraggedMeasurementEndpoint) "-dragged" else ""
    val colorSuffix = marker.colorArgb?.let { "-${Integer.toHexString(it)}" }.orEmpty()
    return "companion-point-selection-${marker.kind.name}-${measurementPalette.name}$suffix$dragSuffix$colorSuffix"
}

private const val IMAGE_PROPERTY = "point_selection_image"
internal const val POINT_SELECTION_LAYER_ID = "companion-point-selection"
private const val SOURCE_ID = "companion-point-selection"
