package com.glancemap.glancemapcompanionapp.map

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
    fun shortcutMoveReordersOnlyValidIndices() {
        val order = listOf(PhoneLayerShortcut.ELEVATION, PhoneLayerShortcut.MEASURE, PhoneLayerShortcut.NIGHT)

        assertEquals(
            listOf(PhoneLayerShortcut.MEASURE, PhoneLayerShortcut.NIGHT, PhoneLayerShortcut.ELEVATION),
            order.movedShortcut(0, 2),
        )
        assertEquals(order, order.movedShortcut(0, 5))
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
    fun mapRowIndexCountsGroupLabelsSoTheSelectionCanBeScrolledIntoView() {
        fun choice(layer: PhoneMapComparisonLayer) = LayerMapChoice(layer, label = "", detail = "")
        val offline =
            listOf(choice(PhoneMapComparisonLayer.Offline(alps)), choice(PhoneMapComparisonLayer.Offline(bayern)))
        val online = listOf(choice(PhoneMapComparisonLayer.Online(topo)))

        assertEquals(1, layerMapRowItemIndex(offline, online, PhoneMapComparisonLayer.Offline(alps).recentMapKey()))
        assertEquals(4, layerMapRowItemIndex(offline, online, PhoneMapComparisonLayer.Online(topo).recentMapKey()))
        assertEquals(1, layerMapRowItemIndex(emptyList(), online, PhoneMapComparisonLayer.Online(topo).recentMapKey()))
        assertEquals(-1, layerMapRowItemIndex(offline, online, null))
    }

    @Test
    fun hiddenShortcutsAreEverythingNotVisible() {
        val state = PhoneLayerPreferencesState(visibleShortcuts = listOf(PhoneLayerShortcut.NIGHT))

        assertEquals(PhoneLayerShortcut.entries - PhoneLayerShortcut.NIGHT, state.hiddenShortcuts)
    }
}
