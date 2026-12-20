package com.glancemap.glancemapcompanionapp.map.layers

import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.conditions.PhoneConditionsLayer
import com.glancemap.glancemapcompanionapp.map.conditions.PhoneConditionsState
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapSource
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMap
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapViewport
import com.glancemap.glancemapcompanionapp.testing.InMemorySharedPreferences
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PhoneLayerOverlaysTest {
    private val stored = InMemorySharedPreferences()
    private val preference = PhoneSeamarkPreference(stored)

    @Test
    fun the3dViewIsExplainedBeforeTheMissingConnection() {
        assertNull(layerOverlayBlock(terrain3d = false, online = true))
        assertEquals(LayerOverlayBlock.NO_INTERNET, layerOverlayBlock(terrain3d = false, online = false))
        assertEquals(LayerOverlayBlock.TERRAIN_3D, layerOverlayBlock(terrain3d = true, online = true))
        assertEquals(LayerOverlayBlock.TERRAIN_3D, layerOverlayBlock(terrain3d = true, online = false))
    }

    @Test
    fun unavailableOverlayKeepsTheSavedChoiceButIsNotActive() {
        preference.update(true)

        val blocked = seamarkOverlaySpec(preference, LayerOverlayBlock.NO_INTERNET)
        assertTrue(blocked.chosen)
        assertFalse(blocked.active)
        assertTrue(seamarkOverlaySpec(preference, block = null).active)
        assertTrue(PhoneSeamarkPreference(stored).enabled)
    }

    @Test
    fun choiceSurvivesANewPreferenceInstance() {
        assertFalse(preference.enabled)
        seamarkOverlaySpec(preference, block = null).onChange(true)
        assertTrue(PhoneSeamarkPreference(stored).enabled)
        seamarkOverlaySpec(preference, block = null).onChange(false)
        assertFalse(PhoneSeamarkPreference(stored).enabled)
    }

    @Test
    fun messageGivesTheReasonAfterATapAndTheWarningWhileShown() {
        preference.update(true)
        val shown = seamarkOverlaySpec(preference, block = null)
        val blocked = seamarkOverlaySpec(preference, LayerOverlayBlock.TERRAIN_3D)

        assertEquals(listOf(R.string.map_layer_overlay_seamarks_note), layerOverlayMessages(listOf(shown), null))
        assertEquals(emptyList<Int>(), layerOverlayMessages(listOf(blocked), null))
        val reason = listOf(R.string.map_layer_overlay_unavailable_3d)
        assertEquals(reason, layerOverlayMessages(listOf(blocked), blocked.id))
        // Once the overlay can be shown again, the old reason gives way to its note.
        assertEquals(listOf(shown.note), layerOverlayMessages(listOf(shown), shown.id))
    }

    @Test
    fun radarAndHotspotsExcludeEachOtherAndLeaveSeaMarksOn() {
        preference.update(true)
        conditionsOverlaySpecs(block = null).first { it.id == "radar" }.onChange(true)
        assertEquals(listOf("radar"), conditionsOverlaySpecs(block = null).filter { it.chosen }.map { it.id })
        conditionsOverlaySpecs(block = null).first { it.id == "hotspots" }.onChange(true)
        assertEquals(listOf("hotspots"), conditionsOverlaySpecs(block = null).filter { it.chosen }.map { it.id })
        assertTrue(seamarkOverlaySpec(preference, block = null).active)
        conditionsOverlaySpecs(block = null).first { it.id == "hotspots" }.onChange(false)
        assertEquals(PhoneConditionsLayer.NONE, PhoneConditionsState.layer)
    }

    @Test
    fun offlineMapsIncludingMbtilesStopRadarAndHotspots() {
        listOf("a.map", "a.mbtiles").forEach { name ->
            val base = PhoneMapSource.Offline(PhoneOfflineMap(File(name)))
            assertEquals(LayerOverlayBlock.OFFLINE_BASE, conditionsOverlayBlock(base, null))
            assertEquals(LayerOverlayBlock.NO_INTERNET, conditionsOverlayBlock(base, LayerOverlayBlock.NO_INTERNET))
        }
        assertNull(conditionsOverlayBlock(PhoneMapSource.Online, null))
    }

    @Test
    fun onlyRadarIsLimitedToTheUs() {
        PhoneConditionsState.select(PhoneConditionsLayer.RADAR)
        PhoneConditionsState.updateView(PhoneMapViewport(45.0, 46.0, 6.0, 7.0, 10.0))

        val (radar, hotspots) = conditionsOverlaySpecs(block = null)
        assertEquals(LayerOverlayBlock.US_ONLY, radar.block)
        assertTrue(radar.chosen)
        assertFalse(radar.active)
        assertNull(hotspots.block)
        val offline = conditionsOverlaySpecs(LayerOverlayBlock.OFFLINE_BASE).map { it.block }
        assertEquals(listOf(LayerOverlayBlock.OFFLINE_BASE, LayerOverlayBlock.OFFLINE_BASE), offline)
    }

    @After
    fun resetConditions() {
        PhoneConditionsState.select(PhoneConditionsLayer.NONE)
        PhoneConditionsState.updateView(PhoneMapViewport(39.0, 40.0, -106.0, -105.0, 10.0))
    }
}
