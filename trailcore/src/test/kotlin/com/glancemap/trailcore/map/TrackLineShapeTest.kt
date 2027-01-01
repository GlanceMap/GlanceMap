package com.glancemap.trailcore.map

import com.glancemap.trailcore.geo.GeoPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.sin

class TrackLineShapeTest {
    private val track = List(1_000) { index -> GeoPoint(45.0 + sin(index / 20.0) * 0.01, 6.0 + index * 0.0001) }
    private val world = TrackLineView(MAP_SIZE, 0.0, 0.0, TrackLineArea(0.0, 0.0, MAP_SIZE, MAP_SIZE))

    @Test
    fun aLineInViewIsDrawnInOnePiece() {
        val drawn = draw(shapeOf(track), world)

        assertEquals(track.size, drawn.size)
        assertEquals(1, drawn.count { it.starts })
    }

    @Test
    fun onlyTheStretchesInViewAreDrawn() {
        val pixels = draw(shapeOf(track), world)
        val middle = pixels[500]
        val view = viewAround(middle, halfSize = 40.0)

        val drawn = draw(shapeOf(track), view)

        assertTrue("${drawn.size} points", drawn.size < 200)
        // Nothing that shows is missing.
        val inView = pixels.filter { abs(it.x - middle.x) <= 40f && abs(it.y - middle.y) <= 40f }
        assertTrue(inView.isNotEmpty())
        assertTrue(drawn.map { it.x to it.y }.containsAll(inView.map { it.x to it.y }))
    }

    @Test
    fun aLineThatLeavesAndReturnsIsNotJoinedAcross() {
        val away = List(200) { index -> GeoPoint(45.0, 6.0 + index * 0.001) }
        val back = away.reversed().map { GeoPoint(it.latitude + 0.0001, it.longitude) }
        val pixels = draw(shapeOf(away + back), world)

        val drawn = draw(shapeOf(away + back), viewAround(pixels.first(), halfSize = 5.0))

        assertEquals(2, drawn.count { it.starts })
    }

    @Test
    fun aLineOutOfViewDrawsNothingEvenWhole() {
        val elsewhere = TrackLineView(MAP_SIZE, 0.0, 0.0, TrackLineArea(0.0, 0.0, 10.0, 10.0))

        assertFalse(shapeOf(track).trace(elsewhere, Recorder()))
        assertFalse(shapeOf(track).trace(elsewhere, Recorder(), wholeLine = true))
        assertFalse(shapeOf(track.take(1)).trace(world, Recorder()))
        assertFalse(TrackLineShape().trace(world, Recorder()))
    }

    @Test
    fun dashedLinesAreDrawnWholeOnceInView() {
        val view = viewAround(draw(shapeOf(track), world)[500], halfSize = 5.0)
        val recorder = Recorder()

        assertTrue(shapeOf(track).trace(view, recorder, wholeLine = true))

        assertEquals(track.size, recorder.points.size)
    }

    @Test
    fun zoomedOutLinesKeepTheirShapeWithFarFewerPoints() {
        val small = MAP_SIZE / 4_096
        val view = TrackLineView(small, 0.0, 0.0, TrackLineArea(0.0, 0.0, small, small))
        val drawn = draw(shapeOf(track), view)
        val exactX = DoubleArray(track.size)
        val exactY = DoubleArray(track.size)
        shapeOf(track).copyPixels(small, exactX, exactY)

        assertTrue("${drawn.size} points", drawn.size < 60)
        exactX.indices.forEach { index ->
            assertTrue(drawn.any { abs(it.x - exactX[index]) < 0.51 && abs(it.y - exactY[index]) < 0.51 })
        }
    }

    @Test
    fun replacingTheTailMatchesANewLine() {
        val shape = TrackLineShape()
        var previous = emptyList<GeoPoint>()
        // Each step corrects the last two points and adds one, as the recording filter does.
        for (count in 1..300) {
            val firstChanged = (count - 3).coerceAtLeast(0)
            val next =
                track.take(firstChanged) +
                    (firstChanged until count).map { GeoPoint(track[it].latitude + count * 1e-6, track[it].longitude) }
            val points = previous.take(firstChanged) + next.drop(firstChanged)
            shape.setPoints(points, firstChanged)
            previous = points

            assertEquals(draw(shapeOf(points), world), draw(shape, world))
        }
        shape.setPoints(previous.take(70), firstChanged = 70)
        assertEquals(draw(shapeOf(previous.take(70)), world), draw(shape, world))
    }

    private fun shapeOf(points: List<GeoPoint>) = TrackLineShape().apply { setPoints(points) }

    private fun draw(
        shape: TrackLineShape,
        view: TrackLineView,
    ): List<Drawn> = Recorder().also { shape.trace(view, it) }.points

    private fun viewAround(
        point: Drawn,
        halfSize: Double,
    ) = TrackLineView(
        MAP_SIZE,
        0.0,
        0.0,
        TrackLineArea(point.x - halfSize, point.y - halfSize, point.x + halfSize, point.y + halfSize),
    )

    private data class Drawn(
        val x: Float,
        val y: Float,
        val starts: Boolean,
    )

    private class Recorder : TrackLinePen {
        val points = mutableListOf<Drawn>()

        override fun moveTo(
            x: Float,
            y: Float,
        ) {
            points += Drawn(x, y, starts = true)
        }

        override fun lineTo(
            x: Float,
            y: Float,
        ) {
            points += Drawn(x, y, starts = false)
        }
    }

    private companion object {
        /** Zoom 14 with 256-pixel tiles. */
        const val MAP_SIZE = 256.0 * 16_384
    }
}
