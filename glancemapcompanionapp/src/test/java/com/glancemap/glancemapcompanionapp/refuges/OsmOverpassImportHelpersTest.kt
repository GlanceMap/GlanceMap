package com.glancemap.glancemapcompanionapp.refuges

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.net.SocketTimeoutException

class OsmOverpassImportHelpersTest {
    private val smallTile = BBox(minLon = 6.0, minLat = 45.0, maxLon = 6.05, maxLat = 45.05)
    private val largeTile = BBox(minLon = 6.0, minLat = 45.0, maxLon = 7.0, maxLat = 46.0)
    private val huts = OsmPoiImportCategory("huts", 0, mapOf("tourism" to setOf("alpine_hut")))

    @Test
    fun `free flying imports distinguish takeoffs and landings and retain site details`() {
        val categories = resolveOsmPoiImportCategories(setOf("free_flying_takeoff", "free_flying_landing"))
        val query = OsmOverpassQueries.buildOverpassQuery(smallTile, categories)
        assertTrue(query.contains("[\"free_flying:site\"=\"takeoff\"]"))
        assertTrue(query.contains("[\"free_flying:site\"=\"landing\"]"))
        val selected = categories.map { it.id }.toSet()
        assertEquals(
            "Free flying takeoffs",
            classifyOsmOverpassPoi(mapOf("free_flying:site" to "takeoff"), selected),
        )
        assertEquals(
            "Free flying landings",
            classifyOsmOverpassPoi(mapOf("free_flying:site" to "landing"), selected),
        )
        assertEquals(null, classifyOsmOverpassPoi(mapOf("free_flying:site" to "takeoff"), setOf("parking")))
        val tags =
            buildOsmOverpassOutputTags(
                mapOf("free_flying:site" to "takeoff", "free_flying:paragliding" to "no", "access" to "private"),
                "Free flying takeoffs",
                "node",
                1,
            )
        assertEquals("takeoff", tags["free_flying:site"])
        assertEquals("no", tags["free_flying:paragliding"])
        assertEquals("private", tags["access"])
    }

    @Test
    fun `poi query keeps the original overpass text`() {
        val bbox = BBox(minLon = 6.0, minLat = 45.0, maxLon = 6.5, maxLat = 45.5)

        assertEquals(
            "          [out:json][timeout:40][maxsize:67108864];\n" +
                "          (\n" +
                "            node[\"tourism\"=\"alpine_hut\"](45.0,6.0,45.5,6.5);\n" +
                "way[\"tourism\"=\"alpine_hut\"](45.0,6.0,45.5,6.5);\n" +
                "relation[\"tourism\"=\"alpine_hut\"](45.0,6.0,45.5,6.5);\n" +
                "          );\n" +
                "          out center tags qt;",
            OsmOverpassQueries.buildOverpassQuery(bbox, listOf(huts)),
        )
    }

    @Test
    fun `count query uses the shorter timeout and count output`() {
        val query = OsmOverpassQueries.buildOverpassCountQuery(smallTile, listOf(huts))

        assertTrue(query.contains("[out:json][timeout:25][maxsize:67108864];"))
        assertTrue(query.endsWith("out count;"))
    }

    @Test
    fun `status endpoint sits next to the interpreter`() {
        assertEquals("https://overpass-api.de/api/status", overpassStatusEndpoint())
    }

    @Test
    fun `file names are made safe and end in poi`() {
        assertEquals("osm-overpass.poi", normalizeOsmOverpassFileName("  "))
        assertEquals("alps_huts.poi", normalizeOsmOverpassFileName("alps/huts"))
        assertEquals("my_area.POI", normalizeOsmOverpassFileName("my area.POI"))
        assertEquals("osm-overpass.poi", normalizeOsmOverpassFileName("///"))
    }

    @Test
    fun `bbox query param is lon lat order`() {
        assertEquals("6.0,45.0,6.05,45.05", smallTile.asRefugesQueryParam())
    }

    @Test
    fun `output tags keep whitelisted keys and first website and trim description`() {
        val tags =
            buildOsmOverpassOutputTags(
                rawTags =
                    mapOf(
                        "name" to " Refuge ",
                        "tourism" to "alpine_hut",
                        "ele" to "2100",
                        "operator" to "CAF",
                        "contact:website" to "https://hut.example",
                        "url" to "https://other.example",
                        "description" to "x".repeat(500),
                    ),
                categoryName = "Alpine Huts",
                elementType = "node",
                elementId = 42L,
            )

        assertEquals(
            listOf("name", "tourism", "ele", "website", "description", "source", "osm:id"),
            tags.keys.toList(),
        )
        assertEquals("Refuge", tags["name"])
        assertEquals("https://hut.example", tags["website"])
        assertEquals(420, tags["description"]?.length)
        assertEquals("openstreetmap", tags["source"])
        assertEquals("node/42", tags["osm:id"])
    }

    @Test
    fun `output tags fall back to category name and skip id without type`() {
        val tags = buildOsmOverpassOutputTags(emptyMap(), "Water", elementType = "", elementId = 7L)

        assertEquals(mapOf("name" to "OSM Water", "source" to "openstreetmap"), tags)
    }

    @Test
    fun `progress segments split evenly and clamp`() {
        val segment = OsmOverpassProgressSegment(start = 8.0, end = 92.0)

        assertEquals(OsmOverpassProgressSegment(start = 29.0, end = 50.0), segment.split(1, 4))
        assertEquals(8, segment.percentAt(-1.0))
        assertEquals(92, segment.percentAt(2.0))
        assertEquals(OsmOverpassProgressSegment(start = 8.0, end = 92.0), segment.split(0, 0))
        assertEquals(0.5, interpolatePhase(0.0, 1.0, 0.5), 0.0)
        assertEquals(1.0, interpolatePhase(0.0, 1.0, 3.0), 0.0)
    }

    @Test
    fun `status messages name the tile and counts`() {
        assertEquals("OpenStreetMap", buildTileLabel(1, 1))
        assertEquals("OpenStreetMap area 2/3", buildTileLabel(2, 3))
        assertEquals("Parsing OSM… 1,200/2,500", buildTileParseStatus("OSM", 1_200, 2_500))
        assertEquals("Parsing OSM…", buildTileParseStatus("OSM", 0, 0))
        assertEquals(
            "Imported OpenStreetMap area 1/2… 1,234 POI so far",
            buildTileCompletedStatus(1, 2, 1_234),
        )
        assertEquals("OpenStreetMap data received… 5 POI", buildTileCompletedStatus(1, 1, 5))
        assertEquals("About 3,000 POIs found. Importing now.", buildPoiCountPreflightMessage(3_000))
        assertEquals(
            "About 5,000 POIs found. Large import, trying anyway.",
            buildPoiCountPreflightMessage(5_000),
        )
        assertEquals("Retrying OSM (2/3)…", buildTileRetryStatus("OSM", 2))
    }

    @Test
    fun `busy retry status prefers the announced slot wait`() {
        assertEquals(
            "OpenStreetMap waiting about 9s for a free slot for OSM (2/3)…",
            buildTileBusyRetryStatus("OSM", 2, status(nextSlotSeconds = 9, slotsAvailable = 1, message = "x")),
        )
        assertEquals(
            "OpenStreetMap retrying while a slot is available for OSM (2/3)…",
            buildTileBusyRetryStatus("OSM", 2, status(slotsAvailable = 1)),
        )
        assertEquals(
            "OpenStreetMap server busy (0 slots) for OSM (3/3)…",
            buildTileBusyRetryStatus("OSM", 3, status(slotsAvailable = 0, message = "0 slots")),
        )
        assertEquals("OpenStreetMap server busy for OSM (2/3)…", buildTileBusyRetryStatus("OSM", 2, null))
    }

    @Test
    fun `retry delay uses backoff or the capped slot wait`() {
        assertEquals(3_000L, resolveRetryDelayMs(2, null))
        assertEquals(3_000L, resolveRetryDelayMs(2, status(nextSlotSeconds = 1)))
        assertEquals(9_500L, resolveRetryDelayMs(1, status(nextSlotSeconds = 9)))
        assertEquals(15_500L, resolveRetryDelayMs(1, status(nextSlotSeconds = 60)))
    }

    @Test
    fun `retry and status inspection follow the error type`() {
        assertTrue(shouldRetryRequest(OverpassHttpException("busy", 429)))
        assertFalse(shouldRetryRequest(OverpassHttpException("bad", 400)))
        assertTrue(shouldRetryRequest(SocketTimeoutException()))
        assertTrue(shouldRetryRequest(IOException()))
        assertFalse(shouldRetryRequest(IllegalStateException()))

        assertTrue(shouldInspectOverpassStatus(OverpassHttpException("busy", 429)))
        assertTrue(shouldInspectOverpassStatus(OverpassHttpException("gateway", 504)))
        assertFalse(shouldInspectOverpassStatus(OverpassHttpException("server", 500)))
        assertTrue(shouldInspectOverpassStatus(OverpassHeaderWaitTimeoutException("wait", IOException())))
        assertFalse(shouldInspectOverpassStatus(SocketTimeoutException()))
    }

    @Test
    fun `adaptive split is preferred only for splittable tiles under load`() {
        val timeout = OverpassHeaderWaitTimeoutException("wait", IOException())

        assertFalse(shouldPreferAdaptiveSplit(smallTile, timeout, 1, null))
        assertTrue(shouldPreferAdaptiveSplit(largeTile, timeout, 1, null))
        assertTrue(shouldPreferAdaptiveSplit(largeTile, OverpassHttpException("gateway", 504), 1, null))
        val busy = OverpassHttpException("busy", 429)
        assertFalse(shouldPreferAdaptiveSplit(largeTile, busy, 1, status(nextSlotSeconds = 12)))
        assertTrue(shouldPreferAdaptiveSplit(largeTile, busy, 1, status(nextSlotSeconds = 13)))
        assertFalse(shouldPreferAdaptiveSplit(largeTile, OverpassHttpException("server", 500), 1, null))
        assertTrue(shouldPreferAdaptiveSplit(largeTile, OverpassHttpException("server", 500), 2, null))
        assertFalse(shouldPreferAdaptiveSplit(largeTile, SocketTimeoutException(), 1, null))
        assertTrue(shouldPreferAdaptiveSplit(largeTile, SocketTimeoutException(), 2, null))
        assertFalse(shouldPreferAdaptiveSplit(largeTile, IOException(), 3, null))
    }

    @Test
    fun `throwable summary falls back to the class name`() {
        assertEquals("boom", summarizeThrowable(IOException(" boom ")))
        assertEquals("IOException", summarizeThrowable(IOException()))
    }

    private fun status(
        nextSlotSeconds: Int? = null,
        slotsAvailable: Int? = null,
        message: String = "",
    ): OverpassStatusSummary =
        OverpassStatusSummary(
            rateLimit = null,
            slotsAvailable = slotsAvailable,
            nextSlotSeconds = nextSlotSeconds,
            message = message,
        )
}
