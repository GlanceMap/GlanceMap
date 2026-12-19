package com.glancemap.glancemapcompanionapp.map.poi

import com.glancemap.glancemapcompanionapp.map.poi.PoiDescriptionPart.Link
import com.glancemap.glancemapcompanionapp.map.poi.PoiDescriptionPart.Text
import com.glancemap.glancemapcompanionapp.refuges.POI_FULL_DESCRIPTION_TAG
import com.glancemap.glancemapcompanionapp.refuges.PoiSqlitePoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PoiDescriptionPartTest {
    @Test
    fun emptyOrBlankDescriptionHasNoParts() {
        assertTrue(parsePoiDescription(null).isEmpty())
        assertTrue(parsePoiDescription(" \n\t ").isEmpty())
    }

    @Test
    fun plainTextKeepsLineBreaksAndDropsExtraBlankLines() {
        val parts = parsePoiDescription("  Small shelter  \r\nStove   inside\n\n\n\nNo water ")

        assertEquals(listOf(Text("Small shelter\nStove inside\n\nNo water")), parts)
    }

    @Test
    fun storedLineSeparatorsAndHtmlBreaksBecomeLineBreaks() {
        assertEquals(listOf(Text("One\nTwo\nThree")), parsePoiDescription("One\u2028Two<br/>Three"))
    }

    @Test
    fun htmlEntitiesAreDecodedButTagsStayLiteral() {
        val parts = parsePoiDescription("Hut &amp; spring, l&#039;abri &#x263A; &quot;ok&quot; <b>bold</b> &bogus;")

        assertEquals(listOf(Text("Hut & spring, l'abri ☺ \"ok\" <b>bold</b> &bogus;")), parts)
    }

    @Test
    fun bbcodeUrlBecomesALinkNamedByItsLabel() {
        val parts = parsePoiDescription("Owner: [url=https://example.org/owner]Valley council[/url].")

        assertEquals(
            listOf(Text("Owner: "), Link("Valley council", "https://example.org/owner"), Text(".")),
            parts,
        )
    }

    @Test
    fun bbcodeWithoutTargetUsesItsLabelAndStyleTagsAreRemoved() {
        val parts = parsePoiDescription("[b]See[/b] [URL]http://example.org/a[/URL]")

        assertEquals(listOf(Text("See "), Link("http://example.org/a", "http://example.org/a")), parts)
    }

    @Test
    fun linkToAnythingButTheWebStaysPlainText() {
        val parts = parsePoiDescription("[url=javascript:alert(1)]Click[/url] and [url=file:///etc]files[/url]")

        assertEquals(listOf(Text("Click and files")), parts)
    }

    @Test
    fun bareUrlsBecomeLinksWithoutTrailingPunctuation() {
        val parts = parsePoiDescription("Map: https://example.org/map?a=1. Also (see http://example.org/x).")

        assertEquals(
            listOf(
                Text("Map: "),
                Link("https://example.org/map?a=1", "https://example.org/map?a=1"),
                Text(". Also (see "),
                Link("http://example.org/x", "http://example.org/x"),
                Text(")."),
            ),
            parts,
        )
    }

    @Test
    fun internationalAndLabelledPhoneNumbersBecomeTelLinks() {
        val parts = parsePoiDescription("Téléphone : +99 123 456 78\nTel. 01 23 45 67 89\nAltitude 2150 m")

        assertEquals(
            listOf(
                Text("Téléphone : "),
                Link("+99 123 456 78", "tel:+9912345678"),
                Text("\nTel. "),
                Link("01 23 45 67 89", "tel:0123456789"),
                Text("\nAltitude 2150 m"),
            ),
            parts,
        )
    }

    @Test
    fun yearsCoordinatesAndShortNumbersAreNotPhoneNumbers() {
        val text = "Built 1998-2004, at 42.12345 1.54321, 8 places, code AD100, +12 34"

        assertEquals(listOf(Text(text)), parsePoiDescription(text))
    }

    @Test
    fun emailAddressesBecomeMailtoLinks() {
        val parts = parsePoiDescription("Mail : warden_hut@example.org")

        assertEquals(listOf(Text("Mail : "), Link("warden_hut@example.org", "mailto:warden_hut@example.org")), parts)
    }

    @Test
    fun collapsedTextIsOneLineWithLinkLabels() {
        val parts = parsePoiDescription("Sleeps 4\nOwner: [url=https://example.org]Council[/url]\n\nTel +99 1234 5678")

        assertEquals("Sleeps 4 Owner: Council Tel +99 1234 5678", parts.collapsedText())
    }

    @Test
    fun sourceHostDropsWwwAndRejectsOtherSchemes() {
        assertEquals("refuges.example", poiSourceHost(" https://www.Refuges.example/point/12/ "))
        assertEquals("example.org", poiSourceHost("http://example.org"))
        assertNull(poiSourceHost("javascript:alert(1)"))
        assertNull(poiSourceHost("ftp://example.org/file"))
        assertNull(poiSourceHost(null))
    }

    @Test
    fun mapPoiPrefersTheStoredFullTextAndFallsBackToTheShortOne() {
        val shortTags =
            mapOf("name" to "Hut", "tourism" to "alpine_hut", "refuges_info:description" to "Sleeps 6 Stove")
        val fullTags = shortTags + (POI_FULL_DESCRIPTION_TAG to "Sleeps 6\u2028Stove")

        assertEquals("Sleeps 6 Stove", storedPoint(shortTags).toPhoneMapPoi("alps.poi")?.description)
        assertEquals("Sleeps 6\nStove", storedPoint(fullTags).toPhoneMapPoi("alps.poi")?.description)
        assertNull(storedPoint(mapOf("name" to "Hut")).toPhoneMapPoi("alps.poi")?.description)
    }

    private fun storedPoint(tags: Map<String, String>) =
        PoiSqlitePoint(
            sourceId = 1L,
            lat = 45.0,
            lon = 6.0,
            categoryName = "Huts",
            tags = tags,
        )
}
