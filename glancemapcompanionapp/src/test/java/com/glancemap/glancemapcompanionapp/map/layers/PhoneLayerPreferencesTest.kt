package com.glancemap.glancemapcompanionapp.map.layers

import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapSource
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMap
import com.glancemap.glancemapcompanionapp.map.render.PhoneOnlineMapSource
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapSettings
import com.glancemap.glancemapcompanionapp.map.tools.MapToolsLayerState
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapComparisonLayer
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapComparisonState
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

class PhoneLayerPreferencesTest {
    private val alps = PhoneOfflineMap(File("/maps/alps.map"))
    private val bayern = PhoneOfflineMap(File("/maps/bayern.map"))
    private val topo = PhoneOnlineMapSource.OPEN_TOPO
    private val osm = PhoneOnlineMapSource.OPEN_STREET_MAP

    @Test
    fun recentMapMovesToFrontWithoutDuplicatesAndIsCapped() {
        val keys = (1..PHONE_LAYER_RECENT_MAP_LIMIT).map { "online:$it" }

        assertEquals(
            listOf("online:3", "online:1", "online:2"),
            listOf("online:1", "online:2", "online:3").withRecentMap("online:3"),
        )
        assertEquals(PHONE_LAYER_RECENT_MAP_LIMIT, keys.withRecentMap("offline:new").size)
        assertEquals("offline:new", keys.withRecentMap("offline:new").first())
    }

    @Test
    fun offlineRecentKeyIgnoresContentRevision() {
        val updated = PhoneOfflineMap(alps.file, contentRevision = "new-download")

        assertEquals(
            PhoneMapComparisonLayer.Offline(alps).recentMapKey(),
            PhoneMapComparisonLayer.Offline(updated).recentMapKey(),
        )
    }

    @Test
    fun quickMapsPutPinnedThenRecentThenFillWithAvailableMaps() {
        val maps =
            phoneLayerQuickMaps(
                recentMapKeys =
                    listOf("online:${osm.name}", "offline:removed.map", "offline:${bayern.selectionIdentity}"),
                offlineMaps = listOf(alps, bayern),
                onlineSources = listOf(topo, osm),
                limit = 4,
                pinnedFirst = PhoneMapComparisonLayer.Online(topo),
            )

        assertEquals(
            listOf(
                PhoneMapComparisonLayer.Online(topo),
                PhoneMapComparisonLayer.Online(osm),
                PhoneMapComparisonLayer.Offline(bayern),
                PhoneMapComparisonLayer.Offline(alps),
            ),
            maps,
        )
    }

    @Test
    fun pickerOnlineMapsFollowSettingsRatherThanRecentOrder() {
        val choices =
            listOf(
                LayerMapChoice(PhoneMapComparisonLayer.Online(osm), "OSM"),
                LayerMapChoice(PhoneMapComparisonLayer.Online(topo), "Topo"),
            )

        assertEquals(choices.reversed(), choices.inOnlineSourceOrder(listOf(topo, osm)))
    }

    @Test
    fun shortcutMoveReordersOnlyValidIndices() {
        val order = listOf(PhoneLayerShortcut.ELEVATION, PhoneLayerShortcut.MEASURE, PhoneLayerShortcut.NIGHT)

        assertEquals(
            listOf(PhoneLayerShortcut.MEASURE, PhoneLayerShortcut.NIGHT, PhoneLayerShortcut.ELEVATION),
            order.movedLayerTile(0, 2),
        )
        assertEquals(order, order.movedLayerTile(0, 5))
    }

    @Test
    fun dropIndexFollowsWholeGridCellsAndStaysInRange() {
        fun drop(
            from: Int,
            x: Float,
            y: Float,
        ) = PhoneLayerShortcutGrid(cellWidthPx = 100, cellHeightPx = 80, columns = 4, count = 7).dropIndex(from, x, y)

        assertEquals(1, drop(1, 40f, 30f))
        assertEquals(2, drop(1, 60f, 0f))
        assertEquals(5, drop(1, 0f, 80f))
        assertEquals(6, drop(1, 400f, 400f))
        assertEquals(0, drop(5, -400f, -400f))
        assertEquals(3, PhoneLayerShortcutGrid(0, 0, 4, 7).dropIndex(3, 500f, 500f))
    }

    @Test
    fun heldTilePreviewsTheOrderItsDropGives() {
        val order = PhoneLayerShortcut.entries.toList()
        for (from in order.indices) {
            for (to in order.indices) {
                val preview = order.indices.sortedBy { heldShortcutSlot(it, from, to) }.map(order::get)
                assertEquals(order.movedLayerTile(from, to), preview)
            }
        }
    }

    @Test
    fun pickerOpensOnTheSlotsKindOrTheOnlyTabWithMaps() {
        assertEquals(LayerPickerTab.OFFLINE, layerPickerInitialTab(PhoneMapComparisonLayer.Offline(alps), 0))
        assertEquals(LayerPickerTab.ONLINE, layerPickerInitialTab(PhoneMapComparisonLayer.Online(topo), 3))
        assertEquals(LayerPickerTab.OFFLINE, layerPickerInitialTab(null, 2))
        assertEquals(LayerPickerTab.ONLINE, layerPickerInitialTab(null, 0))
    }

    @Test
    fun pickerSearchMatchesLabelsIgnoringCaseAndBlankQueriesKeepEverything() {
        val choices =
            listOf(
                LayerMapChoice(PhoneMapComparisonLayer.Offline(alps), label = "Alps"),
                LayerMapChoice(PhoneMapComparisonLayer.Offline(bayern), label = "Bayern"),
            )

        assertEquals(listOf("Bayern"), choices.matchingLayerSearch(" bay ").map { it.label })
        assertEquals(choices, choices.matchingLayerSearch("  "))
        assertEquals(emptyList<LayerMapChoice>(), choices.matchingLayerSearch("cape"))
    }

    @Test
    fun offlineFileNamesBecomeReadableMapNames() {
        assertEquals("Balkan", phoneOfflineMapFriendlyName("Balkan_oam.osm.map"))
        assertEquals("Cape Verde", phoneOfflineMapFriendlyName("CapeVerde_oam.osm.map"))
        assertEquals("Bosnia-Herzegovina", phoneOfflineMapFriendlyName("Bosnia-Herzegovina_oam.osm.map"))
        assertEquals("my alps 2024", phoneOfflineMapFriendlyName("my_alps_2024.MAP"))
        assertEquals("my alps", phoneOfflineMapFriendlyName("my_alps.mbtiles"))
        assertEquals("alps", phoneOfflineMapFriendlyName("alps"))
        assertEquals(".map", phoneOfflineMapFriendlyName(".map"))
    }

    @Test
    fun mbtilesComparisonDefaultsToAnotherMapRatherThanAnUnavailableTheme() {
        val map = PhoneOfflineMap(File("/maps/alps.mbtiles"))
        val state =
            MapToolsLayerState(
                base = PhoneMapSource.Offline(map),
                baseOnlineSource = topo,
                offlineMaps = listOf(map),
                onlineSources = listOf(topo),
                comparison = PhoneMapComparisonState(),
                hasElevationData = false,
                mapSettings = PhoneMapSettings(),
            )
        assertEquals(PhoneMapComparisonLayer.Online(topo), layerDefaultComparison(state))
    }

    @Test
    fun defaultOrderPutsLiveToolsFirstThenMapViews() {
        val liveRow = PhoneLayerShortcut.entries.take(4)
        val mapRow = PhoneLayerShortcut.entries.drop(4)

        assertEquals(listOf("ELEVATION", "DISTANCE", "LIVE_ROUTING", "MEASURE"), liveRow.map { it.name })
        // Slope moved to the Overlays row; a saved list naming it simply drops it.
        assertEquals(listOf("TERRAIN_3D", "HILLSHADE", "NIGHT", "TILT", "CONTOURS"), mapRow.map { it.name })
        val saved = listOf(PhoneLayerShortcut.NIGHT, PhoneLayerShortcut.TERRAIN_3D, PhoneLayerShortcut.ELEVATION)
        // A hidden shortcut stays hidden when the default order is applied to a saved one.
        assertEquals(
            listOf(PhoneLayerShortcut.ELEVATION, PhoneLayerShortcut.TERRAIN_3D, PhoneLayerShortcut.NIGHT),
            saved.inDefaultOrder(),
        )
    }

    @Test
    fun hiddenShortcutsAreEverythingNotVisible() {
        val state = PhoneLayerPreferencesState(visibleShortcuts = listOf(PhoneLayerShortcut.NIGHT))

        assertEquals(PhoneLayerShortcut.entries - PhoneLayerShortcut.NIGHT, state.hiddenShortcuts)
    }
}
