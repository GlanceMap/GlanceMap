package com.glancemap.glancemapcompanionapp.map.weather

import kotlin.math.abs

/** A place on a grid of values, in rows and columns from its first corner. */
internal data class ContourPoint(
    val row: Double,
    val column: Double,
)

/** A closed line around values at or above a limit, or around a gap in them. */
internal class ContourRing(
    val points: List<ContourPoint>,
) {
    /** Positive when the ring runs counter-clockwise with rows upwards: around high values, not around a gap. */
    val signedArea: Double =
        points.indices.sumOf { index ->
            val a = points[index]
            val b = points[(index + 1) % points.size]
            a.column * b.row - b.column * a.row
        } / 2.0

    val isOutline: Boolean get() = signedArea > 0.0

    /** Even-odd test against the ring's straight edges. */
    fun contains(point: ContourPoint): Boolean {
        var inside = false
        points.indices.forEach { index ->
            val a = points[index]
            val b = points[(index + 1) % points.size]
            if ((a.row > point.row) != (b.row > point.row)) {
                val column = a.column + (point.row - a.row) / (b.row - a.row) * (b.column - a.column)
                if (point.column < column) inside = !inside
            }
        }
        return inside
    }

    /** Cuts every corner once at a quarter of its sides (Chaikin), which rounds the grid's steps. */
    fun smoothed(): ContourRing =
        ContourRing(
            points.indices.flatMap { index ->
                val a = points[index]
                val b = points[(index + 1) % points.size]
                listOf(a.towards(b, CORNER_CUT), a.towards(b, 1.0 - CORNER_CUT))
            },
        )

    private companion object {
        const val CORNER_CUT = 0.25
    }
}

internal class ContourPolygon(
    val outline: ContourRing,
    val holes: List<ContourRing>,
)

private fun ContourPoint.towards(
    other: ContourPoint,
    fraction: Double,
): ContourPoint = ContourPoint(row + (other.row - row) * fraction, column + (other.column - column) * fraction)

/**
 * Closed rings around the values at or above [limit] (marching squares), placed between points by linear
 * interpolation. Outside the grid counts as below the limit, so rings close along its edge.
 */
internal fun weatherMapContours(
    rows: Int,
    columns: Int,
    limit: Double,
    valueAt: (row: Int, column: Int) -> Double,
): List<ContourRing> = ContourTracer(rows, columns, limit, valueAt).rings()

/** Traces cells whose corners are grid points, including the ring of cells just outside the grid. */
private class ContourTracer(
    private val rows: Int,
    private val columns: Int,
    private val limit: Double,
    private val valueAt: (Int, Int) -> Double,
) {
    /** Where a line crossing one side of a cell goes next, by side; high values stay on its left. */
    private val next = LinkedHashMap<Side, Side>()

    /** The side between a grid point and the next one, along the row or along the column. */
    private data class Side(
        val row: Int,
        val column: Int,
        val alongRow: Boolean,
    )

    fun rings(): List<ContourRing> {
        for (row in -1 until rows) {
            for (column in -1 until columns) traceCell(row, column)
        }
        val rings = mutableListOf<ContourRing>()
        while (next.isNotEmpty()) {
            val start = next.keys.first()
            val points = mutableListOf<ContourPoint>()
            var side: Side? = start
            while (side != null) {
                points += crossing(side)
                side = next.remove(side)?.takeIf { it != start }
            }
            if (points.size >= MIN_RING_POINTS) rings += ContourRing(points)
        }
        return rings.filter { abs(it.signedArea) > MIN_RING_AREA }
    }

    private fun traceCell(
        row: Int,
        column: Int,
    ) {
        val southWest = isHigh(row, column)
        val southEast = isHigh(row, column + 1)
        val northEast = isHigh(row + 1, column + 1)
        val northWest = isHigh(row + 1, column)
        val south = Side(row, column, alongRow = true)
        val north = Side(row + 1, column, alongRow = true)
        val west = Side(row, column, alongRow = false)
        val east = Side(row, column + 1, alongRow = false)
        // Two opposite high corners join through the middle when the middle is high too.
        val saddle = southWest == northEast && southEast == northWest && southWest != southEast
        val joined = saddle && middle(row, column) >= limit
        val corners = listOf(southWest, southEast, northEast, northWest)
        val sides = listOf(south, east, north, west)
        // Walking the cell counter-clockwise, a line leaves where low turns high and enters where high turns low.
        val exits = corners.indices.filter { !corners[it] && corners[(it + 1) % corners.size] }
        exits.forEach { exit ->
            val enter =
                if (saddle && joined) {
                    // Around the low corner before the exit.
                    (exit + corners.size - 1) % corners.size
                } else {
                    // Around the run of high corners after the exit.
                    generateSequence((exit + 1) % corners.size) { (it + 1) % corners.size }
                        .first { corners[it] && !corners[(it + 1) % corners.size] }
                }
            next[sides[enter]] = sides[exit]
        }
    }

    private fun isHigh(
        row: Int,
        column: Int,
    ): Boolean = value(row, column) >= limit

    private fun value(
        row: Int,
        column: Int,
    ): Double = if (row in 0 until rows && column in 0 until columns) valueAt(row, column) else 0.0

    private fun middle(
        row: Int,
        column: Int,
    ): Double {
        val south = value(row, column) + value(row, column + 1)
        val north = value(row + 1, column) + value(row + 1, column + 1)
        return (south + north) / CORNERS
    }

    private fun crossing(side: Side): ContourPoint {
        val toRow = if (side.alongRow) side.row else side.row + 1
        val toColumn = if (side.alongRow) side.column + 1 else side.column
        val from = value(side.row, side.column)
        val to = value(toRow, toColumn)
        val fraction = if (from == to) 0.5 else ((limit - from) / (to - from)).coerceIn(0.0, 1.0)
        // The value outside the grid is not real, so a line there runs along the grid's edge.
        return ContourPoint(
            row = (side.row + (toRow - side.row) * fraction).coerceIn(0.0, (rows - 1).toDouble()),
            column = (side.column + (toColumn - side.column) * fraction).coerceIn(0.0, (columns - 1).toDouble()),
        )
    }

    private companion object {
        const val CORNERS = 4.0
        const val MIN_RING_POINTS = 3
        const val MIN_RING_AREA = 1e-6
    }
}

/** Groups [rings] into outlines with the holes inside them. A hole belongs to the smallest outline around it. */
internal fun weatherMapPolygons(rings: List<ContourRing>): List<ContourPolygon> {
    val (outlines, gaps) = rings.partition(ContourRing::isOutline)
    val holes =
        gaps.groupBy { gap ->
            outlines.filter { it.contains(gap.points.first()) }.minByOrNull(ContourRing::signedArea)
        }
    return outlines.map { ContourPolygon(it, holes[it].orEmpty()) }
}
