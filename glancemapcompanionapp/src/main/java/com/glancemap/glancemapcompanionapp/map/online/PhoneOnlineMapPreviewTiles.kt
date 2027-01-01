package com.glancemap.glancemapcompanionapp.map.online

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import com.glancemap.glancemapcompanionapp.map.render.OnlineMapProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Cache
import okhttp3.CacheControl
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.tan

private const val PREVIEW_ZOOM = 12
private const val PREVIEW_DISK_CACHE_BYTES = 8L * 1024L * 1024L
private const val PREVIEW_MAX_RESPONSE_BYTES = 512L * 1024L
private const val PREVIEW_REQUEST_TIMEOUT_SECONDS = 8L
private const val PREVIEW_MEMORY_CACHE_ENTRIES = 32
private const val MAX_MERCATOR_LATITUDE = 85.0511

/** One slippy-map tile; the Library shows a single tile per online map as its preview. */
internal data class PhoneOnlineMapPreviewTile(
    val zoom: Int,
    val x: Int,
    val y: Int,
)

/**
 * The tile under [latitude]/[longitude], or under the provider's area centre when the point lies outside
 * a regional provider. Zoom 12 shows terrain and paths clearly but is capped to the provider's range.
 */
internal fun onlineMapPreviewTile(
    provider: OnlineMapProvider,
    latitude: Double,
    longitude: Double,
): PhoneOnlineMapPreviewTile {
    val elsewhere =
        provider.bounds?.takeIf { longitude !in it[0]..it[2] || latitude !in it[1]..it[3] }
    val centerLatitude = elsewhere?.let { (it[1] + it[3]) / 2.0 } ?: latitude
    val centerLongitude = elsewhere?.let { (it[0] + it[2]) / 2.0 } ?: longitude
    val zoom = PREVIEW_ZOOM.coerceIn(provider.minimumZoom, provider.maximumZoom)
    val tiles = 1 shl zoom
    val clampedLatitude = centerLatitude.coerceIn(-MAX_MERCATOR_LATITUDE, MAX_MERCATOR_LATITUDE)
    val latitudeRadians = Math.toRadians(clampedLatitude)
    val x = floor((centerLongitude + 180.0) / 360.0 * tiles).toInt()
    val mercator = ln(tan(latitudeRadians) + 1.0 / cos(latitudeRadians))
    val y = floor((1.0 - mercator / PI) / 2.0 * tiles).toInt()
    return PhoneOnlineMapPreviewTile(zoom, x.coerceIn(0, tiles - 1), y.coerceIn(0, tiles - 1))
}

/** Raster providers only; vector-style providers have no single tile image to show. */
internal fun OnlineMapProvider.previewTileUrl(tile: PhoneOnlineMapPreviewTile): String? =
    rasterTileUrlTemplate
        .takeIf(String::isNotBlank)
        ?.replace("{z}", tile.zoom.toString())
        ?.replace("{x}", tile.x.toString())
        ?.replace("{y}", tile.y.toString())

/**
 * Loads preview tiles with a small disk cache so the Library shows previews offline after the first visit.
 * Tile URLs can carry API keys, so they are never logged.
 */
internal object PhoneOnlineMapPreviewTiles {
    private var client: OkHttpClient? = null
    private val memory = LruCache<String, Bitmap>(PREVIEW_MEMORY_CACHE_ENTRIES)

    private fun httpClient(context: Context): OkHttpClient =
        synchronized(this) {
            client ?: OkHttpClient
                .Builder()
                .cache(Cache(File(context.cacheDir, "online-map-previews"), PREVIEW_DISK_CACHE_BYTES))
                .callTimeout(PREVIEW_REQUEST_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                .build()
                .also { client = it }
        }

    fun cached(url: String): Bitmap? = memory.get(url)

    suspend fun load(
        context: Context,
        url: String,
    ): Bitmap? {
        memory.get(url)?.let { return it }
        return withContext(Dispatchers.IO) {
            val client = httpClient(context)
            val request =
                Request
                    .Builder()
                    .url(url)
                    .header("User-Agent", "GlanceMapCompanion/1 (${context.packageName})")
                    .build()
            val cachedRequest =
                request
                    .newBuilder()
                    .cacheControl(
                        CacheControl
                            .Builder()
                            .onlyIfCached()
                            .maxStale(Int.MAX_VALUE, TimeUnit.SECONDS)
                            .build(),
                    ).build()
            val bitmap = client.newCall(cachedRequest).readBitmap() ?: client.newCall(request).readBitmap()
            bitmap?.also { memory.put(url, it) }
        }
    }

    private fun Call.readBitmap(): Bitmap? =
        try {
            execute().use { response ->
                val body = response.body
                if (!response.isSuccessful || body.contentLength() > PREVIEW_MAX_RESPONSE_BYTES) {
                    null
                } else {
                    val bytes = body.bytes()
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                }
            }
        } catch (_: IOException) {
            null
        }
}
