package com.glancemap.glancemapcompanionapp.map.maplibre

import com.glancemap.glancemapcompanionapp.map.measure.PHONE_MAP_MEASUREMENT_CASING_WIDTH
import com.glancemap.glancemapcompanionapp.map.measure.PHONE_MAP_MEASUREMENT_LINE_WIDTH
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapDistanceMeasurement
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapMeasurementPalette
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory.lineCap
import org.maplibre.android.style.layers.PropertyFactory.lineColor
import org.maplibre.android.style.layers.PropertyFactory.lineJoin
import org.maplibre.android.style.layers.PropertyFactory.lineWidth
import org.maplibre.android.style.layers.PropertyFactory.visibility
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point

/** Endpoint labels use the shared point-selection markers above this connecting segment. */
internal fun Style.renderDistanceMeasurement(
    measurement: PhoneMapDistanceMeasurement?,
    palette: PhoneMapMeasurementPalette,
) {
    val lineFeatures =
        measurement
            ?.let { value ->
                listOf(
                    Feature.fromGeometry(
                        LineString.fromLngLats(
                            listOf(
                                Point.fromLngLat(value.first.longitude, value.first.latitude),
                                Point.fromLngLat(value.second.longitude, value.second.latitude),
                            ),
                        ),
                    ),
                )
            }.orEmpty()
    val lineSource = getSourceAs<GeoJsonSource>(DISTANCE_LINE_SOURCE_ID)
    if (lineSource == null) {
        addSource(GeoJsonSource(DISTANCE_LINE_SOURCE_ID, FeatureCollection.fromFeatures(lineFeatures)))
    } else {
        lineSource.setGeoJson(FeatureCollection.fromFeatures(lineFeatures))
    }

    val layerVisibility = if (measurement == null) Property.NONE else Property.VISIBLE
    val strokeLayer =
        distanceMeasurementLineLayer(
            DISTANCE_LINE_LAYER_ID,
            palette.accent,
            PHONE_MAP_MEASUREMENT_LINE_WIDTH,
            layerVisibility,
        )
    val casingLayer =
        distanceMeasurementLineLayer(
            DISTANCE_CASING_LAYER_ID,
            palette.casing,
            PHONE_MAP_MEASUREMENT_CASING_WIDTH,
            layerVisibility,
        )
    if (getLayer(DISTANCE_LINE_LAYER_ID) == null) {
        if (getLayer(POINT_SELECTION_LAYER_ID) == null) {
            addLayer(strokeLayer)
        } else {
            addLayerBelow(strokeLayer, POINT_SELECTION_LAYER_ID)
        }
    }
    if (getLayer(DISTANCE_CASING_LAYER_ID) == null) {
        addLayerBelow(casingLayer, DISTANCE_LINE_LAYER_ID)
    }
}

private fun Style.distanceMeasurementLineLayer(
    id: String,
    color: Int,
    width: Float,
    layerVisibility: String,
): LineLayer =
    (getLayerAs<LineLayer>(id) ?: LineLayer(id, DISTANCE_LINE_SOURCE_ID)).withProperties(
        lineCap(Property.LINE_CAP_ROUND),
        lineColor(color),
        lineJoin(Property.LINE_JOIN_ROUND),
        lineWidth(width),
        visibility(layerVisibility),
    )

private const val DISTANCE_LINE_LAYER_ID = "companion-distance-measurement-line"
private const val DISTANCE_CASING_LAYER_ID = "companion-distance-measurement-casing"
private const val DISTANCE_LINE_SOURCE_ID = "companion-distance-measurement-line"
