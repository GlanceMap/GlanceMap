package com.glancemap.glancemapcompanionapp.discovery.bavaria

import com.glancemap.trailcore.geo.GeoPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class JoinedWalkTest {
    @Test
    fun piecesInAnyOrderAndDirectionBecomeOneWalk() {
        val walk = joinPieces(listOf(planar(0 to 0, 100 to 0), planar(300 to 0, 200 to 0), planar(100 to 0, 200 to 0)))
        assertEquals(300.0, walk.lines.single().lengthMeters, 0.01)
        assertEquals(listOf(0 to 0, 300 to 0), walk.lines.single().ends())
    }

    @Test
    fun aRoundWalkInPiecesIsClosed() {
        val walk = joinPieces(listOf(planar(0 to 0, 100 to 0, 100 to 100), planar(0 to 0, 0 to 100, 100 to 100)))
        assertEquals(400.0, walk.lines.single().lengthMeters, 0.01)
        assertEquals(
            1,
            walk.lines
                .single()
                .ends()
                .distinct()
                .size,
        )
        assertEquals(0, walk.junctions)
    }

    @Test
    fun aShortPathToARoundWalkIsWalkedInAndOut() {
        val access = planar(-150 to 0, 0 to 0)
        val round = planar(0 to 0, 300 to 0, 300 to 300, 0 to 300, 0 to 0)
        val walk = joinPieces(listOf(round, access)).lines.single()
        assertEquals(1500.0, walk.lengthMeters, 0.01)
        assertEquals(listOf(-150 to 0, -150 to 0), walk.ends())

        // The path may meet the round anywhere on it.
        val passing = planar(0 to 0, 150 to 0, 300 to 0, 300 to 300, 0 to 300, 0 to 0)
        val midway = joinPieces(listOf(passing, planar(150 to -100, 150 to 0))).lines.single()
        assertEquals(1400.0, midway.lengthMeters, 0.01)
        assertEquals(listOf(150 to -100, 150 to -100), midway.ends())
    }

    @Test
    fun aLongWalkThatEndsWithARoundIsNotWalkedBack() {
        val round = planar(0 to 0, 100 to 0, 100 to 100, 0 to 0)
        val walk = joinPieces(listOf(round, planar(-5000 to 0, 0 to 0))).lines.single()
        assertEquals(5000 + round.lengthMeters, walk.lengthMeters, 0.01)
        assertEquals(listOf(-5000 to 0, 0 to 0), walk.ends())
    }

    @Test
    fun whatCannotBeWalkedInOneGoStaysSeveralLinesWithEveryPieceOnce() {
        val apart = joinPieces(listOf(planar(0 to 0, 100 to 0), planar(150 to 0, 300 to 0)))
        assertEquals(2, apart.lines.size)
        val arms = listOf(100 to 0, -100 to 0, 0 to 100, 0 to -90)
        val star = joinPieces(arms.map { planar(0 to 0, it) })
        assertEquals(390.0, star.lines.sumOf { it.lengthMeters }, 0.01)
        assertEquals(2, star.lines.size)
        assertEquals(1, star.junctions)
    }

    @Test
    fun aNetworkIsToldByItsNameOrItsManyJunctions() {
        fun row(name: String) = mapOf("Name" to name)
        assertTrue(row("Wanderwegenetz").isNetwork())
        assertTrue(row("Wegenetz der Gemeinde").isNetwork())
        assertFalse(row("weiß auf rot W2 (Achrundweg)").isNetwork())
        assertFalse(row("642").isNetwork())

        val crossings = (0..99).map { it / 10 to it % 10 }
        val grid = crossings.flatMap { (a, b) -> listOf(planar(a to b, a + 1 to b), planar(a to b, a to b + 1)) }
        assertTrue(joinPieces(grid).isNetwork())
        assertFalse(joinPieces(grid.take(6)).isNetwork())
    }

    @Test
    fun theGridAgreesWithKnownPlaces() {
        // Munich, worked out with another formula (Redfearn), then there and back all over Bavaria.
        val (east, north) = BavariaGrid.fromGeoPoint(GeoPoint(48.138611, 11.573333))
        assertEquals(691_437.326, east, 0.001)
        assertEquals(5_334_909.219, north, 0.001)
        for (latitude in listOf(47.2, 48.9, 50.6)) {
            for (longitude in listOf(8.9, 11.0, 13.9)) {
                val (gridEast, gridNorth) = BavariaGrid.fromGeoPoint(GeoPoint(latitude, longitude))
                val back = BavariaGrid.toGeoPoint(gridEast, gridNorth)
                assertEquals(latitude, back.latitude, 1e-8)
                assertEquals(longitude, back.longitude, 1e-8)
            }
        }
    }

    private fun PlanarLine.ends(): List<Pair<Int, Int>> {
        val ends = listOf(0, lastIndex)
        return ends.map { (easts[it] - 600_000).toInt() to (norths[it] - 5_300_000).toInt() }
    }
}
