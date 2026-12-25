package com.glancemap.glancemapwearos.presentation.features.maps.online

import org.junit.Assert.assertEquals
import org.junit.Test
import org.mapsforge.core.model.Tile

class OnlineTileGeometryTest {
    @Test
    fun tilesTheServerHasAreShownWhole() {
        val tile = Tile(17000, 11700, 15, 512)
        assertEquals(tile, onlineSourceTile(tile, 17))
        assertEquals(OnlineTileCrop(left = 0, top = 0, right = 512, bottom = 512), onlineTileCrop(tile, 17))
    }

    @Test
    fun deeperZoomShowsAPartOfTheDeepestTile() {
        val tile = Tile(4 * 1000 + 3, 4 * 2000 + 1, 19, 512)
        assertEquals(Tile(1000, 2000, 17, 512), onlineSourceTile(tile, 17))
        assertEquals(OnlineTileCrop(left = 384, top = 128, right = 512, bottom = 256), onlineTileCrop(tile, 17))
    }
}
