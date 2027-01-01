package com.glancemap.glancemapcompanionapp.map.mapsforge

import android.graphics.Color
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapCameraSnapshot
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineThemeCatalog
import org.mapsforge.core.graphics.Canvas
import org.mapsforge.core.model.BoundingBox
import org.mapsforge.core.model.Point
import org.mapsforge.core.model.Rotation
import org.mapsforge.map.android.view.MapView
import org.mapsforge.map.layer.Layer
import org.mapsforge.map.layer.Layers

/** The base identity of No map: a fixed key, so theme changes never reload anything. */
internal val PHONE_MAPSFORGE_NO_MAP_IDENTITY =
    PhoneMapsforgeBaseLayerIdentity("no-map", PhoneOfflineThemeCatalog.defaultConfig)

/** The whole Web Mercator world: every location is "inside" No map, so follow and centring always work. */
internal val PHONE_MAPSFORGE_NO_MAP_BOUNDS = BoundingBox(-85.05112877, -180.0, 85.05112877, 180.0)

/** Overlays need no map data, so No map allows the full zoom range and the map settings set the limits. */
internal const val PHONE_MAPSFORGE_NO_MAP_ZOOM_MIN: Byte = 0
internal const val PHONE_MAPSFORGE_NO_MAP_ZOOM_MAX: Byte = 22

/** The No map background: plain black, drawn by the frame buffer behind the overlays. */
internal const val PHONE_MAPSFORGE_NO_MAP_BACKGROUND = Color.BLACK

/**
 * The base of the No map choice: an empty layer in the base map's place, so GPX tracks, slopes and the other
 * overlays keep their usual order, over a black background. It opens no map file, renders no tiles and keeps no
 * tile cache.
 */
internal class PhoneMapsforgeBlankBase(
    private val mapView: MapView,
) {
    private var restoreBackground: Int? = null

    var layer: Layer? = null
        private set

    val isAttached: Boolean
        get() = layer != null

    val bounds: BoundingBox?
        get() = PHONE_MAPSFORGE_NO_MAP_BOUNDS.takeIf { isAttached }

    val zoomMin: Byte?
        get() = PHONE_MAPSFORGE_NO_MAP_ZOOM_MIN.takeIf { isAttached }

    val zoomMax: Byte?
        get() = PHONE_MAPSFORGE_NO_MAP_ZOOM_MAX.takeIf { isAttached }

    /** The terrain layers' anchor; No map has no map file, so only the relief overlay can be drawn. */
    val terrainBase: PhoneMapsforgeTerrainBase?
        get() = layer?.let { PhoneMapsforgeTerrainBase(sourceFile = null, PHONE_MAPSFORGE_NO_MAP_BOUNDS, it) }

    /** Takes the bottom of [layers] and keeps the shown camera, as moving to another map does. */
    fun attach(
        layers: Layers,
        initialCamera: PhoneMapCameraSnapshot,
    ) {
        if (isAttached) return
        val displayModel = mapView.model.displayModel
        restoreBackground = displayModel.backgroundColor
        displayModel.backgroundColor = PHONE_MAPSFORGE_NO_MAP_BACKGROUND
        val blank = PhoneMapsforgeBlankLayer()
        layers.add(0, blank)
        layer = blank
        val position = mapView.model.mapViewPosition
        val density = mapView.resources.displayMetrics.density
        position.setZoomLevelRange(PHONE_MAPSFORGE_NO_MAP_ZOOM_MIN, PHONE_MAPSFORGE_NO_MAP_ZOOM_MAX)
        position.setMapPosition(
            initialCamera.toRendererMapPosition(
                mapsforgeTileSizePx = displayModel.tileSize.toDouble(),
                mapLibrePixelRatio = density.toDouble(),
                rotation = mapView.mapRotation,
            ),
            false,
        )
    }

    fun detach(layers: Layers) {
        val attached = layer ?: return
        layers.remove(attached)
        layer = null
        restoreBackground?.let { mapView.model.displayModel.backgroundColor = it }
        restoreBackground = null
    }
}

/** Draws nothing: the frame buffer's black background shows through. */
internal class PhoneMapsforgeBlankLayer : Layer() {
    override fun draw(
        boundingBox: BoundingBox,
        zoomLevel: Byte,
        canvas: Canvas,
        topLeftPoint: Point,
        rotation: Rotation,
    ) = Unit
}
