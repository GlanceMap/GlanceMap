package com.glancemap.glancemapcompanionapp.discovery

import com.glancemap.trailcore.geo.GeoPoint
import com.google.gson.JsonParser
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class SwissTrailProviderTest {
    private val query = TrailDiscoveryQuery(GeoPoint(46.65, 7.95), radiusMeters = 8000)
    private val requests = mutableListOf<Request>()

    /** A null answer is a server error. */
    private var answer: (Request) -> String? = { null }
    private val client =
        OkHttpClient
            .Builder()
            .addInterceptor { chain ->
                requests += chain.request()
                val body = answer(chain.request())
                Response
                    .Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(if (body == null) 503 else 200)
                    .message("fixture")
                    .body(body.orEmpty().toResponseBody())
                    .build()
            }.build()
    private val provider = SwissTrailProvider(TrailDiscoveryHttp(client), "fr")

    @After
    fun tearDown() {
        client.dispatcher.executorService.shutdown()
        client.connectionPool.evictAll()
    }

    @Test
    fun aStageIsATrailOfItsOwnWithItsSignPageAndCredit() {
        val alpina = route("1.11", "Via Alpina (A - B)", stage = true, STRAIGHT)
        answer = { results(alpina, route("345.00", "Round", false, ROUND)) }
        val (stage, loop) = discover().trails

        assertEquals("ch:1.11", stage.trail.id)
        assertEquals("Via Alpina (A - B)", stage.trail.title)
        assertTrue(stage.trail.isStage)
        assertFalse(stage.trail.longDistance)
        assertEquals(TrailSign("1", TrailSignColor.GREEN, TrailSignColor.WHITE), stage.trail.sign)
        assertEquals("https://schweizmobil.ch/fr/suisse-a-pied/route-1/etape-11", stage.trail.source.url)
        assertEquals(TrailOrigin.SWITZERLAND, stage.trail.source.origin)
        assertEquals(GeoPoint(46.65, 7.90), stage.ends?.start)
        assertEquals(false, stage.ends?.isLoop)

        assertFalse(loop.trail.isStage)
        assertEquals("https://schweizmobil.ch/fr/suisse-a-pied/route-345", loop.trail.source.url)
        assertEquals(true, loop.ends?.isLoop)
        // The provider gives no grade, so none is made up.
        assertNull(loop.trail.difficulty)
    }

    @Test
    fun aSearchIsOneBoundedRequestForTheArea() {
        answer = { results(route("345.00", "Round", false, ROUND)) }
        assertTrue(discover().complete)

        val url = requests.single().url
        assertEquals("api3.geo.admin.ch", url.host)
        assertEquals("all:ch.astra.wanderland", url.queryParameter("layers"))
        assertEquals("60", url.queryParameter("limit"))
        val box = url.queryParameter("geometry")!!.split(',').map(String::toDouble)
        assertEquals(16_000.0, (box[3] - box[1]) * 111_195, 10.0)
        assertTrue(box[0] < 7.95 && box[2] > 7.95)
    }

    @Test
    fun aFullListIsAskedAgainCloserSoNearRoutesAreNotMissed() {
        val far = (1..60).map { route("$it.00", "Far $it", false, STRAIGHT) }.toTypedArray()
        answer = { if (requests.size == 1) results(*far) else results(route("900.00", "Near", false, ROUND)) }
        val found = discover()

        assertEquals(2, requests.size)
        assertEquals(
            "Near",
            found.trails
                .first()
                .trail.title,
        )
        assertEquals(61, found.trails.size)
        assertFalse(found.complete)
    }

    @Test
    fun aBrokenRecordOnlyLosesItsOwnTrailAndABrokenAnswerFails() {
        answer = { results("""{"featureId":"7.01"}""", route("345.00", "Round", false, ROUND)) }
        assertEquals(listOf("ch:345.00"), discover().trails.map { it.trail.id })
        answer = { results("""{"featureId":"../1"}""") }
        assertTrue(runCatching { discover() }.exceptionOrNull() is IOException)
        answer = { null }
        assertTrue(runCatching { discover() }.exceptionOrNull() is TrailDiscoveryException)
    }

    @Test
    fun theLengthNeedsNoRequestAndHeightsNeedOne() {
        answer = { if (it.method == "POST") heightsFor(it) else results(route("345.00", "Round", false, ROUND)) }
        val trail = discover().trails.single().trail
        val short = detail(trail, heights = false)
        assertEquals(1, requests.size)
        assertEquals(4, short.geometry.size)
        assertTrue(short.canSave)
        assertEquals(true, short.isLoop)
        assertFalse(short.hasReliableClimb)

        val whole = detail(trail, heights = true)
        assertEquals("/rest/services/profile.json", requests.last().url.encodedPath)
        assertTrue(whole.hasReliableClimb)
        assertEquals(short.distanceMeters!!, whole.distanceMeters!!, 0.1)
    }

    @Test
    fun withoutHeightsTheTrailStillHasItsLine() {
        answer = { if (it.method == "POST") null else results(route("345.00", "Round", false, ROUND)) }
        val whole = detail(discover().trails.single().trail, heights = true)
        assertTrue(whole.canSave)
        assertFalse(whole.hasElevation)
    }

    @Test
    fun aTrailFromAnEarlierSearchIsReadByItsNumber() {
        answer = { results(route("345.00", "Round", false, ROUND)) }
        val trail = discover().trails.single().trail
        answer = { """{"feature":${route("345.00", "Round", false, ROUND)}}""" }
        val later = SwissTrailProvider(TrailDiscoveryHttp(client), "en")

        assertEquals(4, runBlocking { later.detail(trail, heights = false) }.geometry.size)
        assertTrue(
            requests
                .last()
                .url.encodedPath
                .endsWith("/ch.astra.wanderland/345.00"),
        )
    }

    @Test
    fun theSavedFileNamesTheSourceItsOwnerAndPage() {
        answer = { results(route("345.00", "Round", false, ROUND)) }
        val gpx = publishedTrailGpx(detail(discover().trails.single().trail, heights = false)).toString(Charsets.UTF_8)

        assertTrue("SchweizMobil" in gpx)
        assertTrue("Federal Roads Office FEDRO" in gpx)
        assertTrue("https://schweizmobil.ch/fr/suisse-a-pied/route-345" in gpx)
    }

    private fun discover() = runBlocking { provider.discover(query) }

    private fun detail(
        trail: PublishedTrail,
        heights: Boolean,
    ) = runBlocking { provider.detail(trail, heights) }

    private fun results(vararg routes: String) = """{"results":[${routes.joinToString(",")}]}"""

    private fun route(
        id: String,
        title: String,
        stage: Boolean,
        line: String,
    ): String {
        val number = id.substringBefore('.')
        val fields = """"chmobil_title":"$title","chmobil_route_number":$number,"chmobil_has_segment":$stage"""
        val geometry = """{"type":"MultiLineString","coordinates":[[$line]]}"""
        return """{"type":"Feature","featureId":"$id","geometry":$geometry,"properties":{$fields}}"""
    }

    /** Rises one metre from each point sent to the next. */
    private fun heightsFor(request: Request): String {
        val sent = Buffer().also { request.body!!.writeTo(it) }.readUtf8()
        val points =
            JsonParser
                .parseString(sent)
                .asJsonObject
                .getAsJsonArray("coordinates")
                .map { it.asJsonArray }
        return points
            .mapIndexed { index, point ->
                """{"alts":{"COMB":${1000 + index}},"dist":$index,"easting":${point[0]},"northing":${point[1]}}"""
            }.joinToString(",", "[", "]")
    }

    private companion object {
        const val STRAIGHT = "[7.90,46.65],[7.95,46.65],[8.00,46.66]"

        /** With a point twice, as in the real data. */
        const val ROUND = "[7.95,46.65],[7.96,46.65],[7.96,46.65],[7.96,46.66],[7.95,46.65]"
    }
}
