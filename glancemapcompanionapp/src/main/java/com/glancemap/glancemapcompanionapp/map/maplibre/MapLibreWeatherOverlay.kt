package com.glancemap.glancemapcompanionapp.map.maplibre

import com.glancemap.glancemapcompanionapp.map.conditions.conditionsLayerAbove
import com.glancemap.glancemapcompanionapp.map.weather.WEATHER_MAP_EDGE_COLOR
import com.glancemap.glancemapcompanionapp.map.weather.WEATHER_MAP_EDGE_OPACITY
import com.glancemap.glancemapcompanionapp.map.weather.WEATHER_MAP_EDGE_WIDTH_DP
import com.glancemap.glancemapcompanionapp.map.weather.WEATHER_MAP_FADE_FROM_ZOOM
import com.glancemap.glancemapcompanionapp.map.weather.WEATHER_MAP_FADE_TO_ZOOM
import com.glancemap.glancemapcompanionapp.map.weather.WEATHER_MAP_OUTLINE_OPACITY
import com.glancemap.glancemapcompanionapp.map.weather.WEATHER_MAP_OUTLINE_WIDTH_DP
import com.glancemap.glancemapcompanionapp.map.weather.WeatherMapArea
import com.glancemap.glancemapcompanionapp.map.weather.WeatherMapPolygon
import com.glancemap.glancemapcompanionapp.map.weather.WeatherMapShapes
import com.glancemap.glancemapcompanionapp.map.weather.areaColor
import com.glancemap.glancemapcompanionapp.map.weather.areaOpacity
import com.glancemap.glancemapcompanionapp.map.weather.hasOutline
import com.glancemap.trailcore.geo.GeoPoint
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.FillLayer
import org.maplibre.android.style.layers.Layer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.PropertyFactory.fillAntialias
import org.maplibre.android.style.layers.PropertyFactory.fillColor
import org.maplibre.android.style.layers.PropertyFactory.fillOpacity
import org.maplibre.android.style.layers.PropertyFactory.lineColor
import org.maplibre.android.style.layers.PropertyFactory.lineOpacity
import org.maplibre.android.style.layers.PropertyFactory.lineWidth
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point
import org.maplibre.geojson.Polygon

/** Draws the weather over the map's ground and under its names, the route and every marker; null removes it. */
internal fun Style.renderWeather(shapes: WeatherMapShapes?) {
    if (shapes == null) {
        listOf(EDGE_ID, OUTLINE_ID, AREA_ID).forEach { id ->
            removeLayer(id)
            removeSource(id)
        }
        return
    }
    val outlined = shapes.shapes.filter { it.hasOutline }
    showWeatherLines(EDGE_ID, listOf(shapes.area.edgeFeature()), WEATHER_MAP_EDGE_WIDTH_DP, WEATHER_MAP_EDGE_OPACITY)
    showWeatherSource(
        AREA_ID,
        shapes.shapes.flatMap { shape ->
            shape.polygons.map { it.areaFeature(shape.kind.areaColor, shape.level.areaOpacity) }
        },
    ) {
        FillLayer(AREA_ID, AREA_ID).withProperties(
            // Smoothed fill edges would show as a second outline.
            fillAntialias(false),
            fillColor(Expression.get(COLOR_PROPERTY)),
            fillOpacity(fadedUpClose(Expression.get(OPACITY_PROPERTY))),
        )
    }
    showWeatherLines(
        OUTLINE_ID,
        outlined.flatMap { shape ->
            shape.polygons.flatMap { polygon ->
                (listOf(polygon.outline) + polygon.holes).map { it.ringFeature(shape.kind.areaColor) }
            }
        },
        WEATHER_MAP_OUTLINE_WIDTH_DP,
        WEATHER_MAP_OUTLINE_OPACITY,
    )
}

private fun Style.showWeatherLines(
    id: String,
    features: List<Feature>,
    width: Float,
    opacity: Float,
) = showWeatherSource(id, features) {
    LineLayer(id, id).withProperties(
        lineColor(Expression.get(COLOR_PROPERTY)),
        lineWidth(width),
        lineOpacity(fadedUpClose(Expression.literal(opacity))),
    )
}

private fun Style.showWeatherSource(
    id: String,
    features: List<Feature>,
    createLayer: () -> Layer,
) {
    val collection = FeatureCollection.fromFeatures(features)
    val source = getSourceAs<GeoJsonSource>(id)
    if (source == null) addSource(GeoJsonSource(id, collection)) else source.setGeoJson(collection)
    if (getLayer(id) != null) return
    // Under the names of a vector map, the tile overlays, the route and the markers, as the radar is.
    val above = conditionsLayerAbove(layers.map { it.id to (it is SymbolLayer) })
    if (above == null) addLayer(createLayer()) else addLayerBelow(createLayer(), above)
}

private fun fadedUpClose(opacity: Expression): Expression =
    Expression.interpolate(
        Expression.linear(),
        Expression.zoom(),
        Expression.stop(WEATHER_MAP_FADE_FROM_ZOOM - MAPLIBRE_ZOOM_OFFSET, opacity),
        Expression.stop(WEATHER_MAP_FADE_TO_ZOOM - MAPLIBRE_ZOOM_OFFSET, Expression.literal(0f)),
    )

private fun WeatherMapPolygon.areaFeature(
    color: Int,
    opacity: Float,
): Feature =
    Feature
        .fromGeometry(Polygon.fromLngLats((listOf(outline) + holes).map { it.closedPoints() }))
        .also { feature ->
            feature.addStringProperty(COLOR_PROPERTY, mapLibreWeatherColor(color))
            feature.addNumberProperty(OPACITY_PROPERTY, opacity)
        }

private fun List<GeoPoint>.ringFeature(color: Int): Feature =
    Feature.fromGeometry(LineString.fromLngLats(closedPoints())).also { feature ->
        feature.addStringProperty(COLOR_PROPERTY, mapLibreWeatherColor(color))
    }

private fun WeatherMapArea.edgeFeature(): Feature = corners.ringFeature(WEATHER_MAP_EDGE_COLOR)

private fun List<GeoPoint>.closedPoints(): List<Point> {
    val ring = this + first()
    return ring.map { Point.fromLngLat(it.longitude, it.latitude) }
}

private fun mapLibreWeatherColor(color: Int): String = "#%06X".format(color and 0xFFFFFF)

/** MapLibre's zoom counts 512-pixel tiles, one level less than the 256-pixel tiles the fade is given in. */
private const val MAPLIBRE_ZOOM_OFFSET = 1f

// Not "companion-": tile overlays stay under those, and they belong above the weather.
private const val AREA_ID = "phone-weather-area"
private const val OUTLINE_ID = "phone-weather-outline"
private const val EDGE_ID = "phone-weather-edge"
private const val COLOR_PROPERTY = "weather_color"
private const val OPACITY_PROPERTY = "weather_opacity"
