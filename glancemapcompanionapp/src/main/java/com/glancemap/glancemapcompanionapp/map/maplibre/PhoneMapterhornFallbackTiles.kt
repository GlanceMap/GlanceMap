package com.glancemap.glancemapcompanionapp.map.maplibre

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.glancemap.glancemapcompanionapp.diagnostics.PhoneDebugCapture
import com.glancemap.glancemapcompanionapp.map.terrain.PhoneMapterhornMissingTiles
import com.glancemap.glancemapcompanionapp.map.terrain.PhoneOnlineDemTileId
import com.glancemap.glancemapcompanionapp.map.terrain.phoneTerrariumElevation
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import java.io.ByteArrayOutputStream
import kotlin.math.floor
import kotlin.math.roundToInt

private typealias ParentTileEntry = MutableMap.MutableEntry<PhoneOnlineDemTileId, FloatArray>

/** Mapterhorn covers every area to this zoom; finer tiles exist only where high-resolution data does. */
internal const val PHONE_MAPTERHORN_GLOBAL_ZOOM = 12

private const val MAPTERHORN_HOST = "tiles.mapterhorn.com"
private val MAPTERHORN_TILE_PATH = Regex("""/(\d{1,2})/(\d{1,7})/(\d{1,7})\.webp""")

/** Decoded parent tiles, 1 MB each, so the many children of one coarse tile download and decode it once. */
private const val PARENT_TILE_CACHE_ENTRIES = 4

/**
 * Lets the hillshade and slope sources ask for Mapterhorn tiles up to its finest zoom. MapLibre leaves a hole
 * where a tile answers 404 instead of enlarging a coarser one, so a missing tile finer than zoom 12 is answered here
 * from the nearest coarser tile the server has: its quarter (or smaller part) is resampled to a full tile and
 * returned as a Terrarium PNG. Missing tiles are remembered, so later requests under them go straight to the
 * coarser tile.
 */
internal object PhoneMapterhornFallbackTiles : Interceptor {
    private val missing = PhoneMapterhornMissingTiles()
    private val parents =
        object : LinkedHashMap<PhoneOnlineDemTileId, FloatArray>(PARENT_TILE_CACHE_ENTRIES, 0.75f, true) {
            override fun removeEldestEntry(eldest: ParentTileEntry?): Boolean {
                val full = size > PARENT_TILE_CACHE_ENTRIES
                return full
            }
        }

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val tile =
            phoneMapterhornTilePath(request.url.host, request.url.encodedPath)
                ?.takeIf { it.zoom > PHONE_MAPTERHORN_GLOBAL_ZOOM }
        // A tile under one known to be missing goes straight to the coarser tile.
        val direct = if (tile == null || missing.startTile(tile) == tile) chain.proceed(request) else null
        return when {
            tile == null -> checkNotNull(direct)
            direct != null && direct.code != HTTP_NOT_FOUND -> direct
            else -> {
                if (direct != null) {
                    direct.close()
                    missing.markMissing(tile)
                }
                fallbackResponse(chain, tile)
            }
        }
    }

    private fun fallbackResponse(
        chain: Interceptor.Chain,
        tile: PhoneOnlineDemTileId,
    ): Response {
        val request = chain.request()
        var next = missing.startTile(tile).let { if (it == tile) tile.parent() else it }
        var result: Response? = null
        while (next != null && result == null) {
            val source: PhoneOnlineDemTileId = next
            val cached = cachedParent(source)
            if (cached != null) {
                result = resampledResponse(request, tile, source, cached)
                continue
            }
            val response = chain.proceed(request.newBuilder().url(source.url()).build())
            if (response.code == HTTP_NOT_FOUND && source.zoom > PHONE_MAPTERHORN_GLOBAL_ZOOM) {
                response.close()
                missing.markMissing(source)
                next = source.parent()
            } else {
                result = sourceResponse(request, tile, source, response)
            }
        }
        return result ?: notFound(request)
    }

    /** [tile] resampled from the coarser [source] tile's [response], or the response itself when it failed. */
    private fun sourceResponse(
        request: Request,
        tile: PhoneOnlineDemTileId,
        source: PhoneOnlineDemTileId,
        response: Response,
    ): Response {
        if (!response.isSuccessful) return response
        val heights = response.use { decodeHeights(it.body.bytes()) }
        heights?.let { synchronized(parents) { parents[source] = it } }
        return heights?.let { resampledResponse(request, tile, source, it) } ?: notFound(request)
    }

    private fun cachedParent(id: PhoneOnlineDemTileId): FloatArray? = synchronized(parents) { parents[id] }

    private fun resampledResponse(
        request: Request,
        tile: PhoneOnlineDemTileId,
        source: PhoneOnlineDemTileId,
        heights: FloatArray,
    ): Response {
        val levels = tile.zoom - source.zoom
        val child =
            phoneMapterhornChildHeights(
                heights,
                PHONE_MAPTERHORN_TILE_SIZE,
                levels,
                tile.x - (source.x shl levels),
                tile.y - (source.y shl levels),
            )
        PhoneDebugCapture.log("PhoneOnlineDem", "event=tile_fallback zoom=${tile.zoom} source=${source.zoom}")
        return Response
            .Builder()
            .request(request)
            .protocol(Protocol.HTTP_1_1)
            .code(200)
            .message("Resampled from zoom ${source.zoom}")
            .body(pngOf(phoneTerrariumPixels(child), PHONE_MAPTERHORN_TILE_SIZE).toResponseBody(PNG))
            .build()
    }

    private fun decodeHeights(encoded: ByteArray): FloatArray? {
        val bitmap = BitmapFactory.decodeByteArray(encoded, 0, encoded.size) ?: return null
        val size = PHONE_MAPTERHORN_TILE_SIZE
        val argb =
            IntArray(size * size).takeIf { bitmap.width == size && bitmap.height == size }?.also {
                bitmap.getPixels(it, 0, size, 0, 0, size, size)
            }
        bitmap.recycle()
        return argb?.let { pixels ->
            FloatArray(pixels.size) { index -> phoneTerrariumElevation(pixels[index])?.toFloat() ?: Float.NaN }
        }
    }

    private fun pngOf(
        pixels: IntArray,
        size: Int,
    ): ByteArray {
        val bitmap = Bitmap.createBitmap(pixels, size, size, Bitmap.Config.ARGB_8888)
        return ByteArrayOutputStream().use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            bitmap.recycle()
            out.toByteArray()
        }
    }

    private fun notFound(request: Request): Response =
        Response
            .Builder()
            .request(request)
            .protocol(Protocol.HTTP_1_1)
            .code(HTTP_NOT_FOUND)
            .message("No elevation tile")
            .body(ByteArray(0).toResponseBody(null))
            .build()

    private const val HTTP_NOT_FOUND = 404
    private val PNG = "image/png".toMediaType()
}

/** The tile of a Mapterhorn elevation URL, or null for any other request. */
internal fun phoneMapterhornTilePath(
    host: String,
    path: String,
): PhoneOnlineDemTileId? {
    val match = MAPTERHORN_TILE_PATH.matchEntire(path)?.takeIf { host == MAPTERHORN_HOST } ?: return null
    val (z, x, y) = match.destructured
    return PhoneOnlineDemTileId(z.toInt(), x.toInt(), y.toInt())
}

/**
 * The heights of the tile [levels] zooms finer than a [size]² [parent] tile at offset ([childX], [childY]) inside
 * it, resampled bilinearly between parent pixel centres. NaN parent pixels are left out of the weighting; a child
 * pixel with no valid neighbour stays NaN. The parent's edge pixels are repeated outwards.
 */
internal fun phoneMapterhornChildHeights(
    parent: FloatArray,
    size: Int,
    levels: Int,
    childX: Int,
    childY: Int,
): FloatArray {
    require(parent.size == size * size && levels >= 0)
    val scale = 1 shl levels
    require(childX in 0 until scale && childY in 0 until scale)
    val child = FloatArray(size * size)
    for (row in 0 until size) {
        val y = ((childY * size + row + 0.5) / scale - 0.5).coerceIn(0.0, size - 1.0)
        val top = floor(y).toInt().coerceAtMost(size - 2).coerceAtLeast(0)
        val fy = (y - top).toFloat()
        for (column in 0 until size) {
            val x = ((childX * size + column + 0.5) / scale - 0.5).coerceIn(0.0, size - 1.0)
            val left = floor(x).toInt().coerceAtMost(size - 2).coerceAtLeast(0)
            val fx = (x - left).toFloat()
            child[row * size + column] = weightedHeight(parent, size, top * size + left, fx, fy)
        }
    }
    return child
}

/** Bilinear mean of the valid pixels at [topLeft] and its right, lower and lower-right neighbours. */
private fun weightedHeight(
    heights: FloatArray,
    size: Int,
    topLeft: Int,
    fx: Float,
    fy: Float,
): Float {
    var sum = 0f
    var weights = 0f
    for (dy in 0..1) {
        for (dx in 0..1) {
            val value = heights[topLeft + dy * size + dx]
            val weight = (if (dx == 0) 1f - fx else fx) * (if (dy == 0) 1f - fy else fy)
            if (!value.isNaN() && weight > 0f) {
                sum += value * weight
                weights += weight
            }
        }
    }
    return if (weights > 0f) sum / weights else Float.NaN
}

/** Terrarium-encoded ARGB pixels for [heights]; NaN becomes a transparent pixel, which decodes as no data. */
internal fun phoneTerrariumPixels(heights: FloatArray): IntArray =
    IntArray(heights.size) { index ->
        val height = heights[index]
        if (height.isNaN()) {
            0
        } else {
            val encoded = ((height + 32768.0) * 256.0).roundToInt().coerceIn(1, 0xffffff)
            (0xff shl 24) or encoded
        }
    }
