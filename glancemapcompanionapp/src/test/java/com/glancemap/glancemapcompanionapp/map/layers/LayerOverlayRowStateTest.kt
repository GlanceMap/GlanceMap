package com.glancemap.glancemapcompanionapp.map.layers

import com.glancemap.glancemapcompanionapp.testing.InMemorySharedPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LayerOverlayRowStateTest {
    private val stored = InMemorySharedPreferences()
    private val overlays = PhoneTileOverlayPreferences(stored)

    private fun specs(block: LayerOverlayBlock? = null) = tileOverlaySpecs(overlays, block)

    @Test
    fun countsTheTilesThatDoNotFitAndThoseOfThemThatAreOn() {
        overlays.update(PhoneTileOverlay.entries.first(), true)
        overlays.update(PhoneTileOverlay.entries.last(), true)

        val row = LayerOverlayRowState(specs())

        assertEquals(PhoneTileOverlay.entries.size - LAYER_SHORTCUT_COLUMNS, row.moreCount)
        assertEquals(1, row.moreActiveCount)
        // One that is chosen but cannot be shown now is not on the map.
        assertEquals(0, LayerOverlayRowState(specs(LayerOverlayBlock.NO_INTERNET)).moreActiveCount)
    }

    @Test
    fun tilesThatAllFitNeedNoGridEvenWhenTheRowWasLeftOpen() {
        val row = LayerOverlayRowState(specs().take(LAYER_SHORTCUT_COLUMNS), hiddenCount = 3, expanded = true)

        assertEquals(0, row.moreCount)
        assertFalse(row.showsGrid)
        assertTrue(LayerOverlayRowState(specs(), expanded = true).showsGrid)
    }

    @Test
    fun theOpenRowIsRememberedAndSurvivesResettingTheTiles() {
        val store = PhoneLayerPreferences(stored)
        assertFalse(store.load().overlaysExpanded)

        store.save(store.load().copy(overlaysExpanded = true))
        store.resetTileOrders()

        assertTrue(PhoneLayerPreferences(stored).load().overlaysExpanded)
    }

    @Test
    fun theOpenMeasureDrawingIsRememberedAndSurvivesResettingTheTiles() {
        val store = PhoneLayerPreferences(stored)
        assertFalse(store.load().measureDrawingOpen)

        store.save(store.load().copy(measureDrawingOpen = true))
        store.resetTileOrders()

        assertTrue(PhoneLayerPreferences(stored).load().measureDrawingOpen)
    }
}
