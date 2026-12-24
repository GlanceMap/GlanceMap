package com.glancemap.glancemapwearos.presentation.features.maps.online

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mapsforge.core.model.Tile

class OnlineMapSelectionTest {
    @Test
    fun anOnlineMapIsNotAFileOnTheWatch() {
        assertTrue(isOnlineMapSelection(OPEN_TOPO_MAP_SELECTION))
        assertNull(offlineMapPathOf(OPEN_TOPO_MAP_SELECTION))
    }

    @Test
    fun aMapFileKeepsItsPathAndNoMapStaysNoMap() {
        assertFalse(isOnlineMapSelection("/maps/Alps_West.map"))
        assertEquals("/maps/Alps_West.map", offlineMapPathOf(" /maps/Alps_West.map "))
        assertNull(offlineMapPathOf(null))
        assertNull(offlineMapPathOf("  "))
    }

    @Test
    fun tilesTheServerHasAreAskedForAsTheyAre() {
        val tile = Tile(17000, 11700, 15, 512)
        assertEquals(tile, onlineSourceTile(tile, OPEN_TOPO_MAP_MAX_ZOOM))
        assertEquals("https://a.tile.opentopomap.org/15/17000/11700.png", openTopoMapTileUrl(tile))
    }

    @Test
    fun deeperZoomShowsAPartOfTheDeepestTile() {
        val tile = Tile(4 * 1000 + 3, 4 * 2000 + 1, 19, 512)
        assertEquals(Tile(1000, 2000, 17, 512), onlineSourceTile(tile, 17))
        assertEquals(OnlineTileCrop(left = 384, top = 128, right = 512, bottom = 256), onlineTileCrop(tile, 17))
    }
}
