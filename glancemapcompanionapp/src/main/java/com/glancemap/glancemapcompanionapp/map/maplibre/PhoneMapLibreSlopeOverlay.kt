package com.glancemap.glancemapcompanionapp.map.maplibre

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import com.glancemap.glancemapcompanionapp.diagnostics.PhoneDebugCapture
import com.glancemap.glancemapcompanionapp.map.settings.PHONE_RELIEF_OVERLAY_OPACITY_PERCENT
import com.glancemap.glancemapcompanionapp.map.terrain.PHONE_RELIEF_MIN_ZOOM
import com.glancemap.glancemapcompanionapp.map.terrain.phoneSlopeBandColor
import com.glancemap.glancemapcompanionapp.map.terrain.phoneSlopeDegrees
import com.glancemap.glancemapcompanionapp.map.terrain.phoneTerrariumElevation
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.RasterLayer
import org.maplibre.android.style.sources.RasterSource
import org.maplibre.android.style.sources.TileSet
import java.io.ByteArrayOutputStream
import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.sinh

/** Never resolved: [PhoneOnlineSlopeTiles] answers these requests itself from Mapterhorn elevation tiles. */
internal const val PHONE_SLOPE_TILE_HOST = "slope.glancemap.invalid"
private const val SLOPE_TILE_URL = "https://$PHONE_SLOPE_TILE_HOST/{z}/{x}/{y}.png"
private const val SLOPE_SOURCE_ID = "phone-online-slope"
private const val SLOPE_LAYER_ID = "phone-online-slope-layer"
private const val EARTH_CIRCUMFERENCE_M = 40_075_016.686

@Composable
internal fun SynchronizePhoneSlopeOverlay(
    runtime: MapRuntime,
    enabled: Boolean,
) {
    val currentRuntime by rememberUpdatedState(runtime)
    LaunchedEffect(runtime.map, runtime.generation.styleReplayKey, enabled) {
        runtime.withCurrentLoadedStyle(latestRuntime = { currentRuntime }) { _, _, style ->
            runCatching { style.setPhoneSlopeOverlay(enabled) }
                .onSuccess { PhoneDebugCapture.log("PhoneOnlineDem", "event=slope enabled=$enabled") }
                .onFailure { PhoneDebugCapture.log("PhoneOnlineDem", "event=slope_failure category=style_update") }
        }
    }
}

/** Above the base map and its hillshade, under the tile overlays and the app's own tracks and POIs. */
private fun Style.setPhoneSlopeOverlay(enabled: Boolean) {
    if (!enabled) {
        removeLayer(SLOPE_LAYER_ID)
        removeSource(SLOPE_SOURCE_ID)
        return
    }
    if (getSource(SLOPE_SOURCE_ID) == null) {
        val tiles =
            TileSet("2.2.0", SLOPE_TILE_URL).apply {
                minZoom = PHONE_RELIEF_MIN_ZOOM.toFloat()
                maxZoom = PHONE_MAPTERHORN_MAX_ZOOM
                attribution = "<a href='https://mapterhorn.com/attribution'>© Mapterhorn</a>"
            }
        addSource(RasterSource(SLOPE_SOURCE_ID, tiles, PHONE_MAPTERHORN_TILE_SIZE))
    }
    if (getLayer(SLOPE_LAYER_ID) == null) {
        val layer = RasterLayer(SLOPE_LAYER_ID, SLOPE_SOURCE_ID)
        val above = layers.map { it.id }.firstOrNull { it.startsWith("phone-overlay-") || it.startsWith("companion-") }
        if (above == null) addLayer(layer) else addLayerBelow(layer, above)
    }
}

/**
 * Slope colours for one Mapterhorn tile of [size]² Terrarium heights (NaN where there is no data), using the
 * same bands as the offline slope overlay. Each pixel compares its four neighbours one pixel away; the tile edge
 * repeats its outer heights.
 */
internal fun phoneSlopeTilePixels(
    heights: FloatArray,
    size: Int,
    zoom: Int,
    tileY: Int,
    opacityPercent: Int = PHONE_RELIEF_OVERLAY_OPACITY_PERCENT,
): IntArray {
    val tilesAcross = (1 shl zoom).toDouble()
    val pixels = IntArray(size * size)
    for (row in 0 until size) {
        val mercator = PI - 2.0 * PI * (tileY + (row + 0.5) / size) / tilesAcross
        val metersPerPixel = maxOf(0.5, EARTH_CIRCUMFERENCE_M * cos(atan(sinh(mercator))) / (tilesAcross * size))
        val up = maxOf(row - 1, 0) * size
        val down = minOf(row + 1, size - 1) * size
        for (column in 0 until size) {
            val left = maxOf(column - 1, 0)
            val right = minOf(column + 1, size - 1)
            // A missing height makes the difference NaN, which leaves the pixel transparent.
            val eastRise = heights[row * size + right] - heights[row * size + left]
            val southRise = heights[down + column] - heights[up + column]
            if (eastRise.isNaN() || southRise.isNaN()) continue
            val slope = phoneSlopeDegrees(eastRise / (2.0 * metersPerPixel), southRise / (2.0 * metersPerPixel))
            pixels[row * size + column] = phoneSlopeBandColor(slope, opacityPercent)
        }
    }
    return pixels
}

private val SLOPE_TILE_PATH = Regex("""/(\d{1,2})/(\d{1,7})/(\d{1,7})\.png""")

/** `z/x/y` from a slope tile path such as `/12/2135/1446.png`, or null for anything else. */
internal fun phoneSlopeTilePath(path: String): Triple<Int, Int, Int>? =
    SLOPE_TILE_PATH
        .matchEntire(path)
        ?.destructured
        ?.let { (z, x, y) -> Triple(z.toInt(), x.toInt(), y.toInt()) }
        ?.takeIf { (z) -> z <= PHONE_MAPTERHORN_MAX_ZOOM.toInt() }

/**
 * Answers MapLibre's slope tile requests: downloads the matching Mapterhorn elevation tile through the same
 * client (so it is cached and timed like the hillshade's) and returns the slope colours as a PNG.
 */
internal object PhoneOnlineSlopeTiles : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val tile = phoneSlopeTilePath(request.url.encodedPath)
        return when {
            request.url.host != PHONE_SLOPE_TILE_HOST -> chain.proceed(request)
            tile == null -> notFound(request)
            else -> slopeResponse(chain, tile)
        }
    }

    private fun slopeResponse(
        chain: Interceptor.Chain,
        tile: Triple<Int, Int, Int>,
    ): Response {
        val request = chain.request()
        val (z, x, y) = tile
        val elevationUrl =
            PHONE_MAPTERHORN_TILE_URL
                .replace("{z}", z.toString())
                .replace("{x}", x.toString())
                .replace("{y}", y.toString())
        val elevation = chain.proceed(request.newBuilder().url(elevationUrl).build())
        val png = if (elevation.isSuccessful) slopePng(elevation.body.bytes(), z, y) else null
        return when {
            !elevation.isSuccessful -> elevation
            png == null -> notFound(request)
            else ->
                elevation
                    .newBuilder()
                    .request(request)
                    .removeHeader("Content-Type")
                    .removeHeader("Content-Length")
                    .removeHeader("Content-Encoding")
                    .body(png.toResponseBody("image/png".toMediaType()))
                    .build()
        }
    }

    private fun slopePng(
        encoded: ByteArray,
        zoom: Int,
        tileY: Int,
    ): ByteArray? {
        val decoded = BitmapFactory.decodeByteArray(encoded, 0, encoded.size)
        val size = decoded?.width ?: 0
        val heights = decoded?.takeIf { it.height == size }?.let(::terrariumHeights)
        decoded?.recycle()
        return heights?.let { pngOf(phoneSlopeTilePixels(it, size, zoom, tileY), size) }
    }

    private fun terrariumHeights(bitmap: Bitmap): FloatArray {
        val size = bitmap.width
        val argb = IntArray(size * size)
        bitmap.getPixels(argb, 0, size, 0, 0, size, size)
        return FloatArray(argb.size) { index -> phoneTerrariumElevation(argb[index])?.toFloat() ?: Float.NaN }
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
            .code(404)
            .message("No slope tile")
            .body(ByteArray(0).toResponseBody(null))
            .build()
}
