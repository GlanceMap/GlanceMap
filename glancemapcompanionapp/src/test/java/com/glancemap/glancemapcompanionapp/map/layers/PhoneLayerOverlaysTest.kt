package com.glancemap.glancemapcompanionapp.map.layers

import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.conditions.PhoneConditionsLayer
import com.glancemap.glancemapcompanionapp.map.conditions.PhoneConditionsState
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapSource
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMap
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapViewport
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapSettings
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
    private val seamarkStore = InMemorySharedPreferences()
    private val preference = PhoneTileOverlayPreferences(stored, seamarkStore)

    private fun reloaded() = PhoneTileOverlayPreferences(stored, seamarkStore)

    private fun seamarks(block: LayerOverlayBlock?) = tileOverlaySpecs(preference, block).first { it.id == "seamarks" }

    @Test
    fun the3dViewIsExplainedBeforeTheMissingConnection() {
        assertNull(layerOverlayBlock(terrain3d = false, online = true))
        assertEquals(LayerOverlayBlock.NO_INTERNET, layerOverlayBlock(terrain3d = false, online = false))
        assertEquals(LayerOverlayBlock.TERRAIN_3D, layerOverlayBlock(terrain3d = true, online = true))
        assertEquals(LayerOverlayBlock.TERRAIN_3D, layerOverlayBlock(terrain3d = true, online = false))
    }

    @Test
    fun unavailableOverlayKeepsTheSavedChoiceButIsNotActive() {
        preference.update(PhoneTileOverlay.SEAMARKS, true)

        val blocked = seamarks(LayerOverlayBlock.NO_INTERNET)
        assertTrue(blocked.chosen)
        assertFalse(blocked.active)
        assertTrue(seamarks(block = null).active)
        assertTrue(reloaded().isEnabled(PhoneTileOverlay.SEAMARKS))
    }

    @Test
    fun choiceSurvivesANewPreferenceInstance() {
        assertTrue(preference.enabled.isEmpty())
        seamarks(block = null).onChange(true)
        assertTrue(reloaded().isEnabled(PhoneTileOverlay.SEAMARKS))
        seamarks(block = null).onChange(false)
        assertFalse(reloaded().isEnabled(PhoneTileOverlay.SEAMARKS))
    }

    @Test
    fun messageGivesTheReasonAfterATapAndTheWarningWhileShown() {
        preference.update(PhoneTileOverlay.SEAMARKS, true)
        val shown = seamarks(block = null)
        val blocked = seamarks(LayerOverlayBlock.TERRAIN_3D)

        assertEquals(listOf(R.string.map_layer_overlay_seamarks_note), layerOverlayMessages(listOf(shown), null))
        assertEquals(emptyList<Int>(), layerOverlayMessages(listOf(blocked), null))
        val reason = listOf(R.string.map_layer_overlay_unavailable_3d)
        assertEquals(reason, layerOverlayMessages(listOf(blocked), blocked.id))
        // Once the overlay can be shown again, the old reason gives way to its note.
        assertEquals(listOf(shown.note), layerOverlayMessages(listOf(shown), shown.id))
    }

    @Test
    fun radarAndHotspotsExcludeEachOtherAndLeaveSeaMarksOn() {
        preference.update(PhoneTileOverlay.SEAMARKS, true)
        conditionsOverlaySpecs(block = null).first { it.id == "radar" }.onChange(true)
        assertEquals(listOf("radar"), conditionsOverlaySpecs(block = null).filter { it.chosen }.map { it.id })
        conditionsOverlaySpecs(block = null).first { it.id == "hotspots" }.onChange(true)
        assertEquals(listOf("hotspots"), conditionsOverlaySpecs(block = null).filter { it.chosen }.map { it.id })
        assertTrue(seamarks(block = null).active)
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

    @Test
    fun seaMarksChosenBeforeTheOtherOverlaysExistedStayOn() {
        seamarkStore.edit().putBoolean("enabled", true).apply()

        val loaded = reloaded()
        assertEquals(setOf(PhoneTileOverlay.SEAMARKS), loaded.enabled)
        loaded.update(PhoneTileOverlay.HIKING_ROUTES, true)
        assertEquals(setOf(PhoneTileOverlay.SEAMARKS, PhoneTileOverlay.HIKING_ROUTES), reloaded().enabled)
        assertTrue(stored.getBoolean("hiking_routes", false))
        assertFalse(stored.contains("enabled"))
    }

    @Test
    fun everyTileOverlayHasItsOwnTileAndCreditsItsProvider() {
        val specs = tileOverlaySpecs(preference, block = null)
        assertEquals(PhoneTileOverlay.entries.map { it.id }, specs.map { it.id })
        assertEquals(specs.size, specs.map { it.id }.toSet().size)
        PhoneTileOverlay.entries.forEach { overlay ->
            assertTrue(overlay.attribution.contains("https://"))
            assertTrue(overlay.tileUrl.startsWith("https://"))
            assertTrue(overlay.opacity in 0.1f..1f)
        }
    }

    @Test
    fun slopeUsesElevationFilesOfflineAndTheInternetOnline() {
        val mapsforge = PhoneMapSource.Offline(PhoneOfflineMap(File("a.map")))
        val mbtiles = PhoneMapSource.Offline(PhoneOfflineMap(File("a.mbtiles")))
        assertNull(slopeOverlayBlock(mapsforge, terrain3d = false, online = false, hasElevationData = true))
        assertEquals(
            LayerOverlayBlock.NO_ELEVATION,
            slopeOverlayBlock(PhoneMapSource.NoMap, terrain3d = false, online = true, hasElevationData = false),
        )
        assertNull(slopeOverlayBlock(PhoneMapSource.Online, terrain3d = false, online = true, hasElevationData = false))
        assertEquals(
            LayerOverlayBlock.NO_INTERNET,
            slopeOverlayBlock(mbtiles, terrain3d = false, online = false, hasElevationData = true),
        )
        assertEquals(
            LayerOverlayBlock.TERRAIN_3D,
            slopeOverlayBlock(mapsforge, terrain3d = true, online = true, hasElevationData = true),
        )
    }

    @Test
    fun slopeTileKeepsTheExistingSetting() {
        var saved = PhoneMapSettings(reliefOverlayEnabled = true)
        val spec = slopeOverlaySpec(saved, block = LayerOverlayBlock.NO_INTERNET) { saved = it }
        assertTrue(spec.chosen)
        assertFalse(spec.active)
        slopeOverlaySpec(saved, block = null) { saved = it }.onChange(false)
        assertFalse(saved.reliefOverlayEnabled)
    }

    @After
    fun resetConditions() {
        PhoneConditionsState.select(PhoneConditionsLayer.NONE)
        PhoneConditionsState.updateView(PhoneMapViewport(39.0, 40.0, -106.0, -105.0, 10.0))
    }
}
