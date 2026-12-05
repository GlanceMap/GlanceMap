package com.glancemap.glancemapcompanionapp.map.terrain

import com.glancemap.glancemapcompanionapp.map.settings.DEFAULT_PHONE_RELIEF_OVERLAY_OPACITY_PERCENT
import org.mapsforge.core.graphics.Bitmap
import org.mapsforge.core.graphics.Canvas
import org.mapsforge.core.model.BoundingBox
import org.mapsforge.core.model.Point
import org.mapsforge.core.model.Rotation
import org.mapsforge.core.util.MercatorProjection
import org.mapsforge.map.android.graphics.AndroidGraphicFactory
import org.mapsforge.map.layer.Layer
import java.util.LinkedHashMap
import java.util.concurrent.Executors
import kotlin.math.atan
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.round

private const val PHONE_RELIEF_MIN_ZOOM = 13
private const val PHONE_RELIEF_MAX_VISIBLE_TILES = 20
private const val PHONE_RELIEF_MAX_PENDING_JOBS = 32
private const val PHONE_RELIEF_CACHE_ENTRIES = 24

/** Watch-compatible slope-band relief, rendered asynchronously and only from cached bitmaps. */
internal class PhoneReliefOverlayLayer(
    private val elevation: PhoneElevationRepository,
    private val opacityPercent: Int,
) : Layer() {
    private val worker =
        Executors.newSingleThreadExecutor { runnable ->
            Thread(runnable, "phone-relief-worker").apply {
                isDaemon = true
                priority = Thread.NORM_PRIORITY - 1
            }
        }
    private val cache = LinkedHashMap<PhoneReliefTileKey, Bitmap>(PHONE_RELIEF_CACHE_ENTRIES, 0.75f, true)
    private val pending = mutableSetOf<PhoneReliefTileKey>()

    @Volatile private var destroyed = false

    override fun draw(
        boundingBox: BoundingBox,
        zoomLevel: Byte,
        canvas: Canvas,
        topLeftPoint: Point,
        rotation: Rotation,
    ) {
        if (destroyed || zoomLevel.toInt() < PHONE_RELIEF_MIN_ZOOM) return
        val tileSize = displayModel?.tileSize ?: return
        phoneVisibleReliefTiles(boundingBox, zoomLevel, tileSize, topLeftPoint)
            .take(PHONE_RELIEF_MAX_VISIBLE_TILES)
            .forEach { tile ->
                val bitmap = synchronized(cache) { cache[tile.key] }
                if (bitmap != null && !bitmap.isDestroyed) {
                    canvas.drawBitmap(bitmap, 0, 0, tileSize, tileSize, tile.left, tile.top, tile.right, tile.bottom)
                } else {
                    schedule(tile.key)
                }
            }
    }

    override fun onDestroy() {
        if (destroyed) return
        destroyed = true
        worker.shutdownNow()
        synchronized(cache) {
            cache.values.forEach { bitmap -> bitmap.decrementRefCount() }
            cache.clear()
            pending.clear()
        }
        super.onDestroy()
    }

    private fun schedule(key: PhoneReliefTileKey) {
        synchronized(pending) {
            if (!pending.add(key)) return
            if (pending.size > PHONE_RELIEF_MAX_PENDING_JOBS) {
                pending.remove(key)
                return
            }
        }
        worker.execute {
            val result = runCatching { buildTile(key) }.getOrNull()
            synchronized(pending) { pending.remove(key) }
            if (destroyed) {
                result?.decrementRefCount()
                return@execute
            }
            synchronized(cache) {
                cache.remove(key)?.decrementRefCount()
                if (result != null) {
                    cache[key] = result
                    while (cache.size > PHONE_RELIEF_CACHE_ENTRIES) {
                        cache.remove(cache.keys.first())?.decrementRefCount()
                    }
                }
            }
            requestRedraw()
        }
    }

    private fun buildTile(key: PhoneReliefTileKey): Bitmap? {
        val step =
            when {
                key.zoom >= 17 -> 2
                key.zoom >= 15 -> 4
                else -> 8
            }
        val mapSize = MercatorProjection.getMapSize(key.zoom.toByte(), key.tileSize)
        val pixels = IntArray(key.tileSize * key.tileSize)
        var colored = false
        var y = 0
        while (y < key.tileSize) {
            val height = min(step, key.tileSize - y)
            var x = 0
            while (x < key.tileSize) {
                val width = min(step, key.tileSize - x)
                val worldX = key.tileX * key.tileSize + x + width * 0.5
                val worldY = key.tileY * key.tileSize + y + height * 0.5
                val longitude =
                    MercatorProjection.pixelXToLongitude(
                        wrapPhonePixelX(worldX, mapSize.toDouble()),
                        mapSize,
                    )
                val latitude =
                    MercatorProjection.pixelYToLatitude(
                        worldY.coerceIn(0.0, mapSize.toDouble()),
                        mapSize,
                    )
                val color = phoneReliefColor(elevation, latitude, longitude, opacityPercent)
                if (color != 0) colored = true
                for (row in y until y + height) {
                    pixels.fill(color, row * key.tileSize + x, row * key.tileSize + x + width)
                }
                x += step
            }
            y += step
        }
        if (!colored) return null
        val bitmap = AndroidGraphicFactory.INSTANCE.createBitmap(key.tileSize, key.tileSize, true)
        AndroidGraphicFactory.getBitmap(bitmap).setPixels(pixels, 0, key.tileSize, 0, 0, key.tileSize, key.tileSize)
        return bitmap
    }
}

private data class PhoneReliefTileKey(
    val zoom: Int,
    val tileX: Long,
    val tileY: Long,
    val tileSize: Int,
)

private data class PhoneVisibleReliefTile(
    val key: PhoneReliefTileKey,
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int,
)

private fun phoneVisibleReliefTiles(
    boundingBox: BoundingBox,
    zoomLevel: Byte,
    tileSize: Int,
    topLeftPoint: Point,
): List<PhoneVisibleReliefTile> {
    val mapSize = MercatorProjection.getMapSize(zoomLevel, tileSize)
    val leftPixel = MercatorProjection.longitudeToPixelX(boundingBox.minLongitude, mapSize)
    var rightPixel = MercatorProjection.longitudeToPixelX(boundingBox.maxLongitude, mapSize)
    if (rightPixel < leftPixel) rightPixel += mapSize
    val topPixel = MercatorProjection.latitudeToPixelY(boundingBox.maxLatitude, mapSize)
    val bottomPixel = MercatorProjection.latitudeToPixelY(boundingBox.minLatitude, mapSize)
    val tileCount = (mapSize / tileSize.toLong()).coerceAtLeast(1L)
    val startX = floor(leftPixel / tileSize).toLong()
    val endX = ceil(rightPixel / tileSize).toLong() - 1L
    val startY = floor(topPixel / tileSize).toLong().coerceIn(0L, tileCount - 1L)
    val endY = (ceil(bottomPixel / tileSize).toLong() - 1L).coerceIn(0L, tileCount - 1L)
    if (endX < startX || endY < startY) return emptyList()
    return buildList {
        for (tileY in startY..endY) {
            for (tileX in startX..endX) {
                val wrappedX = Math.floorMod(tileX, tileCount)
                val left = round(tileX * tileSize - topLeftPoint.x).toInt()
                val top = round(tileY * tileSize - topLeftPoint.y).toInt()
                add(
                    PhoneVisibleReliefTile(
                        key = PhoneReliefTileKey(zoomLevel.toInt(), wrappedX, tileY, tileSize),
                        left = left,
                        top = top,
                        right = left + tileSize,
                        bottom = top + tileSize,
                    ),
                )
            }
        }
    }
}

@Suppress("LongMethod", "ReturnCount") // Relief color sampling keeps the four-neighbor slope calculation together.
internal fun phoneReliefColor(
    elevation: PhoneElevationRepository,
    latitude: Double,
    longitude: Double,
    opacityPercent: Int = DEFAULT_PHONE_RELIEF_OVERLAY_OPACITY_PERCENT,
): Int {
    val base =
        elevation.loadTile(
            floor(latitude).toInt(),
            floor(longitude).toInt(),
        ) ?: return 0
    val latTile = floor(latitude).toInt()
    val lonTile = floor(longitude).toInt()
    val epsilon = 1.0 / max(base.axisLength, 1200).toDouble()
    val north =
        elevation.elevationAtUsingTile(
            base,
            latTile,
            lonTile,
            latitude + epsilon,
            longitude,
        ) ?: return 0
    val south =
        elevation.elevationAtUsingTile(
            base,
            latTile,
            lonTile,
            latitude - epsilon,
            longitude,
        ) ?: return 0
    val east =
        elevation.elevationAtUsingTile(
            base,
            latTile,
            lonTile,
            latitude,
            longitude + epsilon,
        ) ?: return 0
    val west =
        elevation.elevationAtUsingTile(
            base,
            latTile,
            lonTile,
            latitude,
            longitude - epsilon,
        ) ?: return 0
    val latitudeRadians = Math.toRadians(latitude)
    val metersPerLatitudeDegree = 111132.954 - 559.822 * cos(2 * latitudeRadians) + 1.175 * cos(4 * latitudeRadians)
    val metersPerLongitudeDegree = max(1.0, 111320.0 * cos(latitudeRadians))
    val dx = max(0.5, epsilon * metersPerLongitudeDegree)
    val dy = max(0.5, epsilon * metersPerLatitudeDegree)
    val slopeDegrees = Math.toDegrees(atan(hypot((east - west) / (2.0 * dx), (south - north) / (2.0 * dy))))
    val alpha =
        when {
            slopeDegrees < 15.0 -> 0
            slopeDegrees < 22.0 -> 96
            slopeDegrees < 29.0 -> 116
            slopeDegrees < 36.0 -> 148
            slopeDegrees < 43.0 -> 164
            else -> 180
        }
    val adjustedAlpha = (alpha * opacityPercent.coerceIn(0, 100) / 100f).toInt()
    return (adjustedAlpha shl 24) or
        (246 shl 16) or
        ((max(0.0, 239.0 - (slopeDegrees - 15.0) * 7.0).toInt().coerceIn(61, 239)) shl 8)
}

private fun wrapPhonePixelX(
    pixel: Double,
    mapSize: Double,
): Double {
    val wrapped = pixel % mapSize
    return if (wrapped < 0.0) wrapped + mapSize else wrapped
}
