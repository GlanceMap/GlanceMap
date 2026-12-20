package com.glancemap.glancemapcompanionapp.map.maplibre

import android.content.Context
import android.graphics.PointF
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPoi
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPoiSettings
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPoiStack
import com.glancemap.glancemapcompanionapp.map.poi.phoneMapPoiMarkerBitmap
import com.glancemap.glancemapcompanionapp.map.poi.phoneMapPoiMarkerImageId
import com.glancemap.glancemapcompanionapp.map.poi.phoneMapPoiStacks
import com.glancemap.glancemapcompanionapp.map.tools.icon
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory.iconAllowOverlap
import org.maplibre.android.style.layers.PropertyFactory.iconAnchor
import org.maplibre.android.style.layers.PropertyFactory.iconIgnorePlacement
import org.maplibre.android.style.layers.PropertyFactory.iconImage
import org.maplibre.android.style.layers.PropertyFactory.iconSize
import org.maplibre.android.style.layers.PropertyFactory.visibility
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.Point

/** Renders semantic POIs with one reusable MapLibre GeoJSON source and symbol layer. */
internal fun Style.renderPois(
    pois: List<PhoneMapPoi>,
    isVisible: Boolean,
    settings: PhoneMapPoiSettings,
    context: Context,
) {
    // POIs at the same place would hide each other, so each stack gets one marker with its count.
    val stacks = pois.phoneMapPoiStacks()
    stacks.map { stack -> stack.top.icon to stack.badgeText }.distinct().forEach { (icon, badgeText) ->
        val imageId = icon.phoneMapPoiMarkerImageId(settings, badgeText)
        if (getImage(imageId) == null) {
            addImage(imageId, context.phoneMapPoiMarkerBitmap(icon, settings, badgeText))
        }
    }
    val featureCollection =
        FeatureCollection.fromFeatures(stacks.map { stack -> stack.toGeoJsonFeature(settings) })
    val source = getSourceAs<GeoJsonSource>(POI_SOURCE_ID)
    if (source == null) {
        addSource(GeoJsonSource(POI_SOURCE_ID, featureCollection))
    } else {
        source.setGeoJson(featureCollection)
    }

    val layerVisibility = if (isVisible && pois.isNotEmpty()) Property.VISIBLE else Property.NONE
    val existingLayer = getLayer(POI_LAYER_ID)
    if (existingLayer != null && existingLayer !is SymbolLayer) {
        removeLayer(existingLayer)
    }
    val layer = getLayerAs<SymbolLayer>(POI_LAYER_ID)
    if (layer == null) {
        addLayer(
            SymbolLayer(POI_LAYER_ID, POI_SOURCE_ID).withProperties(
                iconImage("{$POI_IMAGE_PROPERTY}"),
                iconSize(1f),
                iconAnchor("center"),
                iconAllowOverlap(true),
                iconIgnorePlacement(true),
                visibility(layerVisibility),
            ),
        )
    } else {
        layer.setProperties(
            iconImage("{$POI_IMAGE_PROPERTY}"),
            iconSize(1f),
            iconAnchor("center"),
            iconAllowOverlap(true),
            iconIgnorePlacement(true),
            visibility(layerVisibility),
        )
    }
}

internal fun MapLibreMap.poiIdAt(screenPoint: PointF): String? =
    queryRenderedFeatures(screenPoint, POI_LAYER_ID)
        .firstOrNull()
        ?.getStringProperty(POI_ID_PROPERTY)

/** A stack's marker sits at its first POI's real position and opens that POI; the card steps to the others. */
private fun PhoneMapPoiStack.toGeoJsonFeature(settings: PhoneMapPoiSettings): Feature =
    Feature
        .fromGeometry(
            Point.fromLngLat(top.location.longitude, top.location.latitude),
        ).also { feature ->
            feature.addStringProperty(POI_ID_PROPERTY, top.id)
            feature.addStringProperty(POI_IMAGE_PROPERTY, top.icon.phoneMapPoiMarkerImageId(settings, badgeText))
        }

private const val POI_ID_PROPERTY = "id"
private const val POI_IMAGE_PROPERTY = "poi_image"
private const val POI_LAYER_ID = "companion-poi-circle"
private const val POI_SOURCE_ID = "companion-poi"
