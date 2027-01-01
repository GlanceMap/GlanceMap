package com.glancemap.glancemapcompanionapp.map.layers

import com.glancemap.glancemapcompanionapp.testing.InMemorySharedPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import com.glancemap.glancemapcompanionapp.map.layers.PhoneLayerOverlay as Overlay
import com.glancemap.glancemapcompanionapp.map.layers.PhoneLayerShortcut as Shortcut

class PhoneLayerHiddenTilesTest {
    private val stored = InMemorySharedPreferences()
    private val store = PhoneLayerPreferences(stored)

    @Test
    fun aNewPanelStartsWithFewTiles() {
        val state = store.load()

        assertEquals(listOf(Shortcut.NIGHT, Shortcut.CONTOURS), state.hiddenShortcuts)
        assertEquals(
            listOf(
                Overlay.NAMES,
                Overlay.HIKING_ROUTES,
                Overlay.WINTER_ROUTES,
                Overlay.FORECAST,
                Overlay.RADAR,
                Overlay.LIGHTNING,
                Overlay.SNOW,
            ),
            state.visibleOverlays,
        )
        assertEquals(9, state.hiddenTileCount)
        assertFalse(state.hiddenTilesHintSeen)
    }

    @Test
    fun aFullListThatWasOnlySavedAlongWithOtherThingsGetsTheNewDefaults() {
        saveOrders(Shortcut.entries, Overlay.entries, version = 4)

        assertEquals(defaultLayerShortcuts, store.load().visibleShortcuts)
        assertEquals(defaultLayerOverlays, store.load().visibleOverlays)
    }

    @Test
    fun aFullListFromBeforeTheLatestTilesGetsTheNewDefaultsToo() {
        // Slope and the magnifier did not exist in version 2, nor lightning in overlay version 3.
        val shortcuts = Shortcut.entries.filter { it.addedInOrderVersion <= 2 }
        val overlays = Overlay.entries.filter { it.addedInOrderVersion <= 2 }
        saveOrders(shortcuts, overlays, version = 2)

        assertEquals(defaultLayerShortcuts, store.load().visibleShortcuts)
        assertEquals(defaultLayerOverlays, store.load().visibleOverlays)
    }

    @Test
    fun anEditedPanelKeepsItsTilesAndTheirOrder() {
        val shortcuts = listOf(Shortcut.CONTOURS) + (Shortcut.entries - Shortcut.CONTOURS)
        val overlays = Overlay.entries - Overlay.RADAR
        saveOrders(shortcuts, overlays, version = 4)

        assertEquals(shortcuts, store.load().visibleShortcuts)
        assertEquals(overlays, store.load().visibleOverlays)
    }

    @Test
    fun everyTileShownFromNowOnIsTheUsersChoiceAndStays() {
        store.save(store.load().copy(visibleShortcuts = Shortcut.entries, visibleOverlays = Overlay.entries))

        assertEquals(0, store.load().hiddenTileCount)
    }

    @Test
    fun theHintStaysReadAfterAReset() {
        store.save(store.load().copy(hiddenTilesHintSeen = true))
        store.resetTileOrders()

        assertTrue(store.load().hiddenTilesHintSeen)
    }

    @Test
    fun aHiddenTileThatIsOnShowsAfterTheVisibleOnes() {
        val visible = listOf(Shortcut.SLOPE, Shortcut.MEASURE)
        val hidden = Shortcut.entries - visible.toSet()

        assertEquals(visible, shownLayerTiles(visible, hidden) { false })
        assertEquals(visible + Shortcut.CONTOURS, shownLayerTiles(visible, hidden) { it == Shortcut.CONTOURS })
    }

    @Test
    fun onlyHidingOneTileOffersUndoWithItsFormerPlace() {
        val before = listOf("a", "b", "c")

        assertEquals(JustHiddenLayerTile("b", before), justHiddenLayerTile(before, listOf("a", "c")))
        assertEquals(null, justHiddenLayerTile(before, listOf("b", "a", "c")))
        assertEquals(null, justHiddenLayerTile(before, before + "d"))
        assertEquals(null, justHiddenLayerTile(before, listOf("a")))
        // A reset can drop one tile and move the others; that is not a hidden tile to undo.
        assertEquals(null, justHiddenLayerTile(before, listOf("c", "a")))
    }

    private fun saveOrders(
        shortcuts: List<Shortcut>,
        overlays: List<Overlay>,
        version: Int,
    ) {
        stored
            .edit()
            .putString("visible_shortcuts", shortcuts.joinToString(",") { it.name })
            .putInt("shortcut_order", version)
            .putString("visible_overlays", overlays.joinToString(",") { it.name })
            .putInt("overlay_order", version)
            .apply()
    }
}
