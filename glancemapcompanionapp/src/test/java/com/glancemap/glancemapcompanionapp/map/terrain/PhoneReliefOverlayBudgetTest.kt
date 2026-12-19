package com.glancemap.glancemapcompanionapp.map.terrain

import com.glancemap.glancemapcompanionapp.map.mapsforge.phoneMapsforgeTilesPerScreen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneReliefOverlayBudgetTest {
    @Test
    fun slopesStayOffBelowZoom11() {
        assertFalse(phoneReliefVisibleAtZoom(10))
        assertEquals(0, phoneReliefSamplesPerTile(zoom = 10, tileSizePx = 512))
    }

    @Test
    fun slopesShowFromZoom11AndAtZoom13() {
        assertTrue(phoneReliefVisibleAtZoom(11))
        assertTrue(phoneReliefVisibleAtZoom(12))
        assertTrue(phoneReliefVisibleAtZoom(13))
    }

    @Test
    fun zooms11And12CostWhatAZoom13TileCosts() {
        val zoom13 = phoneReliefSamplesPerTile(zoom = 13, tileSizePx = 512)

        assertEquals(64 * 64, zoom13)
        assertEquals(zoom13, phoneReliefSamplesPerTile(zoom = 11, tileSizePx = 512))
        assertEquals(zoom13, phoneReliefSamplesPerTile(zoom = 12, tileSizePx = 512))
    }

    @Test
    fun closerZoomsKeepTheirFinerSteps() {
        assertEquals(8, phoneReliefSampleStepPx(14))
        assertEquals(4, phoneReliefSampleStepPx(15))
        assertEquals(4, phoneReliefSampleStepPx(16))
        assertEquals(2, phoneReliefSampleStepPx(17))
    }

    @Test
    fun aPartialLastBlockStillCountsAsASample() {
        assertEquals(3 * 3, phoneReliefSamplesPerTile(zoom = 13, tileSizePx = 20))
    }

    @Test
    fun theTileCapCoversTheGalaxyS8ScreenInEitherOrientation() {
        // 720x1336 at density 2 draws 512 px tiles; the rotation square spans the diagonal.
        val portrait = phoneMapsforgeTilesPerScreen(720, 1336, 512)
        val landscape = phoneMapsforgeTilesPerScreen(1336, 720, 512)

        assertEquals(16, portrait)
        assertEquals(portrait, landscape)
        assertTrue(portrait <= PHONE_RELIEF_MAX_VISIBLE_TILES)
        assertTrue(PHONE_RELIEF_CACHE_ENTRIES >= PHONE_RELIEF_MAX_VISIBLE_TILES)
    }
}
