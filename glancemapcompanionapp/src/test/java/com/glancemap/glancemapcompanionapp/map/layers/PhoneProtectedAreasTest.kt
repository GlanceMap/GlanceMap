package com.glancemap.glancemapcompanionapp.map.layers

import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapViewport
import com.glancemap.glancemapcompanionapp.testing.InMemorySharedPreferences
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneProtectedAreasTest {
    private val stored = InMemorySharedPreferences()
    private val both = setOf(PhoneTileOverlay.PARKS, PhoneTileOverlay.QUIET_ZONES)

    private fun shownAt(
        latitude: Double,
        longitude: Double,
        half: Double = 0.1,
    ): List<String> {
        val latitudes = latitude - half to latitude + half
        PhoneOverlayCoverage.updateView(
            PhoneMapViewport(latitudes.first, latitudes.second, longitude - half, longitude + half, 12.0),
        )
        return shownPhoneOverlaySources(both).map { it.id }
    }

    private fun block(
        overlay: PhoneTileOverlay,
        otherBlock: LayerOverlayBlock? = null,
    ) = tileOverlaySpecs(PhoneTileOverlayPreferences(stored), otherBlock).first { it.id == overlay.id }.block

    @After
    fun leaveEveryCountry() {
        shownAt(0.0, 0.0)
    }

    @Test
    fun onlyTheServicesOfTheCountriesInViewAreAsked() {
        assertEquals(listOf("parks_fr"), shownAt(45.2, 5.8))
        assertEquals(listOf("parks_ch", "quiet_zones_ch"), shownAt(46.8, 8.2))
        assertEquals(listOf("parks_by"), shownAt(49.0, 12.0))
        assertEquals(listOf("parks_no"), shownAt(61.5, 8.4))
        assertEquals(emptyList<String>(), shownAt(38.7, -9.1))
    }

    @Test
    fun nearABorderEveryServiceInViewIsShown() {
        assertEquals(listOf("parks_fr", "parks_ch", "quiet_zones_ch"), shownAt(46.2, 6.2))
        assertEquals(listOf("parks_ch", "parks_by", "quiet_zones_ch"), shownAt(47.55, 9.7))
        assertEquals((PARK_SOURCES + QUIET_ZONE_SOURCES).map { it.id }, shownAt(55.0, 10.0, half = 12.0))
    }

    @Test
    fun aNeighbouringRegionWithoutAServiceIsNotTakenForCovered() {
        listOf(47.0 to 10.8, 45.07 to 7.9, 46.5 to 11.35, 41.4 to 2.1).forEach { (latitude, longitude) ->
            assertEquals(emptyList<String>(), shownAt(latitude, longitude, half = 0.04))
            assertEquals(LayerOverlayBlock.PARKS_AREA, block(PhoneTileOverlay.PARKS))
            assertEquals(LayerOverlayBlock.QUIET_ZONES_AREA, block(PhoneTileOverlay.QUIET_ZONES))
        }
    }

    @Test
    fun tyrolHasQuietZonesButNoParks() {
        assertEquals(listOf("quiet_zones_tyrol"), shownAt(47.2, 11.4, half = 0.04))
        assertEquals(LayerOverlayBlock.PARKS_AREA, block(PhoneTileOverlay.PARKS))
        assertNull(block(PhoneTileOverlay.QUIET_ZONES))
        assertEquals(listOf("quiet_zones_tyrol"), shownAt(46.85, 12.6))
    }

    @Test
    fun eachOverlaySaysWhenOnlyTheOtherOneHasData() {
        shownAt(45.2, 5.8)
        assertNull(block(PhoneTileOverlay.PARKS))
        assertEquals(LayerOverlayBlock.QUIET_ZONES_AREA, block(PhoneTileOverlay.QUIET_ZONES))
        assertNull(block(PhoneTileOverlay.HIKING_ROUTES))
        // Without internet, moving the map would not help, so that reason comes first.
        val offline = LayerOverlayBlock.NO_INTERNET
        assertEquals(offline, block(PhoneTileOverlay.QUIET_ZONES, otherBlock = offline))
    }

    @Test
    fun theOldFrenchAndSwissOverlaysKeepTheirChoice() {
        stored
            .edit()
            .putBoolean("protected_areas_fr", true)
            .putBoolean("wildlife_zones_ch", false)
            .apply()

        val loaded = PhoneTileOverlayPreferences(stored)
        assertEquals(setOf(PhoneTileOverlay.PARKS), loaded.enabled)

        // Once switched off, the old choice does not bring it back.
        loaded.update(PhoneTileOverlay.PARKS, false)
        assertFalse(PhoneTileOverlayPreferences(stored).isEnabled(PhoneTileOverlay.PARKS))
        loaded.update(PhoneTileOverlay.QUIET_ZONES, true)
        assertTrue(PhoneTileOverlayPreferences(stored).isEnabled(PhoneTileOverlay.QUIET_ZONES))
    }

    @Test
    fun theyTakeTheOldOverlaysPlaceInAnEditedRow() {
        stored
            .edit()
            .putString("visible_overlays", "WILDLIFE_ZONES_CH,RADAR,PROTECTED_AREAS_FR")
            .putInt("overlay_order", OVERLAY_ORDER_VERSION)
            .apply()
        val expected = listOf(PhoneLayerOverlay.QUIET_ZONES, PhoneLayerOverlay.RADAR, PhoneLayerOverlay.PARKS)
        val store = PhoneLayerPreferences(stored)
        assertEquals(expected, store.load().visibleOverlays)
        store.save(store.load())
        assertEquals(expected, store.load().visibleOverlays)

        // One the user had hidden stays hidden.
        stored.edit().putString("visible_overlays", "RADAR,PROTECTED_AREAS_FR").apply()
        assertTrue(PhoneLayerOverlay.QUIET_ZONES in store.load().hiddenOverlays)
    }
}
