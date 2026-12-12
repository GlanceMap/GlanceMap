package com.glancemap.glancemapcompanionapp.mappicker

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PointF
import android.graphics.RectF
import android.graphics.Typeface
import android.view.MotionEvent
import android.view.View
import com.glancemap.glancemapcompanionapp.mappicker.MapPickerBounds
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.Style
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

private const val ROUTING_TILE_DEGREES = 5
private const val ROUTING_TILE_EPSILON = 1e-9

internal class RoutingTileOverlay(
    context: Context,
    private val selectedTilesProvider: () -> Set<RoutingTile>,
    private val mapProvider: () -> MapLibreMap?,
) : View(context) {
    private val gridPaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xb8495057.toInt()
            style = Paint.Style.STROKE
            strokeWidth = dpFloat(1)
        }
    private val selectedFillPaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x400b7285
            style = Paint.Style.FILL
        }
    private val selectedStrokePaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xff0b7285.toInt()
            style = Paint.Style.STROKE
            strokeWidth = dpFloat(3)
        }
    private val labelPaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xff073b4c.toInt()
            textSize = 11 * resources.displayMetrics.density
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val activeMap = mapProvider()
        val selectedTiles = selectedTilesProvider()
        val visibleTiles =
            if (activeMap == null) {
                selectedTiles
            } else {
                routingTilesForVisibleMap(activeMap)
            }
        (visibleTiles + selectedTiles).forEach { tile ->
            val rect = tile.screenRect(activeMap) ?: fallbackTileRect(tile, selectedTiles)
            val selected = selectedTiles.contains(tile)
            if (selected) {
                canvas.drawRect(rect, selectedFillPaint)
                canvas.drawRect(rect, selectedStrokePaint)
            } else {
                canvas.drawRect(rect, gridPaint)
            }
            drawTileLabel(canvas, rect, tile)
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean = false

    private fun drawTileLabel(
        canvas: Canvas,
        rect: RectF,
        tile: RoutingTile,
    ) {
        if (rect.width() < dpFloat(56) || rect.height() < dpFloat(28)) return
        val baseline = rect.centerY() - (labelPaint.descent() + labelPaint.ascent()) / 2f
        canvas.drawText(tile.fileName, rect.centerX(), baseline, labelPaint)
    }

    private fun routingTilesForVisibleMap(activeMap: MapLibreMap): Set<RoutingTile> {
        if (width == 0 || height == 0) return emptySet()
        val points =
            listOf(
                activeMap.projection.fromScreenLocation(PointF(0f, 0f)),
                activeMap.projection.fromScreenLocation(PointF(width.toFloat(), 0f)),
                activeMap.projection.fromScreenLocation(PointF(0f, height.toFloat())),
                activeMap.projection.fromScreenLocation(PointF(width.toFloat(), height.toFloat())),
            )
        val west = points.minOf { it.longitude }
        val east = points.maxOf { it.longitude }
        val south = points.minOf { it.latitude }
        val north = points.maxOf { it.latitude }
        return routingTilesForBounds(
            MapPickerBounds.safe(
                west = west,
                south = south,
                east = east,
                north = north,
                minSpan = ROUTING_TILE_DEGREES.toDouble(),
            ),
            bufferTiles = 1,
        )
    }

    private fun RoutingTile.screenRect(activeMap: MapLibreMap?): RectF? {
        if (activeMap == null) return null
        val northWest = activeMap.projection.toScreenLocation(LatLng(north.toDouble(), west.toDouble()))
        val southEast = activeMap.projection.toScreenLocation(LatLng(south.toDouble(), east.toDouble()))
        return RectF(
            min(northWest.x, southEast.x),
            min(northWest.y, southEast.y),
            max(northWest.x, southEast.x),
            max(northWest.y, southEast.y),
        )
    }

    private fun fallbackTileRect(
        tile: RoutingTile,
        selectedTiles: Set<RoutingTile>,
    ): RectF {
        val orderedTiles = selectedTiles.sortedWith(compareBy<RoutingTile> { it.south }.thenBy { it.west })
        val index = orderedTiles.indexOf(tile).takeIf { it >= 0 } ?: 0
        val columns = max(1, min(2, orderedTiles.size))
        val cellWidth = width / columns.toFloat()
        val cellHeight = height / max(1, (orderedTiles.size + columns - 1) / columns).toFloat()
        val column = index % columns
        val row = index / columns
        return RectF(
            column * cellWidth + dpFloat(16),
            row * cellHeight + dpFloat(16),
            (column + 1) * cellWidth - dpFloat(16),
            (row + 1) * cellHeight - dpFloat(16),
        )
    }

    private fun dpFloat(value: Int): Float = value * resources.displayMetrics.density
}

internal data class RoutingTile(
    val west: Int,
    val south: Int,
) {
    val east: Int = west + ROUTING_TILE_DEGREES
    val north: Int = south + ROUTING_TILE_DEGREES
    val bounds: MapPickerBounds =
        MapPickerBounds(
            west = west.toDouble(),
            south = south.toDouble(),
            east = east.toDouble(),
            north = north.toDouble(),
        )
    val fileName: String = "${formatTileCoord(west, 'E', 'W')}_${formatTileCoord(south, 'N', 'S')}.rd5"

    companion object {
        fun containing(
            latitude: Double,
            longitude: Double,
        ): RoutingTile =
            RoutingTile(
                west = tileOrigin(longitude).coerceIn(-180, 175),
                south = tileOrigin(latitude).coerceIn(-85, 85),
            )
    }
}

internal fun routingTilesForBounds(
    bounds: MapPickerBounds,
    bufferTiles: Int = 0,
): Set<RoutingTile> {
    val lonStart = (tileOrigin(bounds.west) - bufferTiles * ROUTING_TILE_DEGREES).coerceAtLeast(-180)
    val lonEnd = (tileOrigin(bounds.east - ROUTING_TILE_EPSILON) + bufferTiles * ROUTING_TILE_DEGREES).coerceAtMost(175)
    val latStart = (tileOrigin(bounds.south) - bufferTiles * ROUTING_TILE_DEGREES).coerceAtLeast(-85)
    val latEnd = (tileOrigin(bounds.north - ROUTING_TILE_EPSILON) + bufferTiles * ROUTING_TILE_DEGREES).coerceAtMost(85)
    val result = linkedSetOf<RoutingTile>()
    var lat = latStart
    while (lat <= latEnd) {
        var lon = lonStart
        while (lon <= lonEnd) {
            result += RoutingTile(lon, lat)
            lon += ROUTING_TILE_DEGREES
        }
        lat += ROUTING_TILE_DEGREES
    }
    return result
}

private fun tileOrigin(coordinate: Double): Int {
    val tileIndex = floor(coordinate / ROUTING_TILE_DEGREES.toDouble()).toInt()
    return tileIndex * ROUTING_TILE_DEGREES
}

private fun formatTileCoord(
    value: Int,
    positivePrefix: Char,
    negativePrefix: Char,
): String {
    val prefix = if (value < 0) negativePrefix else positivePrefix
    return "$prefix${abs(value)}"
}
