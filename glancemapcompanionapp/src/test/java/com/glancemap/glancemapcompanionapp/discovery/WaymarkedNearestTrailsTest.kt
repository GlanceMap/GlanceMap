package com.glancemap.glancemapcompanionapp.discovery

import com.glancemap.trailcore.geo.GeoPoint
import kotlinx.coroutines.runBlocking
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Which trails a search keeps, and in which order. */
class WaymarkedNearestTrailsTest {
    private val query = TrailDiscoveryQuery(GeoPoint(0.0, 0.0))
    private val requests = mutableListOf<HttpUrl>()

    @Test
    fun trailsAreOrderedByHowCloseTheyPassAndUnnamedOnesComeLast() {
        val found = listing(record(1, "Far"), record(2, null), record(3, "Near"))
        val results = discover { url -> if (url.isListing) found else lines(1 to 4000, 2 to 10, 3 to 300) }

        assertEquals(listOf("Near", "Far", "Unnamed"), results.map { it.title })
        assertEquals("1,2,3", requests.last().queryParameter("relations"))
    }

    @Test
    fun aBusyAreaIsListedAgainCloserSoLocalTrailsAreNotDropped() {
        val important = (1..100).map { record(it, "Long distance $it") }.toTypedArray()
        val results =
            discover { url ->
                when {
                    !url.isListing -> lines(*((1..100).map { it to 5000 + it } + (500 to 20)).toTypedArray())
                    requests.size == 1 -> listing(*important)
                    else -> listing(record(500, "Village walk"), record(1, "Long distance 1"))
                }
            }

        assertEquals("Village walk", results.first().title)
        assertEquals(DISCOVERY_RESULT_LIMIT, results.size)
        assertEquals(listOf(true, true, false), requests.map { it.isListing })
        assertTrue(requests[1].eastMeters < requests[0].eastMeters * 0.6)
    }

    @Test
    fun anEmptyAreaNeedsOneListAndNoLines() {
        assertEquals(0, discover { listing() }.size)
        assertEquals(1, requests.size)
    }

    @Test
    fun withoutLinesTheTrailsAreStillShown() {
        val results = discover { url -> if (url.isListing) listing(record(1, "A"), record(2, "B")) else null }

        assertEquals(listOf("A", "B"), results.map { it.title })
    }

    @Test
    fun distanceIsMeasuredToTheLineItselfAndAcrossTheDateLine() {
        val crossing = lines(1 to 250)
        assertEquals(250.0, parseWaymarkedLines(crossing).getValue("osm:1").metersFrom(GeoPoint(0.0, 0.0))!!, 1.0)

        val east = MERCATOR_LIMIT - 100
        val json = feature(1, """{"type":"LineString","coordinates":[[$east,-50],[$east,50]]}""")
        val center = GeoPoint(0.0, -180.0)
        assertEquals(100.0, parseWaymarkedLines("""{"features":[$json]}""").getValue("osm:1").metersFrom(center)!!, 1.0)
    }

    private val HttpUrl.isListing get() = encodedPath.endsWith("by_area")
    private val HttpUrl.eastMeters get() = queryParameter("bbox")!!.split(',')[2].toDouble()

    private fun record(
        id: Int,
        name: String?,
    ) = """{"id":$id,"type":"relation"${name?.let { ""","name":"$it"""" }.orEmpty()}}"""

    private fun listing(vararg records: String) = """{"results":[${records.joinToString(",")}]}"""

    private fun feature(
        id: Int,
        geometry: String,
    ) = """{"type":"Feature","id":$id,"geometry":$geometry}"""

    /** North-south lines, each passing the given distance east of the centre. */
    private fun lines(vararg trails: Pair<Int, Int>) =
        trails.joinToString(",", """{"features":[""", "]}") { (id, east) ->
            feature(id, """{"type":"MultiLineString","coordinates":[[[$east,-9000],[$east,9000]]]}""")
        }

    /** A null answer is a server error. */
    private fun discover(answer: (HttpUrl) -> String?): List<PublishedTrail> {
        val client =
            OkHttpClient
                .Builder()
                .addInterceptor { chain ->
                    val url = chain.request().url
                    requests += url
                    val body = answer(url)
                    Response
                        .Builder()
                        .request(chain.request())
                        .protocol(Protocol.HTTP_1_1)
                        .code(if (body == null) 503 else 200)
                        .message("fixture")
                        .body(body.orEmpty().toResponseBody())
                        .build()
                }.build()
        return try {
            val view = TrailMapView(query.center, 9000.0)
            val found =
                runBlocking { WaymarkedPublishedTrailProvider(TrailDiscoveryHttp(client), "Unnamed").discover(query) }
            TrailSearch(view, found).trailsIn(view).map { it.trail }
        } finally {
            client.dispatcher.executorService.shutdown()
            client.connectionPool.evictAll()
        }
    }
}
