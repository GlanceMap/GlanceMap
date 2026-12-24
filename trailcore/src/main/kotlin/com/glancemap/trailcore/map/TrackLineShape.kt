package com.glancemap.trailcore.map

import com.glancemap.trailcore.geo.GeoPoint
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** Receives a line in canvas pixels. */
interface TrackLinePen {
    fun moveTo(
        x: Float,
        y: Float,
    )

    fun lineTo(
        x: Float,
        y: Float,
    )
}

/**
 * What a drawing shows, in pixels of a world [mapSize] pixels wide: the canvas starts at [originX] and [originY],
 * and nothing outside [area] is visible.
 */
class TrackLineView(
    val mapSize: Double,
    val originX: Double,
    val originY: Double,
    val area: TrackLineArea,
)

class TrackLineArea(
    val left: Double,
    val top: Double,
    val right: Double,
    val bottom: Double,
)

/**
 * A track line prepared for drawing. Its Mercator positions are calculated once, in blocks that know their
 * bounds, so drawing a long track only visits the stretches in view. A live recording replaces just its tail.
 */
class TrackLineShape {
    private var xs = DoubleArray(0) // From 0 in the west to 1 in the east.
    private var ys = DoubleArray(0) // From 0 in the north to 1 in the south.
    private var bounds = DoubleArray(0) // West, north, east and south of each block.
    private var size = 0

    /** Shows [points]. Those before [firstChanged] are the ones already here and are not read again. */
    @Synchronized
    fun setPoints(
        points: List<GeoPoint>,
        firstChanged: Int = 0,
    ) {
        val kept = firstChanged.coerceIn(0, min(size, points.size))
        if (points.size > xs.size) {
            val capacity = if (kept == 0) points.size else points.size + points.size / 2
            xs = xs.copyOf(capacity)
            ys = ys.copyOf(capacity)
        }
        for (index in kept until points.size) {
            val point = points[index]
            xs[index] = (point.longitude + 180.0) / 360.0
            ys[index] = mercatorY(point.latitude)
        }
        size = points.size
        updateBounds(firstBlock = max(kept - 1, 0) / BLOCK_STEPS)
    }

    /**
     * Sends the stretches inside [view] to [pen] and returns whether there were any. A [wholeLine] is sent
     * complete once any of it is in view, for dashes, which would jump if the line started somewhere else.
     */
    @Synchronized
    fun trace(
        view: TrackLineView,
        pen: TrackLinePen,
        wholeLine: Boolean = false,
    ): Boolean {
        val blocks = 0 until blockCount()
        if (wholeLine && blocks.none { isInView(it, view) }) return false
        var drawn = false
        var previousDrawn = false
        for (block in blocks) {
            val visible = wholeLine || isInView(block, view)
            if (visible) traceBlock(block, view, pen, startsHere = !previousDrawn)
            previousDrawn = visible
            drawn = drawn || visible
        }
        return drawn
    }

    /**
     * Copies the line into [toX] and [toY], in pixels of a world [mapSize] pixels wide, as far as they have room.
     * Returns how many points that was.
     */
    @Synchronized
    fun copyPixels(
        mapSize: Double,
        toX: DoubleArray,
        toY: DoubleArray,
    ): Int {
        val count = min(size, min(toX.size, toY.size))
        for (index in 0 until count) {
            toX[index] = xs[index] * mapSize
            toY[index] = ys[index] * mapSize
        }
        return count
    }

    private fun blockCount(): Int = if (size < 2) 0 else (size - 2) / BLOCK_STEPS + 1

    private fun traceBlock(
        block: Int,
        view: TrackLineView,
        pen: TrackLinePen,
        startsHere: Boolean,
    ) {
        val first = block * BLOCK_STEPS
        val last = min(first + BLOCK_STEPS, size - 1)
        var sentX = xs[first] * view.mapSize
        var sentY = ys[first] * view.mapSize
        if (startsHere) pen.moveTo((sentX - view.originX).toFloat(), (sentY - view.originY).toFloat())
        for (index in first + 1..last) {
            val x = xs[index] * view.mapSize
            val y = ys[index] * view.mapSize
            // Zoomed out, many points share a pixel. Block ends always count, so panning changes nothing.
            if (index == last || abs(x - sentX) >= MIN_STEP_PX || abs(y - sentY) >= MIN_STEP_PX) {
                pen.lineTo((x - view.originX).toFloat(), (y - view.originY).toFloat())
                sentX = x
                sentY = y
            }
        }
    }

    private fun isInView(
        block: Int,
        view: TrackLineView,
    ): Boolean {
        val at = block * BOUNDS_SIZE
        val area = view.area
        val overlapsX = bounds[at] * view.mapSize <= area.right && bounds[at + 2] * view.mapSize >= area.left
        val overlapsY = bounds[at + 1] * view.mapSize <= area.bottom && bounds[at + 3] * view.mapSize >= area.top
        return overlapsX && overlapsY
    }

    private fun updateBounds(firstBlock: Int) {
        val blocks = blockCount()
        if (bounds.size < blocks * BOUNDS_SIZE) bounds = bounds.copyOf(blocks * BOUNDS_SIZE * 2)
        for (block in firstBlock until blocks) {
            val first = block * BLOCK_STEPS
            var west = xs[first]
            var north = ys[first]
            var east = west
            var south = north
            for (index in first + 1..min(first + BLOCK_STEPS, size - 1)) {
                west = min(west, xs[index])
                north = min(north, ys[index])
                east = max(east, xs[index])
                south = max(south, ys[index])
            }
            val at = block * BOUNDS_SIZE
            bounds[at] = west
            bounds[at + 1] = north
            bounds[at + 2] = east
            bounds[at + 3] = south
        }
    }

    private companion object {
        const val BLOCK_STEPS = 64
        const val BOUNDS_SIZE = 4
        const val MIN_STEP_PX = 0.5

        fun mercatorY(latitude: Double): Double {
            val sine = sin(latitude * (PI / 180.0))
            return (0.5 - ln((1.0 + sine) / (1.0 - sine)) / (4.0 * PI)).coerceIn(0.0, 1.0)
        }
    }
}
