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
    fun messageIsOnlyThatOfTheOverlayTappedLast() {
        preference.update(PhoneTileOverlay.SEAMARKS, true)
        val shown = seamarks(block = null)
        val blocked = seamarks(LayerOverlayBlock.TERRAIN_3D)

        assertNull(layerOverlayMessage(listOf(shown), null))
        assertNull(layerOverlayMessage(listOf(blocked), null))
        assertEquals(R.string.map_layer_overlay_unavailable_3d, layerOverlayMessage(listOf(blocked), blocked.id))
        // Once the overlay can be shown again, the old reason gives way to its note.
        assertEquals(R.string.map_layer_overlay_seamarks_note, layerOverlayMessage(listOf(shown), shown.id))
        val other = shown.copy(id = "other", note = R.string.map_layer_overlay_names_note)
        assertEquals(other.note, layerOverlayMessage(listOf(shown, other), other.id))
        assertNull(layerOverlayMessage(listOf(shown, other.copy(chosen = false)), other.id))
    }

    @Test
    fun liveOverlaysExcludeEachOtherAndLeaveSeaMarksOn() {
        preference.update(PhoneTileOverlay.SEAMARKS, true)
        conditionsOverlaySpecs(block = null).first { it.id == "radar" }.onChange(true)
        assertEquals(listOf("radar"), conditionsOverlaySpecs(block = null).filter { it.chosen }.map { it.id })
        conditionsOverlaySpecs(block = null).first { it.id == "lightning" }.onChange(true)
        assertEquals(listOf("lightning"), conditionsOverlaySpecs(block = null).filter { it.chosen }.map { it.id })
        conditionsOverlaySpecs(block = null).first { it.id == "snow" }.onChange(true)
        assertEquals(listOf("snow"), conditionsOverlaySpecs(block = null).filter { it.chosen }.map { it.id })
        conditionsOverlaySpecs(block = null).first { it.id == "hotspots" }.onChange(true)
        assertEquals(listOf("hotspots"), conditionsOverlaySpecs(block = null).filter { it.chosen }.map { it.id })
        assertTrue(seamarks(block = null).active)
        conditionsOverlaySpecs(block = null).first { it.id == "hotspots" }.onChange(false)
        assertEquals(PhoneConditionsLayer.NONE, PhoneConditionsState.layer)
    }

    @Test
    fun radarAndLightningAreLimitedToTheAreasTheyCover() {
        PhoneConditionsState.select(PhoneConditionsLayer.RADAR)
        PhoneConditionsState.updateView(PhoneMapViewport(-34.0, -33.0, 151.0, 152.0, 10.0))

        val specs = conditionsOverlaySpecs(block = null)
        val (radar, lightning, snow) = specs
        val hotspots = specs.last()
        assertEquals(LayerOverlayBlock.RADAR_AREA, radar.block)
        assertTrue(radar.chosen)
        assertFalse(radar.active)
        assertEquals(LayerOverlayBlock.LIGHTNING_AREA, lightning.block)
        assertNull(snow.block)
        assertNull(hotspots.block)
        // Without internet, going elsewhere would not help, so that reason comes first.
        val offline = conditionsOverlaySpecs(LayerOverlayBlock.NO_INTERNET).map { it.block }.distinct()
        assertEquals(listOf(LayerOverlayBlock.NO_INTERNET), offline)
        PhoneConditionsState.updateView(PhoneMapViewport(-1.0, 0.0, 36.0, 37.0, 10.0))
        assertEquals(
            listOf(LayerOverlayBlock.RADAR_AREA, null, null, null),
            conditionsOverlaySpecs(block = null).map { it.block },
        )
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
            assertTrue(overlay.sources.isNotEmpty())
            // Only an overlay with national services alone can be out of reach, and it then says so.
            assertEquals(overlay.sources.all { it.areas.isNotEmpty() }, overlay.outsideBlock != null)
            overlay.sources.forEach { source ->
                assertTrue(source.attribution.contains("https://"))
                assertTrue(source.url.startsWith("https://"))
                assertTrue(source.opacity in 0.1f..1f)
            }
        }
        val sourceIds = PhoneTileOverlay.entries.flatMap { it.sources }.map { it.id }
        assertEquals(sourceIds.size, sourceIds.toSet().size)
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

    @After
    fun resetConditions() {
        PhoneConditionsState.select(PhoneConditionsLayer.NONE)
        PhoneConditionsState.updateView(PhoneMapViewport(39.0, 40.0, -106.0, -105.0, 10.0))
    }
}
