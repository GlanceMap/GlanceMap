package com.glancemap.glancemapcompanionapp.map.mapsforge

import android.content.Context
import com.glancemap.glancemapcompanionapp.map.layers.TyrolQuietZoneTiles
import com.glancemap.glancemapcompanionapp.map.maplibre.PhoneOnlineMapRequestTiming
import okhttp3.Cache
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.URL
import java.net.URLConnection
import java.net.URLStreamHandler

private const val OVERLAY_TILE_CACHE_DIRECTORY = "overlay-tiles"
private const val OVERLAY_TILE_CACHE_BYTES = 48L * 1024L * 1024L

/**
 * Downloads the tile overlays drawn over an offline map and keeps them on disk, as MapLibre does over an online
 * one, so reopening the map does not ask for the same tiles again. Each service decides for how long: its cache
 * headers are followed as sent, an expired tile is checked with the server, and one it forbids to store is not
 * stored. Rain radar, lightning and heat hotspots have their own client, `phoneConditionsHttp`, without a disk cache.
 */
internal object PhoneOverlayTileHttp {
    private var client: OkHttpClient? = null

    fun client(context: Context): OkHttpClient =
        synchronized(this) {
            client ?: phoneOverlayTileClient(overlayTileCache(context.applicationContext)).also { client = it }
        }
}

private fun overlayTileCache(context: Context): Cache {
    val directory = File(context.cacheDir, OVERLAY_TILE_CACHE_DIRECTORY)
    return Cache(directory, OVERLAY_TILE_CACHE_BYTES)
}

internal fun phoneOverlayTileClient(cache: Cache): OkHttpClient =
    OkHttpClient
        .Builder()
        .cache(cache)
        .addInterceptor { chain ->
            val request = chain.request().newBuilder()
            chain.proceed(request.header("User-Agent", "GlanceMapCompanion/1").build())
        }.addInterceptor(TyrolQuietZoneTiles)
        .addInterceptor(PhoneOnlineMapRequestTiming)
        .build()

/** Mapsforge reads tiles from a [URL]; this hands its requests to [http]. */
internal class PhoneOverlayTileStreams(
    private val http: Call.Factory,
) : URLStreamHandler() {
    override fun openConnection(url: URL): URLConnection =
        object : URLConnection(url) {
            private var expiresAtMillis = 0L

            override fun connect() = Unit

            /** Read to the end, because a tile is stored on disk only once all of it was received. */
            override fun getInputStream(): InputStream =
                http.newCall(Request.Builder().url(url).build()).execute().use { response ->
                    if (!response.isSuccessful) throw IOException("Tile unavailable: ${response.code}")
                    expiresAtMillis = response.laterExpiryMillis()
                    ByteArrayInputStream(response.body.bytes())
                }

            /** When Mapsforge asks for the tile again while the map stays open; 0 for never. */
            override fun getExpiration(): Long = expiresAtMillis
        }
}

/** The server's expiry date, or 0 when it has none or it has passed: Mapsforge would then ask at every redraw. */
private fun Response.laterExpiryMillis(): Long {
    val expiry = headers.getDate("Expires")?.time ?: 0L
    return if (expiry > System.currentTimeMillis()) expiry else 0L
}
