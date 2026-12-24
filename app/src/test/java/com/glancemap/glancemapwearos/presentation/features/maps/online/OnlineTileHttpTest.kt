package com.glancemap.glancemapwearos.presentation.features.maps.online

import com.sun.net.httpserver.HttpServer
import okhttp3.Cache
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.IOException
import java.net.InetSocketAddress
import java.net.URL

class OnlineTileHttpTest {
    @get:Rule
    val folder = TemporaryFolder()

    private var nowMs = 1_000L
    private var statusCode = 200
    private var requests = 0
    private var missing = 0
    private val loads = mutableListOf<OnlineTileLoad>()
    private val http =
        OnlineTileHttp(
            baseClient =
                OkHttpClient
                    .Builder()
                    .addInterceptor { chain ->
                        requests++
                        nowMs += 200
                        Response
                            .Builder()
                            .request(chain.request())
                            .protocol(Protocol.HTTP_2)
                            .code(statusCode)
                            .message("")
                            .body(byteArrayOf(1, 2, 3).toResponseBody())
                            .build()
                    }.build(),
            nowMs = { nowMs },
            onLoad = loads::add,
        ).also { it.onTileMissing = { missing++ } }

    @Test
    fun mapsforgeReadsATileThroughTheUrlAndItsLoadIsReported() {
        val bytes = URL(null, TILE, http.streams).openConnection().getInputStream().use { it.readBytes() }

        assertArrayEquals(byteArrayOf(1, 2, 3), bytes)
        val load = loads.single()
        assertEquals(15, load.zoom)
        assertEquals(3, load.bytes)
        assertEquals(200L, load.totalMs)
        assertNull(load.error)
        assertEquals(0, missing)
    }

    @Test
    fun aFailedTileIsNotAskedForAgainAtEveryRedraw() {
        statusCode = 503
        assertThrows(IOException::class.java) { http.load(TILE) }
        repeat(20) { assertThrows(IOException::class.java) { http.load(TILE) } }

        assertEquals(1, requests)
        assertNotNull(loads.single().error)
        // Every miss still reminds the map to look again later.
        assertEquals(21, missing)
    }

    @Test
    fun aFailedTileIsAskedForAgainAfterTheWait() {
        statusCode = 503
        assertThrows(IOException::class.java) { http.load(TILE) }
        statusCode = 200
        nowMs += ONLINE_TILE_RETRY_MS

        assertEquals(3, http.load(TILE).bytes.size)
        assertEquals(2, requests)
    }

    @Test
    fun aStoredTileIsReadAgainWithoutInternet() {
        val server =
            HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
                createContext("/") { exchange ->
                    exchange.responseHeaders.add("Cache-Control", "max-age=604800")
                    exchange.sendResponseHeaders(200, 3)
                    exchange.responseBody.write(byteArrayOf(4, 5, 6))
                    exchange.close()
                }
                start()
            }
        val stored =
            OnlineTileHttp(
                baseClient = OkHttpClient.Builder().cache(Cache(folder.root, 1_000_000)).build(),
                onLoad = loads::add,
            )
        val address = "http://127.0.0.1:${server.address.port}"
        stored.load("$address/15/1/1.png")
        server.stop(0)
        stored.storedTilesOnly = true

        assertArrayEquals(byteArrayOf(4, 5, 6), stored.load("$address/15/1/1.png").bytes)
        assertThrows(IOException::class.java) { stored.load("$address/15/2/2.png") }
        assertEquals(listOf(false, true), loads.filter { it.error == null }.map { it.fromStorage })
    }

    private companion object {
        const val TILE = "https://a.tile.opentopomap.org/15/17000/11700.png"
    }
}
