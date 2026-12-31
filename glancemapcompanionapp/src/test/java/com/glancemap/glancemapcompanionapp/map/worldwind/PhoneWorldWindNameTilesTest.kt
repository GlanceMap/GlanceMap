package com.glancemap.glancemapcompanionapp.map.worldwind

import com.glancemap.glancemapcompanionapp.map.maplibre.PHONE_NAMES_TILES_URL
import com.glancemap.glancemapcompanionapp.map.maplibre.phoneNameLayers
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.IOException

class PhoneWorldWindNameTilesTest {
    private val layers = phoneNameLayers(language = "fr", metric = true)
    private val tile = PhoneWorldWindTile(12, 2130, 1460)

    private fun read(
        vararg sources: ByteArray,
        at: PhoneWorldWindTile = tile,
    ) = phoneWorldWindNamesInTile(sources.reduce(ByteArray::plus), at, layers)

    @Test
    fun namesAreReadFromTheTileInTheOverlaysOrderOfImportance() {
        val names =
            read(
                vectorLayer(
                    "place",
                    point(2048, 2048, "class" to "village", "name" to "Haut Village", "rank" to 9L),
                    point(0, 0, "class" to "town", "name" to "Stadt", "name:fr" to "Ville", "rank" to 4L),
                    point(5, 5, "class" to "country", "name" to "Land"),
                    point(5, 5, "class" to "village"),
                ),
                vectorLayer(
                    "mountain_peak",
                    point(4000, 4000, "class" to "peak", "name" to "Hohe Spitze", "ele" to 2758L, "rank" to 1L),
                    point(9, 9, "class" to "saddle", "name:latin" to "Sattel", "name" to "Σέλλα"),
                    point(9, 9, "class" to "cliff", "name" to "Wand"),
                ),
                vectorLayer("building", point(1, 1, "class" to "town", "name" to "Haus")),
            )

        assertEquals(listOf("Ville", "Hohe Spitze\n2758 m", "Sattel", "Haut Village"), names.map { it.text })
        assertEquals(listOf("towns", "peaks", "passes", "villages"), names.map { layers[it.layer].id })
        assertEquals(listOf(4, 1, 0, 9), names.map { it.rank })

        val bounds = phoneWorldWindTileBounds(tile)
        val town = names.first()
        assertTrue(phoneWorldWindTile(town.latitude - 1e-6, town.longitude + 1e-6, 12) == tile)
        val peak = names[1]
        assertTrue(bounds.intersects(peak.latitude, peak.longitude, peak.latitude, peak.longitude))
        assertTrue(peak.latitude < town.latitude && peak.longitude > town.longitude)
    }

    @Test
    fun aRiverIsNamedHalfwayAlongItsLongestPiece() {
        val river =
            line(
                listOf(listOf(0 to 100, 40 to 100), listOf(0 to 2048, 1000 to 2048, 4000 to 2048)),
                "class" to "river",
                "name" to "Fluss",
                "rank" to 3L,
            )
        val name = read(vectorLayer("waterway", river)).single()
        val middle = read(vectorLayer("place", point(2000, 2048, "class" to "town", "name" to "x"))).single()

        assertEquals("rivers", layers[name.layer].id)
        assertEquals(middle.latitude, name.latitude, 1e-6)
        assertEquals(middle.longitude, name.longitude, 1e-6)
        // Rivers have no order of importance on the 2D maps either.
        assertEquals(0, name.rank)
        val tileMeters = 40_075_016.686 / 4096 * Math.cos(Math.toRadians(name.latitude))
        assertEquals(tileMeters * 4000 / 4096, name.lineMeters, tileMeters / 100)
    }

    @Test
    fun aTileOnlyBringsTheNamesShownAtItsZooms() {
        val places =
            vectorLayer(
                "place",
                point(1, 1, "class" to "village", "name" to "Dorf"),
                point(1, 1, "class" to "hamlet", "name" to "Weiler"),
            )
        assertEquals(emptyList<String>(), read(places, at = PhoneWorldWindTile(9, 266, 182)).map { it.text })
        assertEquals(listOf("Dorf"), read(places, at = PhoneWorldWindTile(10, 532, 365)).map { it.text })
        assertEquals(listOf("Dorf", "Weiler"), read(places, at = PhoneWorldWindTile(13, 4260, 2920)).map { it.text })
    }

    @Test
    fun longNamesBreakBetweenWords() {
        assertEquals("Mont", phoneWorldWindNameLines("Mont"))
        assertEquals("Saint-Martin-de-la-Montagne", phoneWorldWindNameLines("Saint-Martin-de-la-Montagne"))
        assertEquals("Große Hohe Vordere\nSpitze am See", phoneWorldWindNameLines("Große Hohe Vordere Spitze am See"))
    }

    @Test
    fun theTileAddressIsReadOnceFromItsDescription() =
        runBlocking {
            val asked = mutableListOf<String>()
            val description = """{"tiles":["https://tiles.example/planet/20260101/{z}/{x}/{y}.pbf"]}"""
            val tiles =
                nameTiles(asked) { url ->
                    when {
                        url == PHONE_NAMES_TILES_URL -> 200 to description
                        url.endsWith("/12/2130/1460.pbf") -> 200 to "tile"
                        else -> 404 to "none"
                    }
                }
            assertArrayEquals("tile".toByteArray(), tiles.load(tile))
            // The service has no tile where nothing is mapped; that is not a failure to repeat.
            assertEquals(0, tiles.load(PhoneWorldWindTile(12, 0, 0))?.size)
            assertEquals(
                listOf(
                    PHONE_NAMES_TILES_URL,
                    "https://tiles.example/planet/20260101/12/2130/1460.pbf",
                    "https://tiles.example/planet/20260101/12/0/0.pbf",
                ),
                asked,
            )
        }

    @Test
    fun aFailedLoadIsReportedAndCanBeRepeated() =
        runBlocking {
            val failures = mutableListOf<String>()
            var answer: () -> Pair<Int, String> = { throw IOException("offline") }
            val tiles = nameTiles(mutableListOf(), failures::add) { answer() }
            assertNull(tiles.load(tile))
            answer = { 503 to "" }
            assertNull(tiles.load(tile))
            answer = { 200 to "<html>" }
            assertNull(tiles.load(tile))
            assertEquals(listOf("error_IOException", "http_503", "description"), failures)
            answer = { 200 to """{"tiles":["https://tiles.example/{z}/{x}/{y}.pbf"]}""" }
            assertTrue(tiles.load(tile)!!.isNotEmpty())
        }

    private fun nameTiles(
        asked: MutableList<String>,
        onFailure: (String) -> Unit = {},
        answer: (String) -> Pair<Int, String>,
    ): PhoneWorldWindNameTiles {
        val http =
            OkHttpClient
                .Builder()
                .addInterceptor { chain ->
                    val url = chain.request().url.toString()
                    asked += url
                    val (code, body) = answer(url)
                    Response
                        .Builder()
                        .request(chain.request())
                        .protocol(Protocol.HTTP_1_1)
                        .code(code)
                        .message("")
                        .body(body.toResponseBody("text/plain".toMediaType()))
                        .build()
                }.build()
        return PhoneWorldWindNameTiles(http, onFailure)
    }
}

private class TestFeature(
    val type: Int,
    val geometry: List<Int>,
    val properties: List<Pair<String, Any>>,
)

private fun point(
    x: Int,
    y: Int,
    vararg properties: Pair<String, Any>,
) = TestFeature(1, listOf(1 or (1 shl 3), zigzag(x), zigzag(y)), properties.toList())

/** [pieces] are lines of points in tile units. */
private fun line(
    pieces: List<List<Pair<Int, Int>>>,
    vararg properties: Pair<String, Any>,
): TestFeature {
    var at = 0 to 0
    val geometry =
        pieces.flatMap { piece ->
            val moves =
                piece.map { next ->
                    listOf(zigzag(next.first - at.first), zigzag(next.second - at.second)).also { at = next }
                }
            listOf(1 or (1 shl 3)) + moves.first() + listOf(2 or ((piece.size - 1) shl 3)) + moves.drop(1).flatten()
        }
    return TestFeature(2, geometry, properties.toList())
}

private fun zigzag(value: Int): Int = (value shl 1) xor (value shr 31)

/** One layer of a vector tile, written as the format describes it; concatenated layers make a tile. */
private fun vectorLayer(
    name: String,
    vararg features: TestFeature,
): ByteArray {
    val keys = features.flatMap { it.properties }.map { it.first }.distinct()
    val values = features.flatMap { it.properties }.map { it.second }.distinct()
    val layer = ByteArrayOutputStream()
    layer.field(1, name.toByteArray())
    features.forEach { feature ->
        val body = ByteArrayOutputStream()
        body.field(2, packed(feature.properties.flatMap { listOf(keys.indexOf(it.first), values.indexOf(it.second)) }))
        body.number(3, feature.type.toLong())
        body.field(4, packed(feature.geometry))
        layer.field(2, body.toByteArray())
    }
    keys.forEach { layer.field(3, it.toByteArray()) }
    values.forEach { value ->
        val body = ByteArrayOutputStream()
        if (value is Long) body.number(4, value) else body.field(1, value.toString().toByteArray())
        layer.field(4, body.toByteArray())
    }
    layer.number(5, 4096)
    layer.number(15, 2)
    return ByteArrayOutputStream().apply { field(3, layer.toByteArray()) }.toByteArray()
}

private fun packed(values: List<Int>): ByteArray {
    val bytes = ByteArrayOutputStream()
    values.forEach { bytes.varint(it.toLong()) }
    return bytes.toByteArray()
}

private fun ByteArrayOutputStream.field(
    number: Int,
    bytes: ByteArray,
) {
    varint((number shl 3 or 2).toLong())
    varint(bytes.size.toLong())
    write(bytes)
}

private fun ByteArrayOutputStream.number(
    number: Int,
    value: Long,
) {
    varint((number shl 3).toLong())
    varint(value)
}

private fun ByteArrayOutputStream.varint(value: Long) {
    var left = value
    while (left >= 0x80) {
        write((left and 0x7F or 0x80).toInt())
        left = left shr 7
    }
    write(left.toInt())
}
