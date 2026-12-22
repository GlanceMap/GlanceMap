package com.glancemap.glancemapcompanionapp.map.layers

import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapSource
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMap
import com.glancemap.glancemapcompanionapp.map.render.PhoneOnlineMapSource
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapComparisonLayer
import com.glancemap.glancemapcompanionapp.testing.InMemorySharedPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PhoneNamesOverlayTest {
    private val stored = InMemorySharedPreferences()
    private val satellite = PhoneOnlineMapSource.ESRI_WORLD_IMAGERY
    private val vector = PhoneOnlineMapSource.OPEN_FREE_MAP

    @Test
    fun namesAreOfferedOverAnyShownOnlineImageMap() {
        assertNull(namesOverlayBlock(listOf(satellite), block = null))
        assertNull(namesOverlayBlock(listOf(vector, satellite), block = null))
        assertEquals(LayerOverlayBlock.OWN_NAMES, namesOverlayBlock(listOf(vector), block = null))
        assertEquals(LayerOverlayBlock.OFFLINE_BASE, namesOverlayBlock(emptyList(), block = null))
        assertEquals(
            LayerOverlayBlock.NO_INTERNET,
            namesOverlayBlock(listOf(satellite), LayerOverlayBlock.NO_INTERNET),
        )
    }

    @Test
    fun onlyOnlineMapsOnScreenCount() {
        val offline = PhoneMapSource.Offline(PhoneOfflineMap(File("a.map")))

        assertEquals(listOf(satellite), shownOnlineSources(PhoneMapSource.Online, satellite, null))
        // The last online choice is remembered while an offline map is shown.
        assertTrue(shownOnlineSources(offline, satellite, null).isEmpty())
        val comparison = PhoneMapComparisonLayer.Online(vector)
        assertEquals(listOf(vector), shownOnlineSources(offline, satellite, comparison))
    }

    @Test
    fun theChoiceIsOffAtFirstAndSavedApartFromTheTileOverlays() {
        val preferences = PhoneTileOverlayPreferences(stored)
        assertFalse(namesOverlaySpec(preferences, block = null).chosen)

        namesOverlaySpec(preferences, block = null).onChange(true)

        val reloaded = PhoneTileOverlayPreferences(stored)
        assertTrue(reloaded.namesEnabled)
        assertTrue(reloaded.enabled.isEmpty())
        assertFalse(namesOverlaySpec(reloaded, LayerOverlayBlock.OWN_NAMES).active)
    }

    @Test
    fun openFreeMapIsCreditedOnlyWhileNamesAreShown() {
        assertTrue(phoneNamesOverlayAttributions(shown = false).isEmpty())
        val credit = phoneNamesOverlayAttributions(shown = true).single()
        listOf("openfreemap.org", "openmaptiles.org", "openstreetmap.org").forEach { assertTrue(credit.contains(it)) }
    }
}
