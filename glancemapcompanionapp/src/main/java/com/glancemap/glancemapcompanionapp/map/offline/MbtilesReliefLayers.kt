package com.glancemap.glancemapcompanionapp.map.offline

import com.glancemap.glancemapcompanionapp.map.maplibre.phoneMapHillshadeColor
import com.glancemap.glancemapcompanionapp.map.maplibre.phoneMapLibreRasterOpacity
import com.glancemap.glancemapcompanionapp.map.terrain.CONTOUR_LABEL_MIN_ZOOM
import com.glancemap.glancemapcompanionapp.map.terrain.CONTOUR_MAX_ZOOM
import com.glancemap.glancemapcompanionapp.map.terrain.CONTOUR_MIN_ZOOM
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.HillshadeLayer
import org.maplibre.android.style.layers.Layer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.CustomGeometrySource
import org.maplibre.android.style.sources.CustomGeometrySourceOptions
import org.maplibre.android.style.sources.RasterDemSource
import org.maplibre.android.style.sources.TileSet
import java.util.concurrent.atomic.AtomicInteger

private const val CONTOUR_SOURCE_PREFIX = "mbtiles-contours-"
private const val CONTOUR_LINES = "mbtiles-contour-lines"
private const val CONTOUR_INDEX_LINES = "mbtiles-contour-index-lines"
private const val CONTOUR_LABELS = "mbtiles-contour-labels"
private const val HILLSHADE_SOURCE_PREFIX = "mbtiles-local-dem-"
private const val HILLSHADE_LAYER_PREFIX = "mbtiles-local-hillshade-"

private const val CONTOUR_COLOR = "#a0662f"
private const val CONTOUR_LABEL_COLOR = "#87501f"
private const val CONTOUR_LABEL_HALO = "#f4f1ec"
private const val CONTOUR_OPACITY = 0.5f
private const val CONTOUR_INDEX_OPACITY = 0.75f
private const val CONTOUR_FONT = "NotoSans-Regular"

/**
 * Where relief goes in the bundled OpenMapTiles style: above land cover and land use, below waterways, water,
 * roads and every label. Any other style puts it under its first label.
 */
private fun Style.reliefAnchorId(): String? {
    val anchor = layers.firstOrNull { it.id.startsWith("waterway") || it is SymbolLayer }
    return anchor?.id
}

private fun Style.firstLabelId(): String? {
    val label = layers.firstOrNull { it is SymbolLayer && !it.id.startsWith("mbtiles-") }
    return label?.id
}

private fun Style.addBelow(
    layer: Layer,
    anchor: String?,
) {
    if (anchor == null) addLayer(layer) else addLayerBelow(layer, anchor)
}

/**
 * Adds the contour source and layers, or removes them when [provider] is null; [opacity] is the A/B blend. The
 * source id carries [dataKey], so contours traced from older DEM files are replaced, not kept.
 */
internal fun Style.setMbtilesContours(
    dataKey: String,
    provider: MbtilesContourProvider?,
    opacity: Float,
) {
    val sourceId = CONTOUR_SOURCE_PREFIX + dataKey
    if (provider == null || getSource(sourceId) == null) {
        listOf(CONTOUR_LABELS, CONTOUR_INDEX_LINES, CONTOUR_LINES).forEach { removeLayer(it) }
        sources.filter { it.id.startsWith(CONTOUR_SOURCE_PREFIX) }.forEach { removeSource(it) }
    }
    if (provider == null) return
    if (getSource(sourceId) == null) {
        val options =
            CustomGeometrySourceOptions()
                .withMinZoom(CONTOUR_MIN_ZOOM)
                .withMaxZoom(CONTOUR_MAX_ZOOM)
                .withClip(true)
        addSource(CustomGeometrySource(sourceId, options, provider))
        val anchor = reliefAnchorId()
        addBelow(contourLineLayer(CONTOUR_LINES, sourceId, index = false), anchor)
        addBelow(contourLineLayer(CONTOUR_INDEX_LINES, sourceId, index = true), anchor)
        addBelow(contourLabelLayer(sourceId), firstLabelId())
    }
    val alpha = phoneMapLibreRasterOpacity(opacity)
    (getLayer(CONTOUR_LINES) as? LineLayer)?.setProperties(PropertyFactory.lineOpacity(CONTOUR_OPACITY * alpha))
    (getLayer(CONTOUR_INDEX_LINES) as? LineLayer)
        ?.setProperties(PropertyFactory.lineOpacity(CONTOUR_INDEX_OPACITY * alpha))
    (getLayer(CONTOUR_LABELS) as? SymbolLayer)?.setProperties(PropertyFactory.textOpacity(alpha))
}

private fun contourLineLayer(
    id: String,
    sourceId: String,
    index: Boolean,
): LineLayer =
    LineLayer(id, sourceId).apply {
        setFilter(Expression.eq(Expression.get(CONTOUR_INDEX_PROPERTY), Expression.literal(index)))
        val widths = if (index) listOf(0.9f, 1.8f) else listOf(0.5f, 1.0f)
        setProperties(
            PropertyFactory.lineColor(CONTOUR_COLOR),
            PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
            PropertyFactory.lineWidth(
                Expression.interpolate(
                    Expression.linear(),
                    Expression.zoom(),
                    Expression.stop(CONTOUR_MIN_ZOOM, widths[0]),
                    Expression.stop(CONTOUR_MAX_ZOOM + 2, widths[1]),
                ),
            ),
        )
    }

/** Index elevations along their line, behind every other label so place and road names win any overlap. */
private fun contourLabelLayer(sourceId: String): SymbolLayer =
    SymbolLayer(CONTOUR_LABELS, sourceId).apply {
        minZoom = CONTOUR_LABEL_MIN_ZOOM.toFloat()
        setFilter(Expression.eq(Expression.get(CONTOUR_INDEX_PROPERTY), Expression.literal(true)))
        setProperties(
            PropertyFactory.symbolPlacement(Property.SYMBOL_PLACEMENT_LINE),
            PropertyFactory.symbolSpacing(CONTOUR_LABEL_SPACING),
            PropertyFactory.textField(Expression.toString(Expression.get(CONTOUR_ELEVATION_PROPERTY))),
            PropertyFactory.textFont(arrayOf(CONTOUR_FONT)),
            PropertyFactory.textSize(CONTOUR_LABEL_SIZE),
            PropertyFactory.textColor(CONTOUR_LABEL_COLOR),
            PropertyFactory.textHaloColor(CONTOUR_LABEL_HALO),
            PropertyFactory.textHaloWidth(1.2f),
            PropertyFactory.textPadding(4f),
        )
    }

/**
 * The local hillshade. MapLibre never asks again for a `file://` tile it found missing, so a refresh adds a new
 * source and layer, keeps them transparent while their tiles load, and swaps them in when the map is idle.
 */
internal class MbtilesHillshadeLayers {
    // Layer numbers are unique in the process, so a late callback of a replaced holder finds none of its own.
    private var shown = HILLSHADE_EPOCHS.incrementAndGet()
    private var pending: Int? = null

    /** Draws the current layer, replacing any other local hillshade, such as one drawn from older DEM files. */
    fun apply(
        style: Style,
        tiles: MbtilesHillshadeTiles,
        opacity: Float,
    ) {
        if (style.getLayer(HILLSHADE_LAYER_PREFIX + shown) == null) {
            style.removeMbtilesHillshade()
            pending = null
            add(style, tiles, shown, below = style.getLayer(CONTOUR_LINES)?.id ?: style.reliefAnchorId())
        }
        paint(style, shown, opacity)
    }

    /** Adds the next layer transparent under the shown one; [finish] swaps it in once its tiles have loaded. */
    fun beginRefresh(
        style: Style,
        tiles: MbtilesHillshadeTiles,
    ) {
        pending?.let { remove(style, it) }
        val next = HILLSHADE_EPOCHS.incrementAndGet()
        add(style, tiles, next, below = HILLSHADE_LAYER_PREFIX + shown)
        pending = next
    }

    fun finish(
        style: Style,
        opacity: Float,
    ) {
        val next = pending ?: return
        pending = null
        if (style.getLayer(HILLSHADE_LAYER_PREFIX + next) == null) return
        paint(style, next, opacity)
        remove(style, shown)
        shown = next
    }

    private fun add(
        style: Style,
        tiles: MbtilesHillshadeTiles,
        epoch: Int,
        below: String?,
    ) {
        val tileSet =
            TileSet("2.2.0", tiles.tileUrl).apply {
                encoding = "terrarium"
                minZoom = MBTILES_HILLSHADE_MIN_ZOOM.toFloat()
                maxZoom = tiles.maxZoom.toFloat()
            }
        style.addSource(RasterDemSource(HILLSHADE_SOURCE_PREFIX + epoch, tileSet, TERRARIUM_SOURCE_TILE_SIZE))
        val layer = HillshadeLayer(HILLSHADE_LAYER_PREFIX + epoch, HILLSHADE_SOURCE_PREFIX + epoch)
        style.addBelow(layer, below?.takeIf { style.getLayer(it) != null } ?: style.reliefAnchorId())
        paint(style, epoch, opacity = 0f)
    }

    /** The online hillshade's look (`MapLibreHillshade.kt`); hillshade has no opacity, so the colours carry it. */
    private fun paint(
        style: Style,
        epoch: Int,
        opacity: Float,
    ) {
        (style.getLayer(HILLSHADE_LAYER_PREFIX + epoch) as? HillshadeLayer)?.setProperties(
            PropertyFactory.hillshadeExaggeration(HILLSHADE_EXAGGERATION),
            PropertyFactory.hillshadeShadowColor(arrayOf(phoneMapHillshadeColor("0, 0, 0", opacity))),
            PropertyFactory.hillshadeHighlightColor(arrayOf(phoneMapHillshadeColor("255, 255, 255", opacity))),
            PropertyFactory.hillshadeAccentColor(phoneMapHillshadeColor("0, 0, 0", 0f)),
        )
    }

    private fun remove(
        style: Style,
        epoch: Int,
    ) {
        style.removeLayer(HILLSHADE_LAYER_PREFIX + epoch)
        style.removeSource(HILLSHADE_SOURCE_PREFIX + epoch)
    }
}

/** Removes every local hillshade layer and source. */
internal fun Style.removeMbtilesHillshade() {
    layers.filter { it.id.startsWith(HILLSHADE_LAYER_PREFIX) }.forEach { removeLayer(it) }
    sources.filter { it.id.startsWith(HILLSHADE_SOURCE_PREFIX) }.forEach { removeSource(it) }
}

private val HILLSHADE_EPOCHS = AtomicInteger()

private const val CONTOUR_LABEL_SPACING = 320f
private const val CONTOUR_LABEL_SIZE = 11f
private const val HILLSHADE_EXAGGERATION = 0.35f
private const val TERRARIUM_SOURCE_TILE_SIZE = 256
