package com.glancemap.glancemapcompanionapp.map.conditions

import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapViewport
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class SatelliteLightningTest {
    private val state = PhoneConditionsState
    private val owner = Any()
    private val frame = Instant.parse("2026-12-23T13:15:00Z")
    private val alps = PhoneMapViewport(45.7, 46.1, 6.7, 7.1, 12.0)
    private val denver = PhoneMapViewport(39.0, 40.0, -106.0, -105.0, 10.0)

    @After
    fun reset() {
        state.select(PhoneConditionsLayer.NONE)
        state.updateView(denver)
        state.endBase(owner)
    }

    @Test
    fun theNewestImageIsTheEndOfTheAdvertisedRange() {
        val xml =
            "<WMS_Capabilities xmlns=\"http://www.opengis.net/wms\"><Capability><Layer><Title>EUMETSAT</Title>" +
                "<Layer><Name>li_afa</Name><Dimension name=\"time\" default=\"2026-12-23T13:10:00Z\">" +
                "2025-05-30T15:00:00.000Z/2026-12-23T13:15:00.000Z/PT5M</Dimension></Layer></Layer></Capability>" +
                "</WMS_Capabilities>"
        assertEquals(frame, parseLightningFrame(xml))
        assertNull(parseLightningFrame(xml.replace("li_afa", "another_layer")))
        assertNull(parseLightningFrame("<html>busy</html>"))
    }

    @Test
    fun anImageIsShownForThirtyMinutesAtMost() {
        val image = requireNotNull(lightningImage(frame, frame.plusSeconds(840)))
        assertEquals(Instant.parse("2026-12-23T13:45:00Z"), image.expiresAt)
        assertTrue(image.tileUrl.contains("LAYERS=mtg_fd:li_afa&TIME=2026-12-23T13:15:00Z"))
        assertTrue(image.tileUrl.contains("BBOX={bbox-epsg-3857}"))
        assertNotNull(lightningImage(frame, image.expiresAt))
        assertNull(lightningImage(frame, image.expiresAt.plusMillis(1)))
        assertNull(lightningImage(frame, frame.minusSeconds(1)))
        assertNull(lightningImage(null, frame))
    }

    @Test
    fun theCreditNamesTheProductAndItsYear() {
        val credit = phoneConditionsAttribution(requireNotNull(lightningImage(frame, frame)))
        assertTrue(credit.contains("EUMETSAT Meteosat product 2026"))
        assertTrue(credit.contains("CC BY 4.0"))
    }

    @Test
    fun itIsOnlyOfferedOverEuropeAndAfrica() {
        state.beginBase(owner)
        state.online = true
        state.covered = false
        state.updateView(alps)
        state.select(PhoneConditionsLayer.LIGHTNING)
        assertEquals(PhoneConditionsIssue.LOADING, state.issue)
        state.updateView(denver)
        assertFalse(state.covers(PhoneConditionsLayer.LIGHTNING))
        assertEquals(PhoneConditionsIssue.OUTSIDE_COVERAGE, state.issue)
        // Nairobi has no radar, but is under the satellite.
        state.updateView(PhoneMapViewport(-1.5, -1.0, 36.5, 37.0, 10.0))
        assertTrue(state.covers(PhoneConditionsLayer.LIGHTNING))
        assertFalse(state.covers(PhoneConditionsLayer.RADAR))
    }

    @Test
    fun radarAndLightningReplaceEachOtherAtOnce() {
        val image = requireNotNull(lightningImage(frame, frame))
        val radar = requireNotNull(europeRadarImage(frame, frame))
        assertNull(conditionsImageToKeep(radar, image, frame))
        val next = requireNotNull(lightningImage(frame.plusSeconds(300), frame.plusSeconds(900)))
        assertEquals(image, conditionsImageToKeep(image, next, frame.plusSeconds(900)))
    }
}
