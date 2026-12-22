package com.glancemap.glancemapcompanionapp.map.layers

import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapSource
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMap
import com.glancemap.glancemapcompanionapp.map.render.PhoneOnlineMapSource
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapSettings
import com.glancemap.glancemapcompanionapp.map.tools.MapToolsLayerState
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapComparisonState
import com.glancemap.glancemapcompanionapp.testing.InMemorySharedPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import com.glancemap.glancemapcompanionapp.map.layers.PhoneLayerOverlay as Overlay
import com.glancemap.glancemapcompanionapp.map.layers.PhoneLayerShortcut as Shortcut

class PhoneLayerTileOrderTest {
    private val stored = InMemorySharedPreferences()
    private val mapsforge = PhoneMapSource.Offline(PhoneOfflineMap(File("/maps/alps.map")))
    private val mbtiles = PhoneMapSource.Offline(PhoneOfflineMap(File("/maps/alps.mbtiles")))

    @Test
    fun hillshadeAndSlopeJoinAVersionOneOrderAfter3dAndKeepTheUsersOrder() {
        val saved = listOf(Shortcut.TERRAIN_3D, Shortcut.ELEVATION, Shortcut.NIGHT)

        assertEquals(
            listOf(Shortcut.TERRAIN_3D, Shortcut.HILLSHADE, Shortcut.SLOPE, Shortcut.ELEVATION, Shortcut.NIGHT),
            saved.upgradedShortcutOrder(savedVersion = 1),
        )
        // With 3D hidden it follows the nearest shown shortcut before it in the default order.
        assertEquals(
            listOf(Shortcut.MEASURE, Shortcut.HILLSHADE, Shortcut.SLOPE, Shortcut.NIGHT),
            listOf(Shortcut.MEASURE, Shortcut.NIGHT).upgradedShortcutOrder(savedVersion = 1),
        )
        assertEquals(
            listOf(Shortcut.HILLSHADE, Shortcut.SLOPE, Shortcut.TILT),
            listOf(Shortcut.TILT).upgradedShortcutOrder(1),
        )
        // Version 2 already knew Hillshade, so one hidden there stays hidden while Slope joins.
        assertEquals(listOf(Shortcut.TERRAIN_3D, Shortcut.SLOPE), listOf(Shortcut.TERRAIN_3D).upgradedShortcutOrder(2))
    }

    @Test
    fun anOrderFromBeforeVersionsGetsTheDefaultOrderAndHillshadeButNoHiddenShortcutBack() {
        val saved = listOf(Shortcut.NIGHT, Shortcut.TERRAIN_3D, Shortcut.ELEVATION)

        assertEquals(
            listOf(Shortcut.ELEVATION, Shortcut.TERRAIN_3D, Shortcut.HILLSHADE, Shortcut.SLOPE, Shortcut.NIGHT),
            saved.upgradedShortcutOrder(savedVersion = 0),
        )
    }

    @Test
    fun aCurrentOrderIsLeftAloneSoAHiddenHillshadeStaysHidden() {
        val saved = listOf(Shortcut.TILT, Shortcut.ELEVATION)

        assertEquals(saved, saved.upgradedShortcutOrder(SHORTCUT_ORDER_VERSION))
        assertEquals(listOf(Overlay.RADAR), listOf(Overlay.RADAR).upgradedOverlayOrder(OVERLAY_ORDER_VERSION))
    }

    @Test
    fun tilesAddedInALaterVersionJoinAfterTheirDefaultNeighbour() {
        val entries = listOf("a", "b", "c", "d")
        val addedIn = mapOf("a" to 1, "b" to 1, "c" to 2, "d" to 3)

        fun List<String>.since(version: Int) = withTilesAddedSince(version, entries) { addedIn.getValue(it) }

        assertEquals(listOf("b", "c", "d", "a"), listOf("b", "a").since(1))
        assertEquals(listOf("c", "d"), emptyList<String>().since(1))
        assertEquals(listOf("b", "d", "a"), listOf("b", "a").since(2))
    }

    @Test
    fun overlayOrderAndHiddenOverlaysAreSavedAndRead() {
        val store = PhoneLayerPreferences(stored)
        assertEquals(Overlay.entries, store.load().visibleOverlays)

        store.save(PhoneLayerPreferencesState(visibleOverlays = listOf(Overlay.SEAMARKS, Overlay.NAMES)))
        val loaded = PhoneLayerPreferences(stored).load()

        assertEquals(listOf(Overlay.SEAMARKS, Overlay.NAMES), loaded.visibleOverlays)
        assertEquals(Overlay.entries - Overlay.SEAMARKS - Overlay.NAMES, loaded.hiddenOverlays)
        assertEquals(OVERLAY_ORDER_VERSION, stored.getInt("overlay_order", 0))
    }

    @Test
    fun aSavedOverlayOrderGainsNamesOnceAndKeepsItHiddenAfterwards() {
        val saved = listOf(Overlay.RADAR, Overlay.SEAMARKS)

        assertEquals(listOf(Overlay.NAMES) + saved, saved.upgradedOverlayOrder(savedVersion = 1))
        assertEquals(saved, saved.upgradedOverlayOrder(OVERLAY_ORDER_VERSION))
    }

    @Test
    fun aSavedVersionOneShortcutOrderGainsHillshadeOnLoad() {
        stored
            .edit()
            .putString("visible_shortcuts", "ELEVATION,TERRAIN_3D,GONE,NIGHT")
            .putInt("shortcut_order", 1)
            .apply()

        val loaded = PhoneLayerPreferences(stored).load()

        assertEquals(
            listOf(Shortcut.ELEVATION, Shortcut.TERRAIN_3D, Shortcut.HILLSHADE, Shortcut.SLOPE, Shortcut.NIGHT),
            loaded.visibleShortcuts,
        )
        PhoneLayerPreferences(stored).save(loaded.copy(visibleShortcuts = loaded.visibleShortcuts - Shortcut.HILLSHADE))
        assertFalse(Shortcut.HILLSHADE in PhoneLayerPreferences(stored).load().visibleShortcuts)
    }

    @Test
    fun resetBringsEveryShortcutAndOverlayBack() {
        val store = PhoneLayerPreferences(stored)
        store.save(PhoneLayerPreferencesState(visibleShortcuts = emptyList(), visibleOverlays = emptyList()))

        store.resetTileOrders()

        assertEquals(Shortcut.entries, store.load().visibleShortcuts)
        assertEquals(Overlay.entries, store.load().visibleOverlays)
    }

    @Test
    fun hillshadeShowsOnlyOnMapsThatCanShade() {
        assertTrue(phoneMapCanHillshade(PhoneMapSource.Online))
        assertTrue(phoneMapCanHillshade(mapsforge))
        assertFalse(phoneMapCanHillshade(mbtiles))
        assertFalse(phoneMapCanHillshade(PhoneMapSource.NoMap))
    }

    @Test
    fun hillshadeTogglesTheOneHillShadingSettingAndNeedsElevationDataOffline() {
        var changed: PhoneMapSettings? = null
        val offlineWithout = layerHillshadeSpec(layerState(mapsforge, hasElevation = false)) { changed = it }
        assertFalse(offlineWithout.enabled)
        assertFalse(offlineWithout.checked)

        val online = layerHillshadeSpec(layerState(PhoneMapSource.Online, hasElevation = false)) { changed = it }
        assertTrue(online.enabled && online.shown)
        online.onClick()
        assertEquals(true, changed?.hillShadingEnabled)

        val mbtilesSpec = layerHillshadeSpec(layerState(mbtiles, hasElevation = true)) {}
        assertFalse(mbtilesSpec.shown)
        assertEquals(R.string.map_tools_maps_hill_shading, mbtilesSpec.description)
    }

    @Test
    fun everyOverlayTileHasAnOrderEntryInTheRowsDefaultOrder() {
        val tiles = PhoneTileOverlayPreferences(stored)
        val specs =
            listOf(namesOverlaySpec(tiles, block = null)) +
                tileOverlaySpecs(tiles, block = null) + conditionsOverlaySpecs(block = null)

        assertEquals(specs.map { it.id }, Overlay.entries.map { it.id })
    }

    @Test
    fun slopeLeavesASavedOverlayRowAndJoinsTheShortcuts() {
        stored
            .edit()
            .putString("visible_shortcuts", "ELEVATION,TERRAIN_3D,HILLSHADE,NIGHT")
            .putInt("shortcut_order", 2)
            .putString("visible_overlays", "SLOPE,HIKING_ROUTES")
            .putInt("overlay_order", 1)
            .apply()

        val loaded = PhoneLayerPreferences(stored).load()

        assertEquals(
            listOf(Shortcut.ELEVATION, Shortcut.TERRAIN_3D, Shortcut.HILLSHADE, Shortcut.SLOPE, Shortcut.NIGHT),
            loaded.visibleShortcuts,
        )
        assertEquals(listOf(Overlay.NAMES, Overlay.HIKING_ROUTES), loaded.visibleOverlays)
    }

    @Test
    fun slopeShortcutSwitchesTheExistingSettingAndExplainsWhyItIsGreyed() {
        var changed: PhoneMapSettings? = null
        val on = PhoneMapSettings(reliefOverlayEnabled = true)
        val offline = layerState(mapsforge, hasElevation = false).copy(mapSettings = on)
        val greyed = layerSlopeSpec(offline, online = true) { changed = it }
        assertFalse(greyed.enabled || greyed.checked)
        assertEquals(LayerOverlayBlock.NO_ELEVATION.reason, layerShortcutMessage(listOf(greyed), Shortcut.SLOPE))
        assertEquals(null, layerShortcutMessage(listOf(greyed), explained = null))

        val shown = layerSlopeSpec(offline.copy(hasElevationData = true), online = false) { changed = it }
        assertTrue(shown.enabled && shown.checked && shown.shown)
        assertEquals(R.string.map_layer_overlay_slope_note, layerShortcutMessage(listOf(shown), explained = null))
        shown.onClick()
        assertEquals(false, changed?.reliefOverlayEnabled)
    }

    private fun layerState(
        base: PhoneMapSource,
        hasElevation: Boolean,
    ) = MapToolsLayerState(
        base = base,
        baseOnlineSource = PhoneOnlineMapSource.OPEN_TOPO,
        offlineMaps = emptyList(),
        onlineSources = emptyList(),
        comparison = PhoneMapComparisonState(),
        hasElevationData = hasElevation,
        mapSettings = PhoneMapSettings(),
    )
}
