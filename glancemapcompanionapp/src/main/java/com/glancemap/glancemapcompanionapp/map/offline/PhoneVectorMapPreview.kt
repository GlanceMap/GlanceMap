package com.glancemap.glancemapcompanionapp.map.offline

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import com.glancemap.glancemapcompanionapp.map.maplibre.canDrawOnlineMap
import com.glancemap.glancemapcompanionapp.map.maplibre.ensureMapLibreConfigured
import com.glancemap.glancemapcompanionapp.map.online.PhoneOnlineMapPreviewTile
import com.glancemap.glancemapcompanionapp.map.render.OnlineMapProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.Style
import org.maplibre.android.snapshotter.MapSnapshotter
import java.io.File
import java.io.IOException
import kotlin.coroutines.resume
import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.log2
import kotlin.math.sinh

private const val VECTOR_PREVIEW_SIZE_DP = 104
private const val RASTER_TILE_SIZE_PX = 256.0
private const val VECTOR_PREVIEW_TIMEOUT_MILLIS = 15_000L
private const val VECTOR_PREVIEW_DISK_ENTRIES = 32
private const val VECTOR_PREVIEW_MEMORY_ENTRIES = 16
private const val VECTOR_PREVIEW_PNG_QUALITY = 100

/** The geographic centre of [tile], so vector and raster previews show the same place. */
internal fun PhoneOnlineMapPreviewTile.centerLatLng(): Pair<Double, Double> {
    val tiles = (1 shl zoom).toDouble()
    val longitude = (x + 0.5) / tiles * 360.0 - 180.0
    val mercator = PI * (1.0 - 2.0 * (y + 0.5) / tiles)
    val latitude = Math.toDegrees(atan(sinh(mercator)))
    return latitude to longitude
}

/**
 * MapLibre zoom (512-point tiles) that fits the same area into a [VECTOR_PREVIEW_SIZE_DP] card as one
 * 256-pixel raster tile at [PhoneOnlineMapPreviewTile.zoom].
 */
internal fun PhoneOnlineMapPreviewTile.vectorPreviewZoom(): Double {
    val scale = log2(VECTOR_PREVIEW_SIZE_DP / RASTER_TILE_SIZE_PX)
    return zoom - 1.0 + scale
}

/**
 * Vector-style providers have no single tile image, so their Library preview is a small MapLibre snapshot,
 * saved to the cache directory so it shows offline after the first visit. Style URLs are never logged.
 */
internal object PhoneVectorMapPreviews {
    private val memory = LruCache<String, Bitmap>(VECTOR_PREVIEW_MEMORY_ENTRIES)

    fun key(
        provider: OnlineMapProvider,
        tile: PhoneOnlineMapPreviewTile,
    ): String = "${provider.id}-${tile.zoom}-${tile.x}-${tile.y}"

    fun cached(key: String): Bitmap? = memory.get(key)

    suspend fun load(
        context: Context,
        provider: OnlineMapProvider,
        tile: PhoneOnlineMapPreviewTile,
    ): Bitmap? {
        val styleUrl = provider.styleUrl?.takeIf(String::isNotBlank) ?: return null
        val key = key(provider, tile)
        val file = File(File(context.cacheDir, "online-map-vector-previews"), "$key.png")
        val bitmap =
            memory.get(key)
                ?: withContext(Dispatchers.IO) { file.takeIf(File::isFile)?.let { BitmapFactory.decodeFile(it.path) } }
                ?: withTimeoutOrNull(VECTOR_PREVIEW_TIMEOUT_MILLIS) { snapshot(context, styleUrl, tile) }
                    ?.also { withContext(Dispatchers.IO) { save(file, it) } }
        return bitmap?.also { memory.put(key, it) }
    }

    private suspend fun snapshot(
        context: Context,
        styleUrl: String,
        tile: PhoneOnlineMapPreviewTile,
    ): Bitmap? =
        withContext(Dispatchers.Main) {
            if (!context.canDrawOnlineMap()) return@withContext null
            ensureMapLibreConfigured(context)
            val (latitude, longitude) = tile.centerLatLng()
            val options =
                MapSnapshotter
                    .Options(VECTOR_PREVIEW_SIZE_DP, VECTOR_PREVIEW_SIZE_DP)
                    .withStyleBuilder(Style.Builder().fromUri(styleUrl))
                    .withCameraPosition(
                        CameraPosition
                            .Builder()
                            .target(LatLng(latitude, longitude))
                            .zoom(tile.vectorPreviewZoom())
                            .build(),
                    ).withPixelRatio(context.resources.displayMetrics.density)
                    .withLogo(false)
                    .withAttribution(false)
            val snapshotter = MapSnapshotter(context, options)
            suspendCancellableCoroutine { continuation ->
                continuation.invokeOnCancellation { snapshotter.cancel() }
                snapshotter.start(
                    { snapshot -> if (continuation.isActive) continuation.resume(snapshot.bitmap) },
                    { _ -> if (continuation.isActive) continuation.resume(null) },
                )
            }
        }

    private fun save(
        file: File,
        bitmap: Bitmap,
    ) {
        try {
            val directory = file.parentFile ?: return
            directory.mkdirs()
            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, VECTOR_PREVIEW_PNG_QUALITY, it) }
            directory
                .listFiles()
                ?.sortedByDescending(File::lastModified)
                ?.drop(VECTOR_PREVIEW_DISK_ENTRIES)
                ?.forEach(File::delete)
        } catch (_: IOException) {
            file.delete()
        }
    }
}
