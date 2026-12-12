package com.glancemap.glancemapcompanionapp.map.conditions

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.util.Locale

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
        val fire = nasaThermalTileTemplate(LocalDate.parse("2026-01-02"))
        assertTrue(radar.contains("TIME=2026-01-02T03:03:00Z"))
        assertTrue(fire.contains("TIME=2026-01-02"))
        assertTrue(radar.contains("BBOX={bbox-epsg-3857}"))
        assertTrue(fire.contains("BBOX={bbox-epsg-3857}"))
    }

    @Test
    fun unsupportedAndOfflineMapsNeverRenderConditionTiles() {
        val now = Instant.parse("2026-01-02T03:10:00Z")
        val day = LocalDate.parse("2026-01-02")
        val frame = Instant.parse("2026-01-02T03:03:00Z")
        assertNull(conditionsTileTemplate(PhoneConditionsLayer.RADAR, frame, day, now, false))
        assertNull(conditionsTileTemplate(PhoneConditionsLayer.FIRE, frame, day, now, false))
        assertNull(conditionsTileTemplate(PhoneConditionsLayer.RADAR, null, day, now, true))
        assertEquals(
            noaaRadarTileTemplate(frame),
            conditionsTileTemplate(PhoneConditionsLayer.RADAR, frame, day, now, true),
        )
        assertEquals(
            nasaThermalTileTemplate(day),
            conditionsTileTemplate(PhoneConditionsLayer.FIRE, null, day, now, true),
        )
    }

    @Test
    fun changingLayerClearsThePreviousFrameButRetappingDoesNot() {
        PhoneConditionsState.select(PhoneConditionsLayer.RADAR)
        PhoneConditionsState.frame = Instant.parse("2026-01-02T03:03:00Z")
        PhoneConditionsState.tileUrl = "old"
        PhoneConditionsState.select(PhoneConditionsLayer.RADAR)
        assertEquals("old", PhoneConditionsState.tileUrl)
        PhoneConditionsState.select(PhoneConditionsLayer.FIRE)
        assertNull(PhoneConditionsState.frame)
        assertNull(PhoneConditionsState.tileUrl)
        PhoneConditionsState.select(PhoneConditionsLayer.NONE)
    }

    @Test
    fun nasaDayComesFromThePublishedDomainAndRejectsFutureOrOldData() {
        val xml =
            "<Domains><DimensionDomain><Identifier>time</Identifier>" +
                "<Domain>2025-01-01/2025-07-06/P1D,2025-07-08/2026-12-11/P1D</Domain>" +
                "</DimensionDomain></Domains>"
        assertEquals(LocalDate.parse("2026-12-11"), parseNasaThermalDay(xml, LocalDate.parse("2026-12-12")))
        assertNull(parseNasaThermalDay(xml, LocalDate.parse("2026-12-10")))
        assertNull(parseNasaThermalDay(xml, LocalDate.parse("2026-12-20")))
        assertNull(parseNasaThermalDay("<Domains/>", LocalDate.parse("2026-12-12")))
    }

    @Test
    fun onlineBaseOwnershipStopsConditionsWhenTheActualRendererDisposes() {
        val first = Any()
        val second = Any()
        PhoneConditionsState.beginOnlineBase(first)
        PhoneConditionsState.beginOnlineBase(second)
        PhoneConditionsState.endOnlineBase(first)
        assertTrue(PhoneConditionsState.supported)
        PhoneConditionsState.tileUrl = "old"
        PhoneConditionsState.endOnlineBase(second)
        assertFalse(PhoneConditionsState.supported)
        assertNull(PhoneConditionsState.tileUrl)
    }

    @Test
    fun refreshClearsTheVisibleTileAndPollingRechecksBeforeFrameExpires() {
        PhoneConditionsState.tileUrl = "old"
        PhoneConditionsState.beginRefresh()
        assertNull(PhoneConditionsState.tileUrl)
        val frame = Instant.parse("2026-01-02T03:00:00Z")
        assertEquals(10_001L, radarPollDelayMillis(frame, Instant.parse("2026-01-02T03:09:50Z")))
        assertEquals(15_000L, radarPollDelayMillis(frame, Instant.parse("2026-01-02T03:05:00Z")))
    }

    @Test
    fun radarFrameLabelUsesUtcAndTheChosenClockStyleWithSeconds() {
        val frame = Instant.parse("2026-01-02T15:04:05Z")
        assertEquals("2026-01-02 15:04:05", phoneConditionsFrameLabel(frame, true, Locale.US))
        assertEquals("2026-01-02 3:04:05 PM", phoneConditionsFrameLabel(frame, false, Locale.US))
    }
}
