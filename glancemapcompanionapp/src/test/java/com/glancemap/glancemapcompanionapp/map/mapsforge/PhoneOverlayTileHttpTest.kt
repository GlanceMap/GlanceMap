package com.glancemap.glancemapcompanionapp.map.mapsforge

import com.glancemap.glancemapcompanionapp.map.conditions.phoneConditionsHttp
import com.sun.net.httpserver.HttpServer
import okhttp3.Cache
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.IOException
import java.net.InetSocketAddress
import java.net.URL
import java.net.URLConnection
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Collections

class PhoneOverlayTileHttpTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val tile = byteArrayOf(1, 2, 3)

    /** Each request's `If-None-Match`, or null for a plain one. */
    private val requests = Collections.synchronizedList(mutableListOf<String?>())
    private val headers = mutableMapOf<String, String>()
    private var status = 200
    private val server =
        HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
            createContext("/") { exchange ->
                val tag = exchange.requestHeaders.getFirst("If-None-Match")
                requests += tag
                headers.forEach { (name, value) -> exchange.responseHeaders.add(name, value) }
                if (tag != null) {
                    exchange.sendResponseHeaders(304, -1)
                } else {
                    exchange.sendResponseHeaders(status, tile.size.toLong())
                    exchange.responseBody.write(tile)
                }
                exchange.close()
            }
            start()
        }

    @After
    fun stopServer() = server.stop(0)

    @Test
    fun aFreshTileIsNotDownloadedAgainAfterTheMapIsReopened() {
        headers["Cache-Control"] = "public, max-age=3600"

        repeat(3) { openMap { assertArrayEquals(tile, it.getInputStream().readBytes()) } }

        assertEquals(1, requests.size)
    }

    @Test
    fun anExpiredTileIsCheckedWithTheServer() {
        headers["Cache-Control"] = "max-age=0"
        headers["ETag"] = "\"v1\""

        repeat(2) { openMap { assertArrayEquals(tile, it.getInputStream().readBytes()) } }

        assertEquals(listOf(null, "\"v1\""), requests)
    }

    @Test
    fun aTileTheServerForbidsToStoreIsNotStored() {
        headers["Cache-Control"] = "no-store"

        repeat(2) { openMap { assertArrayEquals(tile, it.getInputStream().readBytes()) } }

        assertEquals(listOf(null, null), requests)
    }

    @Test
    fun onlyAnExpiryStillToComeMakesTheOpenMapAskAgain() {
        val later = Instant.now().plusSeconds(600)
        headers["Expires"] = httpDate(later)
        openMap {
            it.getInputStream().close()
            assertEquals(later.epochSecond, it.expiration / 1000)
        }

        headers["Expires"] = httpDate(Instant.now().minusSeconds(600))
        openMap(path = "/other.png") {
            it.getInputStream().close()
            assertEquals(0L, it.expiration)
        }
    }

    @Test
    fun aMissingTileIsAnError() {
        status = 404

        openMap { assertThrows(IOException::class.java) { it.getInputStream() } }
    }

    @Test
    fun theCacheKeepsToItsSize() {
        headers["Cache-Control"] = "max-age=3600"
        val cache = Cache(folder.root, 2_000)
        val streams = PhoneOverlayTileStreams(phoneOverlayTileClient(cache))

        repeat(20) { index -> connection(streams, "/$index.png").getInputStream().close() }

        cache.flush()
        assertTrue("size ${cache.size()}", cache.size() in 1..2_000)
        cache.close()
    }

    @Test
    fun liveConditionsAreNeverKeptOnDisk() = assertNull(phoneConditionsHttp.cache)

    /** One map screen: a client of its own over the cache folder the previous one left. */
    private fun openMap(
        path: String = "/tile.png",
        block: (URLConnection) -> Unit,
    ) {
        val cache = Cache(folder.root, 1024 * 1024)
        try {
            block(connection(PhoneOverlayTileStreams(phoneOverlayTileClient(cache)), path))
        } finally {
            cache.close()
        }
    }

    private fun connection(
        streams: PhoneOverlayTileStreams,
        path: String,
    ): URLConnection = URL(null, "http://127.0.0.1:${server.address.port}$path", streams).openConnection()

    private fun httpDate(instant: Instant): String {
        val utc = instant.atOffset(ZoneOffset.UTC)
        return DateTimeFormatter.RFC_1123_DATE_TIME.format(utc)
    }
}
