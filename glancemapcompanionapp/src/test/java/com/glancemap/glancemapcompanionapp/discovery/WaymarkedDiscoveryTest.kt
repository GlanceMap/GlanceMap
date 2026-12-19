package com.glancemap.glancemapcompanionapp.discovery

import com.glancemap.glancemapcompanionapp.routes.CompanionGpxRouteParser
import com.glancemap.trailcore.geo.GeoPoint
import com.google.gson.JsonArray
import com.google.gson.JsonParser
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.net.SocketTimeoutException

class WaymarkedDiscoveryTest {
    @Test
    fun listingUsesMercatorBoundsAndRetainsRelationMetadataWithoutGeometry() {
        val query = TrailDiscoveryQuery(GeoPoint(48.1367362, 11.5386586))
        val url = waymarkedDiscoveryUrls(query).single()
        val bounds = url.queryParameter("bbox")!!.split(',').map(String::toDouble)
        assertEquals(1269449.95, bounds[0], 2.0)
        assertEquals(6144673.95, bounds[3], 2.0)
        assertEquals("100", url.queryParameter("limit"))
        val json = """{"results":[{"id":2140140,"type":"relation","name":"MVV Wanderweg Dreieck","group":"LOC"}]}"""
        val trail = parseWaymarkedListing(json, "Unnamed").single()
        assertEquals("osm:2140140", trail.id)
        assertEquals("2140140", trail.source.trailId)
        assertEquals("MVV Wanderweg Dreieck", trail.title)
        assertFalse(trail.canSave)
        assertEquals("/api/v1/details/relation/2140140", waymarkedDetailRequest("2140140").url.encodedPath)
        assertTrue(parseWaymarkedListing("""{"results":[]}""", "Unnamed").isEmpty())
        assertTrue(runCatching { parseWaymarkedListing("{}", "Unnamed") }.isFailure)
    }

    @Test
    fun capturedMunichDetailProducesRealSaveableGeometry() {
        val json = javaClass.getResource("/discovery/waymarked-detail.json")!!.readText()
        val listing =
            parseWaymarkedListing(
                """{"results":[{"id":2140140,"type":"relation","name":"MVV Wanderweg Dreieck"}]}""",
                "Unnamed",
            ).single()
        val trail = parseWaymarkedDetail(json, listing)
        assertTrue(trail.canSave)
        assertTrue(trail.geometry.size > 100)
        assertEquals(
            48.1998247,
            trail.geometry
                .first()
                .location.latitude,
            0.00001,
        )
        assertEquals(
            11.6116934,
            trail.geometry
                .first()
                .location.longitude,
            0.00001,
        )
        val gpx = CompanionGpxRouteParser.parse(ByteArrayInputStream(publishedTrailGpx(trail)))
        assertEquals(trail.geometry, gpx.points)
        val broken = JsonParser.parseString(json).asJsonObject
        broken
            .getAsJsonObject("route")
            .getAsJsonArray("main")[0]
            .asJsonObject
            .getAsJsonArray("ways")[0]
            .asJsonObject
            .remove("geometry")
        assertFalse(parseWaymarkedDetail(broken.toString(), listing).canSave)
        val missingWays = JsonParser.parseString(json).asJsonObject
        missingWays
            .getAsJsonObject("route")
            .getAsJsonArray("main")[0]
            .asJsonObject
            .add("ways", JsonArray())
        assertFalse(parseWaymarkedDetail(missingWays.toString(), listing).canSave)
    }

    @Test
    fun boundsCrossingDateLineSplit() {
        assertEquals(2, waymarkedDiscoveryUrls(TrailDiscoveryQuery(GeoPoint(0.0, 179.99))).size)
    }

    @Test
    fun listingIsLazyAndSelectedDetailIsCached() =
        runBlocking {
            val paths = mutableListOf<String>()
            val fixture = javaClass.getResource("/discovery/waymarked-detail.json")!!.readText()
            val client =
                OkHttpClient
                    .Builder()
                    .addInterceptor { chain ->
                        val request = chain.request()
                        paths.add(request.url.encodedPath)
                        val body =
                            when (request.url.pathSegments.last()) {
                                "by_area" ->
                                    """{"results":[{"id":2140140,"type":"relation","name":"MVV Wanderweg Dreieck"}]}"""
                                "way-elevation" -> flatElevations(fixture)
                                else -> fixture
                            }
                        Response
                            .Builder()
                            .request(request)
                            .protocol(Protocol.HTTP_1_1)
                            .code(200)
                            .message("OK")
                            .body(body.toResponseBody())
                            .build()
                    }.build()
            try {
                val repository = waymarkedRepository(client)
                val found = repository.discover(TrailDiscoveryQuery(GeoPoint(48.1367362, 11.5386586)))
                assertEquals(listOf("/api/v1/list/by_area", "/api/v1/list/segments"), paths)
                val listed = found.trails.single().trail
                assertTrue(repository.detail(listed).canSave)
                assertTrue(repository.detail(listed).canSave)
                assertTrue(repository.summary(listed)!!.distanceMeters!! > 1000.0)
                val detailPath = "/api/v1/details/relation/2140140"
                assertEquals(listOf(detailPath, "$detailPath/way-elevation"), paths.drop(2))
            } finally {
                client.dispatcher.executorService.shutdown()
                client.connectionPool.evictAll()
            }
        }

    @Test
    fun providerDistinguishesEmptyMalformedHttpFailureAndTimeout() =
        runBlocking {
            val cases = listOf("empty", "malformed", "http", "timeout")
            for (scenario in cases) {
                val client =
                    OkHttpClient
                        .Builder()
                        .addInterceptor { chain ->
                            if (scenario == "timeout") throw SocketTimeoutException()
                            val body = if (scenario == "empty") """{"results":[]}""" else "{}"
                            Response
                                .Builder()
                                .request(chain.request())
                                .protocol(Protocol.HTTP_1_1)
                                .code(if (scenario == "http") 503 else 200)
                                .message("fixture")
                                .body(body.toResponseBody())
                                .build()
                        }.build()
                try {
                    val result =
                        runCatching {
                            waymarkedRepository(client)
                                .discover(TrailDiscoveryQuery(GeoPoint(48.1367362, 11.5386586)))
                        }
                    assertEquals(scenario == "empty", result.getOrNull()?.trails?.isEmpty() == true)
                    val failure = (result.exceptionOrNull() as? TrailDiscoveryException)?.failure
                    if (scenario == "timeout") assertEquals(TrailDiscoveryFailure.TIMED_OUT, failure)
                    if (scenario == "http") assertEquals(TrailDiscoveryFailure.SERVICE_UNAVAILABLE, failure)
                } finally {
                    client.dispatcher.executorService.shutdown()
                    client.connectionPool.evictAll()
                }
            }
        }

    private fun waymarkedRepository(client: OkHttpClient): TrailDiscoveryRepository {
        val provider = WaymarkedPublishedTrailProvider(TrailDiscoveryHttp(client), "Unnamed")
        return TrailDiscoveryRepository(provider)
    }

    /** The same height for every way of a detail response. */
    private fun flatElevations(detail: String): String {
        val ways =
            JsonParser
                .parseString(detail)
                .asJsonObject
                .getAsJsonObject("route")
                .getAsJsonArray("main")
                .flatMap { it.asJsonObject.getAsJsonArray("ways") }
                .map { it.asJsonObject }
        return ways.joinToString(",", """{"segments":{""", "}}") { way ->
            val line = way.getAsJsonObject("geometry").getAsJsonArray("coordinates")
            val samples =
                listOf(line.first(), line.last()).mapIndexed { index, point ->
                    val (x, y) = point.asJsonArray.map { it.asDouble }
                    """{"x":$x,"y":$y,"pos":${index * 100},"ele":500}"""
                }
            """"${way.get("id").asLong}":{"elevation":$samples}"""
        }
    }
}
