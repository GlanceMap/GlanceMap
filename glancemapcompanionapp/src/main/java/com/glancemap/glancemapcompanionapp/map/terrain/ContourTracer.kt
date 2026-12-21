package com.glancemap.glancemapcompanionapp.map.terrain

/**
 * Elevations on a regular grid, row 0 first. [Float.NaN] marks a void: no contour enters a cell that
 * touches one, so lines stop at voids instead of diving to a made-up value.
 */
internal class ContourGrid(
    val columns: Int,
    val rows: Int,
    val values: FloatArray,
) {
    init {
        require(columns >= 2 && rows >= 2 && values.size == columns * rows)
    }

    operator fun get(
        column: Int,
        row: Int,
    ): Float = values[row * columns + column]
}

/** One contour line in grid units (x = column, y = row), as x,y pairs. A closed line repeats no point. */
internal class ContourLine(
    val elevation: Int,
    val points: FloatArray,
    val closed: Boolean,
) {
    val pointCount: Int
        get() = points.size / 2
}

/**
 * Marching squares over [grid] for each of [levels]. A corner at or above a level counts as inside, saddles
 * are resolved by the cell's mean, and each crossing is placed by linear interpolation along its edge, so two
 * grids that share an edge row produce the same end points there. Segments are joined through the edge they
 * cross, never by comparing coordinates.
 */
internal fun traceContours(
    grid: ContourGrid,
    levels: List<Int>,
): List<ContourLine> {
    val tracer = ContourLevelTracer(grid)
    return levels.flatMap(tracer::trace)
}

private class ContourLevelTracer(
    private val grid: ContourGrid,
) {
    private val horizontalEdges = (grid.columns - 1) * grid.rows
    private val firstNeighbour = IntArray(horizontalEdges + grid.columns * (grid.rows - 1)) { NO_EDGE }
    private val secondNeighbour = IntArray(firstNeighbour.size) { NO_EDGE }
    private val touched = ArrayList<Int>()

    fun trace(level: Int): List<ContourLine> {
        val threshold = level.toFloat()
        for (row in 0 until grid.rows - 1) {
            for (column in 0 until grid.columns - 1) addCellSegments(column, row, threshold)
        }
        val lines = joinSegments(level, threshold)
        touched.forEach { edge ->
            firstNeighbour[edge] = NO_EDGE
            secondNeighbour[edge] = NO_EDGE
        }
        touched.clear()
        return lines
    }

    private fun addCellSegments(
        column: Int,
        row: Int,
        threshold: Float,
    ) {
        val topLeft = grid[column, row]
        val topRight = grid[column + 1, row]
        val bottomRight = grid[column + 1, row + 1]
        val bottomLeft = grid[column, row + 1]
        // NaN fails every comparison, so a void corner makes the cell look uncrossed and it is skipped.
        val low = minOf(minOf(topLeft, topRight), minOf(bottomRight, bottomLeft))
        val high = maxOf(maxOf(topLeft, topRight), maxOf(bottomRight, bottomLeft))
        if (!(low < threshold && high >= threshold)) return
        val case =
            (if (topLeft >= threshold) 8 else 0) or (if (topRight >= threshold) 4 else 0) or
                (if (bottomRight >= threshold) 2 else 0) or (if (bottomLeft >= threshold) 1 else 0)
        val top = column + row * (grid.columns - 1)
        val left = horizontalEdges + column + row * grid.columns
        val edges = intArrayOf(top, left + 1, top + grid.columns - 1, left)
        val centreInside = (topLeft + topRight + bottomRight + bottomLeft) / 4f >= threshold
        cellSegments(case, centreInside).forEach { (from, to) -> connect(edges[from], edges[to]) }
    }

    private fun connect(
        first: Int,
        second: Int,
    ) {
        link(first, second)
        link(second, first)
    }

    private fun link(
        edge: Int,
        neighbour: Int,
    ) {
        if (firstNeighbour[edge] == NO_EDGE) {
            firstNeighbour[edge] = neighbour
            touched.add(edge)
        } else {
            secondNeighbour[edge] = neighbour
        }
    }

    private fun joinSegments(
        level: Int,
        threshold: Float,
    ): List<ContourLine> {
        val visited = HashSet<Int>()
        val lines = ArrayList<ContourLine>()
        // Open lines start at an edge with one neighbour: the grid border or a void.
        touched
            .filter { secondNeighbour[it] == NO_EDGE }
            .forEach { start ->
                if (start !in visited) lines += walk(start, level, threshold, visited, closed = false)
            }
        touched.forEach { start ->
            if (start !in visited) lines += walk(start, level, threshold, visited, closed = true)
        }
        return lines
    }

    private fun walk(
        start: Int,
        level: Int,
        threshold: Float,
        visited: MutableSet<Int>,
        closed: Boolean,
    ): ContourLine {
        val points = ArrayList<Float>()
        var previous = NO_EDGE
        var current = start
        while (current != NO_EDGE && visited.add(current)) {
            crossing(current, threshold, points)
            val next = if (firstNeighbour[current] != previous) firstNeighbour[current] else secondNeighbour[current]
            previous = current
            current = next
        }
        return ContourLine(level, points.toFloatArray(), closed)
    }

    private fun crossing(
        edge: Int,
        threshold: Float,
        points: MutableList<Float>,
    ) {
        val horizontal = edge < horizontalEdges
        val index = if (horizontal) edge else edge - horizontalEdges
        val width = if (horizontal) grid.columns - 1 else grid.columns
        val column = index % width
        val row = index / width
        val start = grid[column, row]
        val end = if (horizontal) grid[column + 1, row] else grid[column, row + 1]
        val fraction = ((threshold - start) / (end - start)).coerceIn(0f, 1f)
        points += if (horizontal) column + fraction else column.toFloat()
        points += if (horizontal) row.toFloat() else row + fraction
    }
}

/** Edges are 0 top, 1 right, 2 bottom, 3 left; corner bits top-left 8, top-right 4, bottom-right 2, bottom-left 1. */
private fun cellSegments(
    case: Int,
    centreInside: Boolean,
): List<Pair<Int, Int>> =
    when (case) {
        1, 14 -> listOf(2 to 3)
        2, 13 -> listOf(1 to 2)
        3, 12 -> listOf(1 to 3)
        4, 11 -> listOf(0 to 1)
        6, 9 -> listOf(0 to 2)
        7, 8 -> listOf(0 to 3)
        // Saddles: the corners on one diagonal are inside; the mean decides whether the inside joins across.
        5 -> if (centreInside) listOf(0 to 3, 1 to 2) else listOf(0 to 1, 2 to 3)
        10 -> if (centreInside) listOf(0 to 1, 2 to 3) else listOf(0 to 3, 1 to 2)
        else -> emptyList()
    }

/**
 * One pass of Chaikin corner cutting: every point moves at most a quarter of a segment, so a line stays
 * within its own outline and keeps its shape. Open lines keep their end points, so tiles still meet.
 */
internal fun smoothContour(line: ContourLine): ContourLine {
    val count = line.pointCount
    if (count < 3) return line
    val source = line.points
    val output = ArrayList<Float>(count * 4)
    val segments = if (line.closed) count else count - 1
    if (!line.closed) {
        output += source[0]
        output += source[1]
    }
    for (segment in 0 until segments) {
        val from = segment * 2
        val to = ((segment + 1) % count) * 2
        val firstCut = segment > 0 || line.closed
        val lastCut = segment < segments - 1 || line.closed
        if (firstCut) addCut(source, from, to, CUT_NEAR, output)
        if (lastCut) addCut(source, from, to, CUT_FAR, output)
    }
    if (!line.closed) {
        output += source[source.size - 2]
        output += source[source.size - 1]
    }
    return ContourLine(line.elevation, output.toFloatArray(), line.closed)
}

private fun addCut(
    points: FloatArray,
    from: Int,
    to: Int,
    fraction: Float,
    output: MutableList<Float>,
) {
    output += points[from] + (points[to] - points[from]) * fraction
    output += points[from + 1] + (points[to + 1] - points[from + 1]) * fraction
}

private const val NO_EDGE = -1
private const val CUT_NEAR = 0.25f
private const val CUT_FAR = 0.75f
