package com.glancemap.glancemapcompanionapp.map.conditions

import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapViewport
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

class PhoneConditionsStateTest {
    private val state = PhoneConditionsState
    private val owner = Any()
    private val now = Instant.parse("2026-01-02T03:10:00Z")
    private val radar = requireNotNull(radarImage(Instant.parse("2026-01-02T03:03:00Z"), now))
    private val newer = requireNotNull(radarImage(Instant.parse("2026-01-02T03:09:00Z"), now))

    @Before
    fun openMap() {
        state.beginBase(owner)
        state.online = true
        state.updateView(DENVER)
        state.select(PhoneConditionsLayer.RADAR)
    }

    @After
    fun reset() {
        state.select(PhoneConditionsLayer.NONE)
        state.endBase(owner)
        state.covered = false
    }

    @Test
    fun imagesCarryTheMomentTheyBecomeTooOld() {
        assertEquals(Instant.parse("2026-01-02T03:13:00Z"), radar.expiresAt)
        assertNotNull(radarImage(radar.frame, radar.expiresAt))
        assertNull(radarImage(radar.frame, radar.expiresAt.plusMillis(1)))
        val hotspots = requireNotNull(hotspotImage(LocalDate.parse("2026-01-01"), now))
        assertEquals(Instant.parse("2026-01-09T00:00:00Z"), hotspots.expiresAt)
        assertNotNull(hotspotImage(hotspots.day, hotspots.expiresAt.minusMillis(1)))
        assertNull(hotspotImage(hotspots.day, hotspots.expiresAt))
    }

    @Test
    fun aValidImageStaysUntilTheNewOneHasLoaded() {
        assertEquals(radar, conditionsImageToKeep(radar, newer, now))
        assertNull(conditionsImageToKeep(radar, newer, radar.expiresAt))
        assertNull(conditionsImageToKeep(radar, radar, now))
        assertNull(conditionsImageToKeep(radar, null, now))
        val hotspots = hotspotImage(LocalDate.parse("2026-01-01"), now)
        assertNull(conditionsImageToKeep(radar, hotspots, now))
        assertEquals(10_000L, conditionsOverlapMillis(radar, now))
        assertEquals(2_000L, conditionsOverlapMillis(radar, radar.expiresAt.minusSeconds(2)))
        assertEquals(0L, conditionsOverlapMillis(radar, radar.expiresAt.plusSeconds(1)))
    }

    @Test
    fun theOverlayStaysUnderLabelsTileOverlaysAndTheAppsOwnLayers() {
        val names = "waterway-name" to true
        val track = "companion-gpx-track-line" to false
        assertEquals("waterway-name", conditionsLayerAbove(listOf("water" to false, names, track)))
        assertEquals("companion-gpx-track-line", conditionsLayerAbove(listOf("mbtiles" to false, track, names)))
        assertEquals("phone-overlay-seamarks", conditionsLayerAbove(listOf("phone-overlay-seamarks" to false, track)))
        assertNull(conditionsLayerAbove(listOf("mbtiles" to false)))
    }

    @Test
    fun expiryRemovesOnlyItsOwnImage() {
        state.show(newer)
        state.expire(radar)
        assertEquals(newer, state.image)
        state.expire(newer)
        assertNull(state.image)
    }

    @Test
    fun theLineSaysWhatStopsTheOverlay() {
        assertEquals(PhoneConditionsIssue.LOADING, state.issue)
        state.show(null, lastRequestFailed = true)
        assertEquals(PhoneConditionsIssue.UNAVAILABLE, state.issue)
        state.show(radar, lastRequestFailed = true)
        assertNull(state.issue)
        state.updateView(SYDNEY)
        assertEquals(PhoneConditionsIssue.OUTSIDE_COVERAGE, state.issue)
        state.covered = true
        assertEquals(PhoneConditionsIssue.COVERED, state.issue)
        state.online = false
        assertEquals(PhoneConditionsIssue.NO_INTERNET, state.issue)
        state.endBase(owner)
        assertEquals(PhoneConditionsIssue.MAP_UNSUPPORTED, state.issue)
    }

    @Test
    fun hotspotsAndSnowCoverPlacesWithoutRadar() {
        state.updateView(SYDNEY)
        state.select(PhoneConditionsLayer.HOTSPOTS)
        assertEquals(PhoneConditionsIssue.LOADING, state.issue)
        state.select(PhoneConditionsLayer.SNOW)
        assertEquals(PhoneConditionsIssue.LOADING, state.issue)
    }

    @Test
    fun changingTheOverlayClearsItsImage() {
        state.show(radar)
        state.select(PhoneConditionsLayer.RADAR)
        assertEquals(radar, state.image)
        state.select(PhoneConditionsLayer.HOTSPOTS)
        assertNull(state.image)
    }

    @Test
    fun onlyTheLastMapEndsTheOverlay() {
        val next = Any()
        state.beginBase(next)
        state.show(radar)
        state.endBase(owner)
        assertEquals(radar, state.image)
        state.endBase(next)
        assertNull(state.image)
        assertFalse(state.supported)
    }

    @Test
    fun theRadarFollowsTheVisibleMap() {
        assertEquals(PhoneRadarRegion.US, PhoneRadarRegion.of(DENVER))
        assertEquals(PhoneRadarRegion.US, PhoneRadarRegion.of(view(40.0, 254.0)))
        assertEquals(PhoneRadarRegion.EUROPE, PhoneRadarRegion.of(CHAMONIX))
        assertEquals(PhoneRadarRegion.EUROPE, PhoneRadarRegion.of(view(52.5, 13.4 + 360.0)))
        assertEquals(PhoneRadarRegion.EUROPE, PhoneRadarRegion.of(view(64.1, -21.9)))
        assertNull(PhoneRadarRegion.of(SYDNEY))
        assertNull(PhoneRadarRegion.of(view(40.0, -50.0)))
        assertEquals(PhoneRadarRegion.EUROPE, PhoneRadarRegion.of(PhoneMapViewport(-80.0, 80.0, -180.0, 180.0, 1.0)))
        assertEquals(PhoneRadarRegion.US, PhoneRadarRegion.of(PhoneMapViewport(10.0, 70.0, -150.0, 0.0, 2.0)))
    }

    @Test
    fun crossingTheAtlanticChangesTheRadarButNotTheOverlay() {
        state.updateView(CHAMONIX)
        assertEquals(PhoneConditionsLayer.RADAR, state.layer)
        assertEquals(PhoneRadarRegion.EUROPE, state.radarRegion)
        assertEquals(PhoneConditionsIssue.LOADING, state.issue)
        val europe = requireNotNull(europeRadarImage(Instant.parse("2026-01-02T03:00:00Z"), now))
        assertEquals(Instant.parse("2026-01-02T03:20:00Z"), europe.expiresAt)
        assertNull(conditionsImageToKeep(radar, europe, now))
        assertTrue(phoneConditionsAttribution(europe).contains("EUMETNET OPERA"))
        assertTrue(phoneConditionsAttribution(radar).contains("NOAA"))
    }

    @Test
    fun radarTimeIsLocalInTheChosenClockStyle() {
        val frame = Instant.parse("2026-07-02T23:04:05Z")
        val paris = ZoneId.of("Europe/Paris")
        val hours24 = DateTimeFormatter.ofPattern("HH:mm", Locale.US)
        val hours12 = DateTimeFormatter.ofPattern("h:mm a", Locale.US)
        assertEquals("01:04", conditionsFrameTime(frame, paris, hours24))
        assertEquals("5:04 PM", conditionsFrameTime(frame, ZoneId.of("America/Denver"), hours12))
    }

    private companion object {
        val DENVER = view(39.7, -105.0)
        val CHAMONIX = view(45.9, 6.9)
        val SYDNEY = view(-34.0, 151.0)

        fun view(
            latitude: Double,
            longitude: Double,
        ) = PhoneMapViewport(latitude - 0.2, latitude + 0.2, longitude - 0.2, longitude + 0.2, 12.0)
    }
}
