package com.glancemap.glancemapwearos.presentation.features.maps.online

import android.net.Network
import okhttp3.CacheControl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.ByteArrayInputStream
import java.io.IOException
import java.io.InputStream
import java.net.URL
import java.net.URLConnection
import java.net.URLStreamHandler
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

internal const val ONLINE_TILE_RETRY_MS = 10_000L
private const val ONLINE_TILE_USER_AGENT = "WatchOnlineMapTrial/1 (Wear OS)"

/** One tile request, for the trial's measurements. [error] is null when the tile arrived. */
internal data class OnlineTileLoad(
    val zoom: Int,
    val fromStorage: Boolean,
    val firstByteMs: Long,
    val totalMs: Long,
    val bytes: Int,
    val serverCache: String?,
    val error: String?,
)

/**
 * Downloads map tiles and keeps them on the watch for as long as the server allows (OpenTopoMap: 7 days).
 * A tile that failed is not asked for again for [ONLINE_TILE_RETRY_MS], since the map asks at every redraw.
 */
internal class OnlineTileHttp(
    private val baseClient: OkHttpClient,
    private val nowMs: () -> Long = { TimeUnit.NANOSECONDS.toMillis(System.nanoTime()) },
    private val onLoad: (OnlineTileLoad) -> Unit,
) {
    @Volatile private var client = baseClient

    /** Reads only tiles already stored on the watch, to compare battery use with and without downloads. */
    @Volatile var storedTilesOnly = false

    /** Called when a tile is missing for now, so that the map can ask again later. */
    @Volatile var onTileMissing: () -> Unit = {}
    private val retryAtMs = ConcurrentHashMap<String, Long>()

    /** Sends requests over [network]; null leaves the choice to the watch. */
    fun useNetwork(network: Network?) {
        client =
            if (network == null) {
                baseClient
            } else {
                baseClient
                    .newBuilder()
                    .socketFactory(network.socketFactory)
                    .dns { host -> network.getAllByName(host).toList() }
                    .build()
            }
        retryAtMs.clear()
    }

    fun clearStoredTiles() {
        baseClient.cache?.evictAll()
        retryAtMs.clear()
    }

    /** Frees the tile store, which only one downloader may use at a time. */
    fun close() {
        baseClient.cache?.close()
    }

    /** Mapsforge reads tiles from a [URL]; this hands its requests to the client above. */
    val streams: URLStreamHandler =
        object : URLStreamHandler() {
            override fun openConnection(url: URL): URLConnection =
                object : URLConnection(url) {
                    private var expiresAtMs = 0L

                    override fun connect() = Unit

                    override fun getInputStream(): InputStream {
                        val tile = load(url.toString())
                        expiresAtMs = tile.expiresAtMs
                        return ByteArrayInputStream(tile.bytes)
                    }

                    override fun getExpiration(): Long = expiresAtMs
                }
        }

    internal class LoadedTile(
        val bytes: ByteArray,
        val expiresAtMs: Long,
    )

    internal fun load(url: String): LoadedTile {
        val startedMs = nowMs()
        if (startedMs < (retryAtMs[url] ?: startedMs)) {
            onTileMissing()
            throw IOException("Tile failed a moment ago")
        }
        val zoom = url.split('/').let { it.getOrNull(it.size - 3)?.toIntOrNull() ?: 0 }
        return try {
            request(url, zoom, startedMs).also { retryAtMs.remove(url) }
        } catch (error: IOException) {
            retryAtMs[url] = nowMs() + ONLINE_TILE_RETRY_MS
            val waitedMs = nowMs() - startedMs
            onLoad(OnlineTileLoad(zoom, false, waitedMs, waitedMs, 0, null, error.toString()))
            onTileMissing()
            throw error
        }
    }

    private fun request(
        url: String,
        zoom: Int,
        startedMs: Long,
    ): LoadedTile {
        val request = Request.Builder().url(url).header("User-Agent", ONLINE_TILE_USER_AGENT)
        if (storedTilesOnly) request.cacheControl(CacheControl.FORCE_CACHE)
        return client.newCall(request.build()).execute().use { response ->
            val firstByteMs = nowMs() - startedMs
            if (!response.isSuccessful) throw IOException("Tile unavailable: ${response.code}")
            // Read to the end: a tile is stored only once all of it was received.
            val bytes = response.body.bytes()
            onLoad(
                OnlineTileLoad(
                    zoom = zoom,
                    fromStorage = response.networkResponse == null,
                    firstByteMs = firstByteMs,
                    totalMs = nowMs() - startedMs,
                    bytes = bytes.size,
                    serverCache = response.header("x-cache-status"),
                    error = null,
                ),
            )
            LoadedTile(bytes, response.laterExpiryMs())
        }
    }
}

/** The server's expiry date, or 0 when it has passed: Mapsforge would then ask again at every redraw. */
private fun Response.laterExpiryMs(): Long {
    val expiry = headers.getDate("Expires")?.time ?: 0L
    return if (expiry > System.currentTimeMillis()) expiry else 0L
}
