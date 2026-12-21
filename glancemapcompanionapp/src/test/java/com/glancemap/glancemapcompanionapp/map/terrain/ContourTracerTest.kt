package com.glancemap.glancemapcompanionapp.map.terrain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.hypot

class ContourTracerTest {
    @Test
    fun coneGivesOneClosedRingPerLevelAtTheExpectedRadius() {
        // A cone 1000 m high at the centre, falling 100 m per grid unit.
        val grid = grid(21) { x, y -> 1000f - 100f * hypot(x - 10.0, y - 10.0).toFloat() }

        val lines = traceContours(grid, listOf(500, 700, 900))

        assertEquals(listOf(500, 700, 900), lines.map { it.elevation })
        lines.forEach { line ->
            assertTrue(line.closed)
            val expectedRadius = (1000 - line.elevation) / 100.0
            line.points.asList().chunked(2).forEach { (x, y) ->
                assertEquals(expectedRadius, hypot(x - 10.0, y - 10.0), 0.08)
            }
        }
    }

    @Test
    fun rampGivesOneOpenStraightLinePerLevelAcrossTheGrid() {
        val grid = grid(11) { x, _ -> x * 10f }

        val lines = traceContours(grid, listOf(25, 50))

        assertEquals(2, lines.size)
        lines.forEach { line ->
            assertFalse(line.closed)
            assertEquals(11, line.pointCount)
            val xs = line.points.filterIndexed { index, _ -> index % 2 == 0 }
            xs.forEach { assertEquals(line.elevation / 10.0, it.toDouble(), 1e-5) }
            val ys = line.points.filterIndexed { index, _ -> index % 2 == 1 }.sorted()
            assertEquals(0f, ys.first())
            assertEquals(10f, ys.last())
        }
    }

    @Test
    fun levelsOutsideTheGridGiveNothing() {
        val grid = grid(5) { x, y -> (x + y).toFloat() }

        assertTrue(traceContours(grid, listOf(-10, 100)).isEmpty())
    }

    @Test
    fun voidsStopLinesWithoutJoiningAcrossThem() {
        // A ramp with a void column in the middle: the 25 m line runs through it in x, so it must stop at the
        // void's edge rather than continue through invented values.
        val grid =
            grid(11) { x, y ->
                if (y == 5) Float.NaN else x * 10f
            }

        val lines = traceContours(grid, listOf(25))

        assertEquals(2, lines.size)
        lines.forEach { line ->
            assertFalse(line.closed)
            line.points
                .asList()
                .chunked(2)
                .forEach { (_, y) -> assertTrue(abs(y - 5f) >= 1f) }
        }
    }

    @Test
    fun aGridOfOnlyVoidsGivesNothing() {
        val grid = grid(4) { _, _ -> Float.NaN }

        assertTrue(traceContours(grid, listOf(0, 10)).isEmpty())
    }

    @Test
    fun saddleFollowsTheCellMean() {
        // Top-left and bottom-right are high. A mean of 50 joins the high ground across the cell; 40 does not.
        val high = ContourGrid(2, 2, floatArrayOf(100f, 0f, 0f, 100f))
        val low = ContourGrid(2, 2, floatArrayOf(100f, 0f, 0f, 60f))

        val joined = traceContours(high, listOf(50))
        val separate = traceContours(low, listOf(50))

        assertEquals(2, joined.size)
        assertEquals(2, separate.size)
        // Joined: each line cuts off one low corner, so it stays near that corner (top-right, bottom-left).
        val joinedCentres = joined.map { it.centre() }.sortedBy { it.first }
        assertTrue(joinedCentres[0].first < 0.5 && joinedCentres[0].second > 0.5)
        assertTrue(joinedCentres[1].first > 0.5 && joinedCentres[1].second < 0.5)
    }

    @Test
    fun smoothingKeepsOpenEndsAndStaysInsideTheOutline() {
        val line = ContourLine(100, floatArrayOf(0f, 0f, 1f, 1f, 2f, 0f), closed = false)

        val smooth = smoothContour(line)

        assertEquals(0f, smooth.points[0])
        assertEquals(0f, smooth.points[1])
        assertEquals(2f, smooth.points[smooth.points.size - 2])
        assertEquals(0f, smooth.points[smooth.points.size - 1])
        smooth.points.asList().chunked(2).forEach { (x, y) ->
            assertTrue(x in 0f..2f && y in 0f..1f)
        }
    }

    @Test
    fun smoothingAClosedRingKeepsItClosedAndDoublesItsPoints() {
        val square = ContourLine(100, floatArrayOf(0f, 0f, 2f, 0f, 2f, 2f, 0f, 2f), closed = true)

        val smooth = smoothContour(square)

        assertTrue(smooth.closed)
        assertEquals(8, smooth.pointCount)
    }

    private fun grid(
        size: Int,
        value: (Int, Int) -> Float,
    ): ContourGrid = ContourGrid(size, size, FloatArray(size * size) { value(it % size, it / size) })

    private fun ContourLine.centre(): Pair<Double, Double> {
        val pairs = points.asList().chunked(2)
        return pairs.map { it[0].toDouble() }.average() to pairs.map { it[1].toDouble() }.average()
    }
}
