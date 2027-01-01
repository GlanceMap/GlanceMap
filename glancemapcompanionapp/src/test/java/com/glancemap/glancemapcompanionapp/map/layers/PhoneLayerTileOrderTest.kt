package com.glancemap.glancemapcompanionapp.map.layers

import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapSource
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMbtilesKind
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
            listOf(Shortcut.TERRAIN_3D, Shortcut.HILLSHADE, Shortcut.SLOPE, Shortcut.ELEVATION, Shortcut.NIGHT, M),
            saved.upgradedShortcutOrder(savedVersion = 1),
        )
        // With 3D hidden it follows the nearest shown shortcut before it in the default order.
        assertEquals(
            listOf(Shortcut.MEASURE, Shortcut.HILLSHADE, Shortcut.SLOPE, Shortcut.NIGHT, M),
            listOf(Shortcut.MEASURE, Shortcut.NIGHT).upgradedShortcutOrder(savedVersion = 1),
        )
        assertEquals(
            listOf(Shortcut.HILLSHADE, Shortcut.SLOPE, Shortcut.CONTOURS, M),
            listOf(Shortcut.CONTOURS).upgradedShortcutOrder(1),
        )
        // Version 2 already knew Hillshade, so one hidden there stays hidden while Slope joins.
        assertEquals(
            listOf(Shortcut.TERRAIN_3D, Shortcut.SLOPE, M),
            listOf(Shortcut.TERRAIN_3D).upgradedShortcutOrder(2),
        )
        // Version 3 lacked the magnifier.
        assertEquals(listOf(Shortcut.NIGHT, M), listOf(Shortcut.NIGHT).upgradedShortcutOrder(3))
    }

    @Test
    fun anOrderFromBeforeVersionsGetsTheDefaultOrderAndHillshadeButNoHiddenShortcutBack() {
        val saved = listOf(Shortcut.NIGHT, Shortcut.TERRAIN_3D, Shortcut.ELEVATION)

        assertEquals(
            listOf(Shortcut.ELEVATION, Shortcut.TERRAIN_3D, Shortcut.HILLSHADE, Shortcut.SLOPE, Shortcut.NIGHT, M),
            saved.upgradedShortcutOrder(savedVersion = 0),
        )
    }

    @Test
    fun aCurrentOrderIsLeftAloneSoAHiddenHillshadeStaysHidden() {
        val saved = listOf(Shortcut.CONTOURS, Shortcut.ELEVATION)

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
        assertEquals(defaultLayerOverlays, store.load().visibleOverlays)

        store.save(PhoneLayerPreferencesState(visibleOverlays = listOf(Overlay.SEAMARKS, Overlay.NAMES)))
        val loaded = PhoneLayerPreferences(stored).load()

        assertEquals(listOf(Overlay.SEAMARKS, Overlay.NAMES), loaded.visibleOverlays)
        assertEquals(Overlay.entries - Overlay.SEAMARKS - Overlay.NAMES, loaded.hiddenOverlays)
        assertEquals(OVERLAY_ORDER_VERSION, stored.getInt("overlay_order", 0))
    }

    @Test
    fun aSavedOverlayOrderGainsLaterOverlaysOnceAndKeepsThemHiddenAfterwards() {
        val saved = listOf(Overlay.RADAR, Overlay.SEAMARKS)

        val forecast = Overlay.FORECAST
        val lightning = listOf(Overlay.RADAR, Overlay.LIGHTNING, Overlay.SNOW, Overlay.SEAMARKS, forecast)
        val snow = listOf(Overlay.RADAR, Overlay.SNOW, Overlay.SEAMARKS, forecast)
        assertEquals(
            listOf(Overlay.NAMES, Overlay.BUILDINGS_3D) + lightning,
            saved.upgradedOverlayOrder(savedVersion = 1),
        )
        assertEquals(listOf(Overlay.BUILDINGS_3D) + lightning, saved.upgradedOverlayOrder(savedVersion = 2))
        assertEquals(lightning, saved.upgradedOverlayOrder(savedVersion = 3))
        assertEquals(snow, saved.upgradedOverlayOrder(savedVersion = 5))
        assertEquals(saved + forecast, saved.upgradedOverlayOrder(savedVersion = 6))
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
            listOf(Shortcut.ELEVATION, Shortcut.TERRAIN_3D, Shortcut.HILLSHADE, Shortcut.SLOPE, Shortcut.NIGHT, M),
            loaded.visibleShortcuts,
        )
        PhoneLayerPreferences(stored).save(loaded.copy(visibleShortcuts = loaded.visibleShortcuts - Shortcut.HILLSHADE))
        assertFalse(Shortcut.HILLSHADE in PhoneLayerPreferences(stored).load().visibleShortcuts)
    }

    @Test
    fun resetBringsTheDefaultShortcutsAndOverlaysBack() {
        val store = PhoneLayerPreferences(stored)
        store.save(PhoneLayerPreferencesState(visibleShortcuts = emptyList(), visibleOverlays = emptyList()))

        store.resetTileOrders()

        assertEquals(defaultLayerShortcuts, store.load().visibleShortcuts)
        assertEquals(defaultLayerOverlays, store.load().visibleOverlays)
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
        assertTrue(online.enabled)
        online.onClick()
        assertEquals(true, changed?.hillShadingEnabled)

        val mbtilesSpec = layerHillshadeSpec(layerState(mbtiles, hasElevation = true)) {}
        assertFalse(mbtilesSpec.enabled || mbtilesSpec.checked)
        assertEquals(R.string.map_layer_hillshade_unavailable, mbtilesSpec.reason)
        assertEquals(R.string.map_tools_maps_hill_shading, mbtilesSpec.description)
    }

    @Test
    fun contoursSayWhichMapsTheyAreFor() {
        val otherMaps = R.string.map_layer_contours_unavailable
        assertEquals(otherMaps, contoursUnavailableReason(PhoneMapSource.Online, null, mapHasElevation = true))
        assertEquals(otherMaps, contoursUnavailableReason(mapsforge, null, mapHasElevation = true))
        // Where they are drawn, and while the file has not been read yet.
        listOf(PhoneMbtilesKind.VECTOR, null).forEach { kind ->
            assertEquals(null, contoursUnavailableReason(mbtiles, kind, mapHasElevation = true))
            val withoutData = contoursUnavailableReason(mbtiles, kind, mapHasElevation = false)
            assertEquals(R.string.map_layer_contours_unavailable_no_elevation, withoutData)
        }
    }

    @Test
    fun contoursAreGreyedOnMbtilesFilesThatDrawNone() {
        listOf(PhoneMbtilesKind.RASTER, PhoneMbtilesKind.PLAIN_VECTOR).forEach { kind ->
            // Elevation data would not help here, so its absence is never the reason given.
            listOf(true, false).forEach { mapHasElevation ->
                assertEquals(
                    R.string.map_layer_contours_unavailable_mbtiles,
                    contoursUnavailableReason(mbtiles, kind, mapHasElevation),
                )
            }
        }
    }

    @Test
    fun everyOverlayTileHasAnOrderEntryInTheRowsDefaultOrder() {
        val tiles = PhoneTileOverlayPreferences(stored)
        val specs =
            listOf(namesOverlaySpec(tiles, block = null), buildingsOverlaySpec(layerState(mbtiles, false)) {}) +
                tileOverlaySpecs(tiles, block = null) + forecastOverlaySpec(layerState(mbtiles, false)) {} +
                conditionsOverlaySpecs(block = null)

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
            listOf(Shortcut.ELEVATION, Shortcut.TERRAIN_3D, Shortcut.HILLSHADE, Shortcut.SLOPE, Shortcut.NIGHT, M),
            loaded.visibleShortcuts,
        )
        assertEquals(
            listOf(Overlay.NAMES, Overlay.BUILDINGS_3D, Overlay.HIKING_ROUTES, Overlay.FORECAST) +
                listOf(Overlay.LIGHTNING, Overlay.SNOW),
            loaded.visibleOverlays,
        )
    }

    @Test
    fun theForecastLeavesASavedShortcutGridAndShowsAmongTheOverlays() {
        stored
            .edit()
            .putString("visible_shortcuts", "WEATHER,NIGHT")
            .putInt("shortcut_order", 6)
            .putString("visible_overlays", "NAMES,HIKING_ROUTES,WINTER_ROUTES,RADAR,LIGHTNING,SNOW")
            .putInt("overlay_order", 6)
            .apply()
        val store = PhoneLayerPreferences(stored)
        val loaded = store.load()

        assertEquals(listOf(Shortcut.NIGHT), loaded.visibleShortcuts)
        assertEquals(defaultLayerOverlays, loaded.visibleOverlays)
        // Hidden afterwards, it stays hidden.
        store.save(loaded.copy(visibleOverlays = loaded.visibleOverlays - Overlay.FORECAST))
        assertTrue(Overlay.FORECAST in store.load().hiddenOverlays)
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
        assertTrue(shown.enabled && shown.checked)
        assertEquals(R.string.map_layer_overlay_slope_note, layerShortcutMessage(listOf(shown), Shortcut.SLOPE))
        assertEquals(null, layerShortcutMessage(listOf(shown), explained = null))
        shown.onClick()
        assertEquals(false, changed?.reliefOverlayEnabled)
    }

    @Test
    fun forecastWorksOnEveryMapWithoutInternetButNotIn3d() {
        var changed: PhoneMapSettings? = null
        listOf(PhoneMapSource.Online, mapsforge, mbtiles, PhoneMapSource.NoMap).forEach { base ->
            val spec = forecastOverlaySpec(layerState(base, hasElevation = false)) { changed = it }
            assertTrue(spec.block == null && !spec.chosen)
            spec.onChange(true)
            assertEquals(true, changed?.weatherOverlayEnabled)
        }
        val on = PhoneMapSettings(weatherOverlayEnabled = true)
        val in3d = layerState(mapsforge, hasElevation = true).copy(mapSettings = on, terrain3dEnabled = true)
        val greyed = forecastOverlaySpec(in3d) {}
        assertTrue(greyed.chosen)
        assertFalse(greyed.active)
        assertEquals(LayerOverlayBlock.TERRAIN_3D, greyed.block)
    }

    @Test
    fun buildingsNeedOpenFreeMapAndKeepTheSavedChoiceElsewhere() {
        var changed: PhoneMapSettings? = null
        val on = PhoneMapSettings(tiltedViewEnabled = true)
        val topo = layerState(PhoneMapSource.Online, hasElevation = false).copy(mapSettings = on)
        val greyed = buildingsOverlaySpec(topo) { changed = it }
        assertTrue(greyed.chosen)
        assertFalse(greyed.active)
        assertEquals(LayerOverlayBlock.OPEN_FREE_MAP_ONLY, greyed.block)

        val freeMap = topo.copy(baseOnlineSource = PhoneOnlineMapSource.OPEN_FREE_MAP)
        assertEquals(LayerOverlayBlock.TERRAIN_3D, buildingsOverlaySpec(freeMap.copy(terrain3dEnabled = true)) {}.block)
        val shown = buildingsOverlaySpec(freeMap) { changed = it }
        assertTrue(shown.active)
        shown.onChange(false)
        assertEquals(false, changed?.tiltedViewEnabled)
    }

    @Test
    fun tileOverlaysAreShownIn3dWhereverThe3dViewOpens() {
        listOf(PhoneMapSource.Online, mapsforge, mbtiles, PhoneMapSource.NoMap).forEach { base ->
            val in3d = layerState(base, hasElevation = true).copy(terrain3dEnabled = true)
            assertEquals(null, tileOverlayBlock(in3d, online = true))
            assertEquals(LayerOverlayBlock.NO_INTERNET, tileOverlayBlock(in3d, online = false))
        }
        val vector =
            layerState(PhoneMapSource.Online, hasElevation = true)
                .copy(baseOnlineSource = PhoneOnlineMapSource.OPEN_FREE_MAP)
        assertEquals(null, tileOverlayBlock(vector, online = true))
        assertEquals(
            LayerOverlayBlock.TERRAIN_3D,
            tileOverlayBlock(vector.copy(terrain3dEnabled = true), online = true),
        )
        // The remembered online map does not matter while an offline map is shown.
        assertEquals(null, tileOverlayBlock(vector.copy(base = mapsforge, terrain3dEnabled = true), online = true))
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

    private companion object {
        val M = Shortcut.MAGNIFIER
    }
}
