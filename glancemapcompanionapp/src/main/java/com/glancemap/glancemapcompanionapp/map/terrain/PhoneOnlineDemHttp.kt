package com.glancemap.glancemapcompanionapp.map.terrain

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.glancemap.glancemapcompanionapp.diagnostics.PhoneDebugCapture
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.Cache
import okhttp3.CacheControl
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

private const val ONLINE_DEM_DISK_CACHE_BYTES = 64L * 1024L * 1024L

/** A 512 px WebP tile is a few hundred KB, more in steep mountains; anything beyond 4 MB is not a tile. */
internal const val PHONE_ONLINE_DEM_MAX_RESPONSE_BYTES = 4 * 1024 * 1024

/** Four parallel tiles of a few hundred KB need more than eight seconds on a weak mobile connection. */
private const val ONLINE_DEM_REQUEST_TIMEOUT_SECONDS = 20L

/** Shared HTTP cache survives map recreation; cancellation also cancels the underlying request. */
internal object PhoneOnlineDemHttp {
    private var client: OkHttpClient? = null

    private fun httpClient(context: Context): OkHttpClient =
        synchronized(this) {
            client ?: OkHttpClient
                .Builder()
                .cache(Cache(File(context.cacheDir, "online-elevation"), ONLINE_DEM_DISK_CACHE_BYTES))
                .callTimeout(ONLINE_DEM_REQUEST_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                .followRedirects(false)
                .followSslRedirects(false)
                .build()
                .also { client = it }
        }

    suspend fun loadTile(
        context: Context,
        tile: PhoneOnlineDemTileId,
    ): PhoneTerrariumTile? {
        val request =
            Request
                .Builder()
                .url(tile.url())
                .header("User-Agent", "GlanceMapCompanion/1")
                .build()
        val client = httpClient(context)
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
        val cachedBytes = client.newCall(cachedRequest).readDemBytes()
        val cachedTile = cachedBytes?.let { decodeTile(it) }
        if (cachedTile != null) return cachedTile
        val networkRequest =
            if (cachedBytes == null) {
                request
            } else {
                request.newBuilder().cacheControl(CacheControl.FORCE_NETWORK).build()
            }
        return client.newCall(networkRequest).readDemBytes()?.let { decodeTile(it) }
    }

    private suspend fun decodeTile(bytes: ByteArray): PhoneTerrariumTile? =
        withContext(Dispatchers.IO) {
            runCatching { decodePhoneTerrariumTile(bytes) }.getOrNull().also { decoded ->
                PhoneDebugCapture.log("PhoneOnlineDem", "event=tile_decode success=${decoded != null}")
            }
        }
}

private const val HTTP_NOT_FOUND = 404

/**
 * OkHttp answers a cache-only request it cannot serve with a synthetic 504, so that case is logged as a
 * cache miss rather than a failed download. Each read also logs how long it took.
 */
internal fun phoneOnlineDemReadResult(
    succeeded: Boolean,
    cacheOnly: Boolean,
    status: Int,
): String =
    when {
        succeeded -> "ok"
        cacheOnly && status == HTTP_GATEWAY_TIMEOUT -> "cache_miss"
        else -> "http_$status"
    }

private const val HTTP_GATEWAY_TIMEOUT = 504

/**
 * The tile's bytes, or null when it could not be read. Throws [PhoneOnlineDemTileNotFoundException] when the server
 * (or its cached answer) says the tile does not exist, which Mapterhorn does beyond its coverage.
 */
internal suspend fun Call.readDemBytes(): ByteArray? =
    suspendCancellableCoroutine { continuation ->
        continuation.invokeOnCancellation { cancel() }
        val started = System.nanoTime()
        val cacheOnly = request().cacheControl.onlyIfCached
        enqueue(
            object : Callback {
                override fun onFailure(
                    call: Call,
                    e: IOException,
                ) {
                    PhoneDebugCapture.log(
                        "PhoneOnlineDem",
                        "event=tile_read success=false category=${if (call.isCanceled()) "cancelled" else "network"} " +
                            "cache_only=$cacheOnly ms=${(System.nanoTime() - started) / 1_000_000L}",
                    )
                    continuation.resume(null)
                }

                override fun onResponse(
                    call: Call,
                    response: Response,
                ) {
                    val bytes =
                        response.use {
                            runCatching { response.boundedDemBytes() }.getOrNull()
                        }
                    PhoneDebugCapture.log(
                        "PhoneOnlineDem",
                        "event=tile_read success=${bytes != null} " +
                            "result=${phoneOnlineDemReadResult(bytes != null, cacheOnly, response.code)} " +
                            "disk_cache=${response.cacheResponse != null} status=${response.code} " +
                            "ms=${(System.nanoTime() - started) / 1_000_000L}",
                    )
                    if (response.code == HTTP_NOT_FOUND) {
                        continuation.resumeWithException(PhoneOnlineDemTileNotFoundException())
                    } else {
                        continuation.resume(bytes)
                    }
                }
            },
        )
    }

internal fun Response.boundedDemBytes(): ByteArray? {
    if (!isSuccessful || body.contentLength() > PHONE_ONLINE_DEM_MAX_RESPONSE_BYTES) return null
    val output = ByteArrayOutputStream()
    body.byteStream().use { input ->
        val buffer = ByteArray(8192)
        var count = input.read(buffer)
        while (count != -1) {
            val tooLarge = output.size() + count > PHONE_ONLINE_DEM_MAX_RESPONSE_BYTES
            if (tooLarge) throw IOException("DEM response exceeds limit")
            output.write(buffer, 0, count)
            count = input.read(buffer)
        }
    }
    return output.toByteArray()
}

/** Decodes a Mapterhorn WebP tile; Android's decoder reads WebP like PNG. Anything but 512 × 512 is refused. */
internal fun decodePhoneTerrariumTile(bytes: ByteArray): PhoneTerrariumTile? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    val options =
        BitmapFactory.Options().apply {
            inScaled = false
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
    val bitmap =
        if (bounds.outWidth == PHONE_ONLINE_DEM_TILE_SIZE && bounds.outHeight == PHONE_ONLINE_DEM_TILE_SIZE) {
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
        } else {
            null
        } ?: return null
    return try {
        val pixels = IntArray(PHONE_ONLINE_DEM_TILE_SIZE * PHONE_ONLINE_DEM_TILE_SIZE)
        bitmap.getPixels(
            pixels,
            0,
            PHONE_ONLINE_DEM_TILE_SIZE,
            0,
            0,
            PHONE_ONLINE_DEM_TILE_SIZE,
            PHONE_ONLINE_DEM_TILE_SIZE,
        )
        PhoneTerrariumTile(pixels)
    } finally {
        bitmap.recycle()
    }
}
