package com.glancemap.glancemapcompanionapp.refuges

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class RefugesGeoJsonFieldsTest {
    private val allTypes = RefugesGeoJsonPoiImporter.defaultPointTypeIds()

    @Test
    fun bboxParsesTrimmedValuesInLonLatOrder() {
        assertEquals(
            BBox(minLon = 5.5, minLat = 44.0, maxLon = 6.5, maxLat = 45.25),
            parseBbox(" 5.5, 44.0 ,6.5,45.25 "),
        )
    }

    @Test
    fun bboxRejectsMalformedInvertedOutOfRangeAndOversizedAreas() {
        val messages =
            listOf("5,44,6", "5,x,6,45", "6,44,5,45", "-181,44,-179,45", "0,0,21,1", "0,0,11,11.5").map {
                assertThrows(IllegalArgumentException::class.java) { parseBbox(it) }.message
            }

        assertEquals(
            listOf(
                "BBox must be: minLon,minLat,maxLon,maxLat",
                "Invalid minLat in bbox.",
                "BBox min values must be smaller than max values.",
                "BBox coordinates are out of valid range.",
                "Selected area is too large. Please choose a smaller region.",
                "Selected area is too large. Please choose a smaller region.",
            ),
            messages,
        )
    }

    @Test
    fun bboxRejectsNonFiniteCoordinates() {
        listOf("5,NaN,6,45", "NaN,NaN,NaN,NaN", "-Infinity,44,6,45", "5,44,Infinity,45").forEach {
            assertEquals(
                it,
                "BBox coordinates are out of valid range.",
                assertThrows(IllegalArgumentException::class.java) { parseBbox(it) }.message,
            )
        }
    }

    @Test
    fun bboxUsesTheGivenSpanLimits() {
        assertEquals(BBox(0.0, 0.0, 6.0, 1.0), parseBbox("0,0,6,1"))
        assertEquals(
            "Selected area is too large. Please choose a smaller region.",
            assertThrows(IllegalArgumentException::class.java) {
                parseBbox("0,0,6,1", maxLonSpanDegrees = 5.0, maxLatSpanDegrees = 4.0, maxAreaDegrees = 12.0)
            }.message,
        )
    }

    @Test
    fun tagDataKeepsOrderAndSanitizesKeysAndValues() {
        val point =
            ResolvedPoint(
                id = 1L,
                lat = 45.0,
                lon = 6.0,
                name = "Refuge\ndu Lac",
                typeLabel = "refuge gardé",
                typeSym = "",
                icon = "",
                website = null,
                elevation = 0,
                sleepingPlaces = 12,
                state = " ",
                shortDescription = "Open in summer",
                poiKey = "tourism",
                poiValue = "alpine_hut",
                categoryId = 2,
                sourceId = 42L,
            )

        assertEquals(
            listOf(
                "name=Refuge du Lac",
                "tourism=alpine_hut",
                "source=refuges.info",
                "refuges_info:id=42",
                "refuges_info:type=refuge gardé",
                "capacity=12",
                "refuges_info:places=12",
                "refuges_info:description=Open in summer",
            ),
            buildTagData(point).split("\r"),
        )
        assertEquals("a_b:c-d_e", sanitizeTagKey(" a b:c-d_e "))
        assertEquals("tag", sanitizeTagKey("  "))
    }

    @Test
    fun shortDescriptionStripsMarkupAndEntitiesAndCapsLength() {
        assertEquals(
            "Eau & bois \"sec\" l'hiver",
            sanitizeShortDescription("<p>Eau &amp; bois</p><br/> &quot;sec&quot; l&#39;hiver"),
        )
        assertNull(sanitizeShortDescription("<p> &nbsp; </p>"))
        assertEquals(420, sanitizeShortDescription("x".repeat(500))?.length)
    }

    @Test
    fun fileNamesBecomePoiFilesWithSafeCharacters() {
        assertEquals("Ecrins_2026.poi", normalizeFileName(" Ecrins 2026 "))
        assertEquals("a_b.POI", normalizeFileName("a/b.POI"))
        assertEquals("refuges-info.poi", normalizeFileName(" /// "))
    }

    @Test
    fun typePointIdsFallBackToAllAndQueryUsesAllForTheFullSet() {
        assertEquals(allTypes, parseStoredTypePointIds(null))
        assertEquals(allTypes, parseStoredTypePointIds("tous"))
        assertEquals(allTypes, parseStoredTypePointIds("999, x"))
        assertEquals(setOf(7, 10), parseStoredTypePointIds(" 7,10,999"))
        assertEquals(allTypes, normalizeTypePointIds(emptySet()))
        assertEquals("all", toTypePointQueryValue(allTypes))
        assertEquals("7,10", toTypePointQueryValue(setOf(10, 7, 999)))
    }
}
