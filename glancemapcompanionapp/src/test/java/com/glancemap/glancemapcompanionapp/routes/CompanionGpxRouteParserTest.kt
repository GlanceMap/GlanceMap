package com.glancemap.glancemapcompanionapp.routes

import com.glancemap.trailcore.profile.TrailGuidanceHintSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.InputStream

class CompanionGpxRouteParserTest {
    @Test
    fun `contents of a waypoint-only GPX can be read while route parsing still rejects it`() {
        val xml = """<gpx version="1.1"><wpt lat="46.5" lon="11.9"><name>Hut</name></wpt></gpx>"""
        val parsed = CompanionGpxRouteParser.parseContents(ByteArrayInputStream(xml.toByteArray()))
        assertTrue(parsed.points.isEmpty())
        assertEquals("Hut", parsed.waypoints.single().title)
        assertTrue(runCatching { parseGpx(xml) }.isFailure)
    }

    @Test
    fun `rejects document types in utf16 gpx`() {
        val xml =
            """<?xml version="1.0" encoding="UTF-16"?><!DOCTYPE gpx [<!ENTITY title "test">]>
                <gpx><metadata><name>&title;</name></metadata>
                <rte><rtept lat="1" lon="1"/><rtept lat="2" lon="2"/></rte></gpx>"""
        val result =
            runCatching { CompanionGpxRouteParser.parse(ByteArrayInputStream(xml.toByteArray(Charsets.UTF_16))) }
        assertTrue(result.isFailure)
    }

    @Test
    fun `rejects oversized input without reading indefinitely`() {
        val input =
            object : InputStream() {
                private var remaining = 33 * 1024 * 1024

                override fun read(): Int = if (remaining-- > 0) 32 else -1
            }
        val result = runCatching { CompanionGpxRouteParser.parse(input) }
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()?.message?.contains("large", ignoreCase = true) == true)
    }

    @Test
    fun `parses track metadata waypoints and segment boundaries`() {
        val parsed =
            parseGpx(
                """
                <gpx version="1.1">
                  <metadata><name>Dolomites Loop</name></metadata>
                  <wpt lat="46.5000" lon="11.9000">
                    <name>Water source</name><desc>Fill bottles here</desc>
                  </wpt>
                  <trk><name>Track title</name>
                    <trkseg>
                      <trkpt lat="46.0000" lon="11.0000"><ele>1200</ele></trkpt>
                      <trkpt lat="46.0010" lon="11.0010"><ele>1210</ele></trkpt>
                    </trkseg>
                    <trkseg>
                      <trkpt lat="46.0020" lon="11.0020"><ele>1220</ele></trkpt>
                    </trkseg>
                  </trk>
                  <rte>
                    <rtept lat="40.0000" lon="10.0000" />
                    <rtept lat="40.0010" lon="10.0010" />
                  </rte>
                </gpx>
                """.trimIndent(),
            )

        assertEquals("Dolomites Loop", parsed.title)
        assertEquals(3, parsed.points.size)
        assertEquals(1_200.0, parsed.points[0].elevationMeters)
        assertFalse(parsed.points[0].startsNewSegment)
        assertTrue(parsed.points[2].startsNewSegment)
        assertEquals(1, parsed.waypoints.size)
        assertEquals("Water source", parsed.waypoints.single().title)
        assertEquals("Fill bottles here", parsed.waypoints.single().description)
    }

    @Test
    fun `uses route points when the gpx has no usable track`() {
        val parsed =
            parseGpx(
                """
                <gpx version="1.1">
                  <rte><name>Fallback route</name>
                    <rtept lat="46.0000" lon="11.0000"><ele>1000</ele></rtept>
                    <rtept lat="46.0010" lon="11.0010"><ele>1015</ele></rtept>
                  </rte>
                </gpx>
                """.trimIndent(),
            )

        assertEquals("Fallback route", parsed.title)
        assertEquals(2, parsed.points.size)
        assertEquals(1_015.0, parsed.points.last().elevationMeters)
    }

    @Test
    fun `keeps metadata title absent when the gpx contains no route name`() {
        val parsed =
            parseGpx(
                """
                <gpx version="1.1">
                  <trk><trkseg>
                    <trkpt lat="46.0000" lon="11.0000" />
                    <trkpt lat="46.0010" lon="11.0010" />
                  </trkseg></trk>
                </gpx>
                """.trimIndent(),
            )

        assertNull(parsed.title)
        assertEquals(2, parsed.points.size)
    }

    @Test
    fun `retains embedded BRouter and GPX symbol guidance hints`() {
        val parsed =
            parseGpx(
                """
                <gpx version="1.1">
                  <trk><trkseg>
                    <trkpt lat="46.0000" lon="11.0000" />
                    <trkpt lat="46.0010" lon="11.0010">
                      <desc>Bear right &amp; climb</desc>
                      <extensions><brouter:voicehint xmlns:brouter="http://brouter.de/brouter">TR;200m</brouter:voicehint></extensions>
                    </trkpt>
                    <trkpt lat="46.0020" lon="11.0020"><sym>left</sym><desc>Turn left</desc></trkpt>
                  </trkseg></trk>
                </gpx>
                """.trimIndent(),
            )

        assertEquals("TR", parsed.points[1].guidanceHint?.commandCode)
        assertEquals("Bear right & climb", parsed.points[1].guidanceHint?.message)
        assertEquals(TrailGuidanceHintSource.BROUTER, parsed.points[1].guidanceHint?.source)
        assertEquals("left", parsed.points[2].guidanceHint?.commandCode)
        assertEquals(TrailGuidanceHintSource.GPX_SYMBOL, parsed.points[2].guidanceHint?.source)
    }

    private fun parseGpx(gpx: String): ParsedCompanionRoute {
        val input = ByteArrayInputStream(gpx.toByteArray())
        return input.use(CompanionGpxRouteParser::parse)
    }
}
