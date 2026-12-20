package com.glancemap.glancemapcompanionapp.map.conditions

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class NoaaRadarFrameTest {
    @Test
    fun usesLatestAdvertisedFrameInsteadOfAssumingTheDefaultIsAnObservation() {
        val xml =
            "<WMS_Capabilities xmlns=\"http://www.opengis.net/wms\"><Capability><Layer>" +
                "<Layer><Name>conus_bref_qcd</Name>" +
                "<Dimension name=\"time\" default=\"2026-01-02T03:05:00Z\">" +
                "2026-01-02T03:01:00Z,2026-01-02T03:03:00Z</Dimension>" +
                "</Layer></Layer></Capability></WMS_Capabilities>"
        assertEquals(Instant.parse("2026-01-02T03:03:00Z"), parseNoaaRadarFrame(xml))
    }

    @Test
    fun missingLayerOrMalformedTimeDoesNotCreateAFrame() {
        assertNull(parseNoaaRadarFrame("<WMS_Capabilities/>"))
        assertNull(parseNoaaRadarFrame("<broken"))
        assertNull(parseNoaaRadarFrame("<!DOCTYPE root [<!ENTITY x SYSTEM 'file:///not-present'>]><root>&x;</root>"))
    }

    @Test
    fun oldOrFutureFramesCannotBePresentedAsCurrent() {
        val now = Instant.parse("2026-01-02T03:10:00Z")
        assertEquals(
            Instant.parse("2026-01-02T03:03:00Z"),
            usableNoaaRadarFrame(Instant.parse("2026-01-02T03:03:00Z"), now),
        )
        assertNull(usableNoaaRadarFrame(Instant.parse("2026-01-02T02:59:00Z"), now))
        assertNull(usableNoaaRadarFrame(Instant.parse("2026-01-02T03:11:00Z"), now))
    }

    @Test
    fun tileRequestsUseExplicitTimesAndMercatorBoundingBoxes() {
        val radar = noaaRadarTileTemplate(Instant.parse("2026-01-02T03:03:00Z"))
        val fire = nasaHotspotTileTemplate(LocalDate.parse("2026-01-02"))
        assertTrue(radar.contains("TIME=2026-01-02T03:03:00Z"))
        assertTrue(fire.contains("TIME=2026-01-02"))
        assertTrue(radar.contains("BBOX={bbox-epsg-3857}"))
        assertTrue(fire.contains("BBOX={bbox-epsg-3857}"))
    }

    @Test
    fun nasaDayComesFromThePublishedDomainAndRejectsFutureOrOldData() {
        val xml =
            "<Domains><DimensionDomain><Identifier>time</Identifier>" +
                "<Domain>2025-01-01/2025-07-06/P1D,2025-07-08/2026-12-11/P1D</Domain>" +
                "</DimensionDomain></Domains>"
        assertEquals(LocalDate.parse("2026-12-11"), parseNasaHotspotDay(xml, LocalDate.parse("2026-12-12")))
        assertNull(parseNasaHotspotDay(xml, LocalDate.parse("2026-12-10")))
        assertNull(parseNasaHotspotDay(xml, LocalDate.parse("2026-12-20")))
        assertNull(parseNasaHotspotDay("<Domains/>", LocalDate.parse("2026-12-12")))
    }
}
