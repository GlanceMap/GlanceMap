package com.glancemap.glancemapcompanionapp.map.mapsforge

import com.glancemap.glancemapcompanionapp.map.terrain.PhoneReliefOverlayLayer
import com.glancemap.glancemapcompanionapp.map.weather.WEATHER_MAP_EDGE_COLOR
import com.glancemap.glancemapcompanionapp.map.weather.WEATHER_MAP_EDGE_OPACITY
import com.glancemap.glancemapcompanionapp.map.weather.WEATHER_MAP_EDGE_WIDTH_DP
import com.glancemap.glancemapcompanionapp.map.weather.WEATHER_MAP_OUTLINE_OPACITY
import com.glancemap.glancemapcompanionapp.map.weather.WEATHER_MAP_OUTLINE_WIDTH_DP
import com.glancemap.glancemapcompanionapp.map.weather.WeatherMapShape
import com.glancemap.glancemapcompanionapp.map.weather.WeatherMapShapes
import com.glancemap.glancemapcompanionapp.map.weather.areaColor
import com.glancemap.glancemapcompanionapp.map.weather.areaOpacity
import com.glancemap.glancemapcompanionapp.map.weather.hasOutline
import com.glancemap.glancemapcompanionapp.map.weather.weatherMapVisibility
import com.glancemap.glancemapcompanionapp.map.weather.withOpacity
import com.glancemap.trailcore.geo.GeoPoint
import org.mapsforge.core.graphics.Canvas
import org.mapsforge.core.graphics.FillRule
import org.mapsforge.core.graphics.GraphicFactory
import org.mapsforge.core.graphics.Paint
import org.mapsforge.core.graphics.Path
import org.mapsforge.core.graphics.Style
import org.mapsforge.core.model.BoundingBox
import org.mapsforge.core.model.Point
import org.mapsforge.core.model.Rotation
import org.mapsforge.core.util.MercatorProjection
import org.mapsforge.map.android.graphics.AndroidGraphicFactory
import org.mapsforge.map.android.view.MapView
import org.mapsforge.map.layer.Layer
import org.mapsforge.map.layer.Layers
import org.mapsforge.map.layer.TileLayer

/** The weather on one offline map: above the base map and its relief, under the GPX lines and every marker. */
internal class PhoneWeatherLayerHolder(
    private val mapView: MapView,
) {
    private var layer: PhoneWeatherOverlayLayer? = null
    var shapes: WeatherMapShapes? = null
        private set

    fun show(
        layers: Layers,
        weather: WeatherMapShapes?,
    ) {
        if (weather == shapes) return
        // Replacing the areas while the time slider moves needs one redraw, not two.
        layer?.let { layers.remove(it, weather == null) }
        layer =
            weather?.let {
                PhoneWeatherOverlayLayer(AndroidGraphicFactory.INSTANCE, it, mapView.resources.displayMetrics.density)
            }
        layer?.let { layers.add(phoneWeatherLayerIndex(layers.getLayers()), it) }
        shapes = weather
    }
}

/** Above the base map with its hillshade and slope, and No map's blank base; under separate names and tile overlays. */
internal fun phoneWeatherLayerIndex(layers: List<Layer>): Int =
    layers.indexOfLast { layer ->
        (layer is TileLayer<*> && layer !is PhoneTileOverlayDownloadLayer) ||
            layer is PhoneReliefOverlayLayer ||
            layer is PhoneMapsforgeBlankLayer
    } + 1

/**
 * Rain, snow and storm areas on an offline map. The shapes are outlines, not tiles, so they stay sharp at every zoom
 * and need no cache; their places on the world map are worked out once and only scaled while drawing.
 */
internal class PhoneWeatherOverlayLayer(
    private val graphicFactory: GraphicFactory,
    shapes: WeatherMapShapes,
    private val density: Float,
) : Layer() {
    private val areas = shapes.shapes.map(::WorldShape)
    private val edge = WorldRing(shapes.area.corners)

    override fun draw(
        boundingBox: BoundingBox,
        zoomLevel: Byte,
        canvas: Canvas,
        topLeftPoint: Point,
        rotation: Rotation,
    ) {
        val visibility = weatherMapVisibility(zoomLevel.toFloat())
        val tileSize = displayModel?.tileSize ?: return
        if (visibility <= 0f) return
        val frame = Frame(MercatorProjection.getMapSize(zoomLevel, tileSize).toDouble(), topLeftPoint)
        areas.forEach { area ->
            val path = graphicFactory.createPath()
            // Holes are rings inside the outline: with this rule they stay empty.
            path.setFillRule(FillRule.EVEN_ODD)
            area.rings.forEach { ring -> path.add(ring, frame) }
            val opacity = area.shape.level.areaOpacity * visibility
            canvas.drawPath(
                path,
                fill(
                    area.shape.kind.areaColor
                        .withOpacity(opacity),
                ),
            )
            if (area.shape.hasOutline) {
                val color =
                    area.shape.kind.areaColor
                        .withOpacity(WEATHER_MAP_OUTLINE_OPACITY * visibility)
                canvas.drawPath(path, stroke(color, WEATHER_MAP_OUTLINE_WIDTH_DP))
            }
        }
        val edgePath = graphicFactory.createPath()
        edgePath.add(edge, frame)
        val edgeColor = WEATHER_MAP_EDGE_COLOR.withOpacity(WEATHER_MAP_EDGE_OPACITY * visibility)
        canvas.drawPath(edgePath, stroke(edgeColor, WEATHER_MAP_EDGE_WIDTH_DP))
    }

    private fun fill(color: Int): Paint =
        graphicFactory.createPaint().apply {
            setColor(color)
            setStyle(Style.FILL)
        }

    private fun stroke(
        color: Int,
        widthDp: Float,
    ): Paint =
        graphicFactory.createPaint().apply {
            setColor(color)
            setStyle(Style.STROKE)
            setStrokeWidth(widthDp * density)
        }

    private fun Path.add(
        ring: WorldRing,
        frame: Frame,
    ) {
        ring.x.indices.forEach { index ->
            val x = (ring.x[index] * frame.mapSize - frame.topLeft.x).toFloat()
            val y = (ring.y[index] * frame.mapSize - frame.topLeft.y).toFloat()
            if (index == 0) moveTo(x, y) else lineTo(x, y)
        }
        close()
    }

    private class Frame(
        val mapSize: Double,
        val topLeft: Point,
    )

    private class WorldShape(
        val shape: WeatherMapShape,
    ) {
        val rings = shape.polygons.flatMap { listOf(it.outline) + it.holes }.map(::WorldRing)
    }

    /** A closed ring as shares of the world map's width and height. */
    private class WorldRing(
        points: List<GeoPoint>,
    ) {
        val x = DoubleArray(points.size) { MercatorProjection.longitudeToPixelX(points[it].longitude, WORLD) / WORLD }
        val y = DoubleArray(points.size) { MercatorProjection.latitudeToPixelY(points[it].latitude, WORLD) / WORLD }
    }

    private companion object {
        const val WORLD = 1L shl 40
    }
}
