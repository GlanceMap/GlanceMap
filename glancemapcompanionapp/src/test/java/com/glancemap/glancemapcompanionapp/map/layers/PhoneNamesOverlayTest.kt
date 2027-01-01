package com.glancemap.glancemapcompanionapp.map.layers

import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapSource
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMap
import com.glancemap.glancemapcompanionapp.map.render.PhoneOnlineMapSource
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapSettings
import com.glancemap.glancemapcompanionapp.map.tools.MapToolsLayerState
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapComparisonLayer
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapComparisonState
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
    fun in3dOnlyTheBaseMapCounts() {
        fun block(
            base: PhoneMapSource,
            comparison: PhoneMapComparisonLayer? = null,
            terrain3d: Boolean = true,
            online: Boolean = true,
        ): LayerOverlayBlock? {
            val state =
                MapToolsLayerState(
                    base = base,
                    baseOnlineSource = satellite,
                    offlineMaps = emptyList(),
                    onlineSources = emptyList(),
                    comparison = PhoneMapComparisonState(layer = comparison),
                    hasElevationData = true,
                    mapSettings = PhoneMapSettings(),
                    terrain3dEnabled = terrain3d,
                )
            return namesOverlayBlock(state, online)
        }
        val offline = PhoneMapSource.Offline(PhoneOfflineMap(File("a.map")))
        val beside = PhoneMapComparisonLayer.Online(satellite)

        assertNull(block(PhoneMapSource.Online))
        assertEquals(LayerOverlayBlock.NO_INTERNET, block(PhoneMapSource.Online, online = false))
        assertEquals(LayerOverlayBlock.OFFLINE_BASE, block(offline))
        assertEquals(LayerOverlayBlock.OFFLINE_BASE, block(PhoneMapSource.NoMap))
        // 3D does not draw the comparison map, so its names would have no map to stand on.
        assertEquals(LayerOverlayBlock.OFFLINE_BASE, block(offline, beside))
        assertNull(block(offline, beside, terrain3d = false))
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
