package com.glancemap.glancemapwearos.presentation.features.maps.online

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

/**
 * Downloads map tiles and keeps them on the watch for as long as each server allows (one to seven days).
 * A tile that failed is not asked for again for [ONLINE_TILE_RETRY_MS], since the map asks at every redraw.
 */
internal class OnlineTileHttp(
    private val client: OkHttpClient,
    private val nowMs: () -> Long = { TimeUnit.NANOSECONDS.toMillis(System.nanoTime()) },
    private val onLoad: (OnlineTileLoad) -> Unit = {},
) {
    /** Called when a tile is missing for now, so that the map can ask again later. */
    @Volatile var onTileMissing: () -> Unit = {}
    private val retryAtMs = ConcurrentHashMap<String, Long>()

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
        if (startedMs < (retryAtMs[url] ?: 0L)) {
            onTileMissing()
            throw IOException("Tile failed a moment ago")
        }
        return try {
            request(url, startedMs).also { retryAtMs.remove(url) }
        } catch (error: IOException) {
            val waitedMs = nowMs() - startedMs
            retryAtMs[url] = nowMs() + ONLINE_TILE_RETRY_MS
            val reason = "${error.javaClass.simpleName}:${error.message.orEmpty().replace(' ', '_')}"
            onLoad(OnlineTileLoad(hostOf(url), zoomOf(url), false, waitedMs, waitedMs, 0, reason))
            onTileMissing()
            throw error
        }
    }

    private fun request(
        url: String,
        startedMs: Long,
    ): LoadedTile {
        val request =
            Request
                .Builder()
                .url(url)
                .header("User-Agent", ONLINE_TILE_USER_AGENT)
                .build()
        return client.newCall(request).execute().use { response ->
            val firstByteMs = nowMs() - startedMs
            if (!response.isSuccessful) throw IOException("Tile unavailable: ${response.code}")
            // Read to the end: a tile is stored only once all of it was received.
            val bytes = response.body.bytes()
            val stored = response.networkResponse == null
            val totalMs = nowMs() - startedMs
            onLoad(OnlineTileLoad(hostOf(url), zoomOf(url), stored, firstByteMs, totalMs, bytes.size, null))
            LoadedTile(bytes, response.laterExpiryMs())
        }
    }
}

private fun hostOf(url: String): String = url.substringAfter("://").substringBefore('/')

/** Every address ends in zoom, then the two tile numbers. */
private fun zoomOf(url: String): Int = url.split('/').let { it.getOrNull(it.size - 3)?.toIntOrNull() ?: 0 }

/** The server's expiry date, or 0 when it has passed: Mapsforge would then ask again at every redraw. */
private fun Response.laterExpiryMs(): Long {
    val expiry = headers.getDate("Expires")?.time ?: 0L
    return if (expiry > System.currentTimeMillis()) expiry else 0L
}
