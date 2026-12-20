package com.glancemap.glancemapcompanionapp.map.offline

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MbtilesTileBoundsTest {
    @Test
    fun oneTileCoversItsOwnArea() {
        val world = requireNotNull(mbtilesTileBounds(FakeIndex(listOf(Tile(0, 0, 0)))))
        assertEquals(-180.0, world.west, 0.0)
        assertEquals(180.0, world.east, 0.0)
        assertEquals(-85.0511, world.south, 0.001)
        assertEquals(85.0511, world.north, 0.001)
    }

    @Test
    fun rowsCountFromTheSouth() {
        val northEast = requireNotNull(mbtilesTileBounds(FakeIndex(listOf(Tile(1, 1, 1)))))
        assertEquals(0.0, northEast.west, 0.0)
        assertEquals(0.0, northEast.south, 1e-9)
        assertEquals(180.0, northEast.east, 0.0)
        assertTrue(northEast.north > 85.0)
    }

    @Test
    fun coarseWorldTilesDoNotMoveTheStart() {
        // Chamonix at zoom 12, with world tiles above it.
        val detail = (2125L..2128L).flatMap { x -> (2636L..2638L).map { y -> Tile(12, x, y) } }
        val bounds = requireNotNull(mbtilesTileBounds(FakeIndex(listOf(Tile(0, 0, 0), Tile(1, 0, 0)) + detail)))
        assertTrue(6.87 in bounds.west..bounds.east)
        assertTrue(45.92 in bounds.south..bounds.north)
        assertTrue(bounds.east - bounds.west < 0.5)
    }

    @Test
    fun wideMapsNeedOnlyAFewLookups() {
        val index = FakeIndex((0L until 4_000L).map { Tile(14, it, 9_000L + it % 2) })
        val bounds = requireNotNull(mbtilesTileBounds(index))
        assertEquals(-180.0, bounds.west, 0.0)
        assertTrue("${index.lookups} lookups", index.lookups < 40)
    }

    @Test
    fun emptyOrImpossibleTilesGiveNoArea() {
        assertNull(mbtilesTileBounds(FakeIndex(emptyList())))
        assertNull(mbtilesTileBounds(FakeIndex(listOf(Tile(31, 0, 0)))))
        assertNull(mbtilesTileBounds(FakeIndex(listOf(Tile(1, 5, 0)))))
    }

    private data class Tile(
        val zoom: Int,
        val x: Long,
        val y: Long,
    )

    private class FakeIndex(
        private val tiles: List<Tile>,
    ) : MbtilesTileIndex {
        var lookups = 0

        override fun highestZoom(): Int? = looked { tiles.maxOfOrNull(Tile::zoom) }

        override fun columns(zoom: Int): LongRange? = looked { tiles.filter { it.zoom == zoom }.map(Tile::x).range() }

        override fun columnFrom(
            zoom: Int,
            column: Long,
        ): Long? = looked { tiles.filter { it.zoom == zoom && it.x >= column }.minOfOrNull(Tile::x) }

        override fun rows(
            zoom: Int,
            column: Long,
        ): LongRange? = looked { tiles.filter { it.zoom == zoom && it.x == column }.map(Tile::y).range() }

        private fun List<Long>.range(): LongRange? = if (isEmpty()) null else min()..max()

        private fun <T> looked(read: () -> T): T = read().also { lookups += 1 }
    }
}
