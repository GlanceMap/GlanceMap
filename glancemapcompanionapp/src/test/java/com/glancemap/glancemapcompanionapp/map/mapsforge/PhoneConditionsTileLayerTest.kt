package com.glancemap.glancemapcompanionapp.map.mapsforge

import com.glancemap.glancemapcompanionapp.map.conditions.PhoneConditionsImage
import com.glancemap.glancemapcompanionapp.map.conditions.europeRadarImage
import com.glancemap.glancemapcompanionapp.map.conditions.radarImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mapsforge.core.model.Tile
import java.time.Instant

class PhoneConditionsTileLayerTest {
    private val now = Instant.parse("2026-01-02T03:10:00Z")
    private val old = requireNotNull(europeRadarImage(Instant.parse("2026-01-02T03:00:00Z"), now))
    private val new = requireNotNull(europeRadarImage(Instant.parse("2026-01-02T03:05:00Z"), now))
    private val left = Tile(0, 0, 9, 256)
    private val right = Tile(1, 0, 9, 256)
    private val view = setOf(left, right)
    private val memory = PhoneConditionsTileMemory<String>(keptTiles = 4)

    private fun load(
        image: PhoneConditionsImage,
        vararg tiles: Tile,
    ) = tiles.forEach { memory.loaded(PhoneConditionsTileKey(image, it), "${image.frame} ${it.tileX}") }

    private fun shownFrames(at: Instant = now): Set<String> =
        memory
            .frame(view, at)
            ?.tiles
            .orEmpty()
            .values
            .map { it.substringBefore(' ') }
            .toSet()

    @Test
    fun theFirstImageAppearsTileByTile() {
        assertNull(memory.frame(view, now))
        assertNull(memory.show(old, now))
        load(old, left)
        val frame = requireNotNull(memory.frame(view, now))
        assertEquals(setOf(left), frame.tiles.keys)
        assertEquals(setOf(PhoneConditionsTileKey(old, right)), frame.missing)
    }

    @Test
    fun aNewImageReplacesTheOldOneAsAWhole() {
        memory.show(old, now)
        load(old, left, right)
        assertEquals(old, memory.show(new, now))
        load(new, left)
        assertEquals(setOf("${old.frame}"), shownFrames())
        load(new, right)
        assertEquals(setOf("${new.frame}"), shownFrames())
        // Another view of the new image must not bring the old one back.
        assertTrue(requireNotNull(memory.frame(setOf(Tile(2, 0, 9, 256)), now)).tiles.isEmpty())
    }

    @Test
    fun aFailedTileDoesNotHoldTheOldImageAndWaitsForItsRetry() {
        memory.show(old, now)
        load(old, left, right)
        memory.show(new, now)
        load(new, left)
        memory.failed(PhoneConditionsTileKey(new, right))
        val frame = requireNotNull(memory.frame(view, now))
        assertEquals(setOf(left), frame.tiles.keys)
        assertTrue(frame.missing.isEmpty())
        assertTrue(memory.retryFailed())
        assertFalse(memory.retryFailed())
        assertEquals(setOf(PhoneConditionsTileKey(new, right)), memory.frame(view, now)?.missing)
    }

    @Test
    fun anOldImageIsNeverDrawnPastItsAgeLimit() {
        memory.show(old, now)
        load(old, left, right)
        assertNotNull(memory.frame(view, old.expiresAt.minusMillis(1)))
        assertNull(memory.frame(view, old.expiresAt))
        memory.show(new, now)
        assertEquals(setOf("${old.frame}"), shownFrames(old.expiresAt.minusMillis(1)))
        assertTrue(shownFrames(old.expiresAt).isEmpty())
    }

    @Test
    fun theWaitForTheNewImageCanBeEnded() {
        memory.show(old, now)
        load(old, left, right)
        memory.show(new, now)
        memory.dropPrevious()
        assertTrue(shownFrames().isEmpty())
    }

    @Test
    fun turningOffOrChangingTheServiceForgetsEverything() {
        memory.show(old, now)
        load(old, left, right)
        assertNull(memory.show(radarImage(Instant.parse("2026-01-02T03:09:00Z"), now), now))
        memory.show(null, now)
        assertNull(memory.frame(view, now))
        memory.show(old, now)
        // A download that ends after its image was replaced is ignored.
        load(new, left, right)
        assertEquals(2, memory.frame(view, now)?.missing?.size)
    }

    @Test
    fun onlyTheLatestTilesAreKept() {
        memory.show(old, now)
        val row = (0..9).map { Tile(it, 0, 9, 256) }
        row.forEach { tile ->
            load(old, tile)
            memory.frame(setOf(tile), now)
        }
        val missing = requireNotNull(memory.frame(row.toSet(), now)).missing.map { it.tile.tileX }
        assertEquals(listOf(0, 1, 2, 3, 4, 5), missing)
        // What the view itself needs is never dropped, however large it is.
        load(old, *row.toTypedArray())
        assertTrue(requireNotNull(memory.frame(row.toSet(), now)).missing.isEmpty())
        assertTrue(requireNotNull(memory.frame(row.toSet(), now)).missing.isEmpty())
    }

    @Test
    fun closeViewsShareTheDeepestTile() {
        assertEquals(Tile(3, 2, 5, 256), overlayParentTile(Tile(3, 2, 5, 256), 9))
        assertEquals(Tile(3, 2, 9, 256), overlayParentTile(Tile(15, 11, 11, 256), 9))
        assertEquals(OverlayTileCrop(0, 0, 256, 256), overlayTileCrop(Tile(3, 2, 5, 256), 5))
    }

    @Test
    fun theLayerGoesAboveTheBaseOfTheMap() {
        val blank = PhoneMapsforgeBlankLayer()
        val track = PhoneConditionsTileLayer { error("no download") }
        assertEquals(0, phoneConditionsLayerIndex(emptyList()))
        assertEquals(1, phoneConditionsLayerIndex(listOf(blank, track)))
    }
}
