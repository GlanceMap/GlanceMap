package com.glancemap.glancemapwearos.presentation.features.maps

import com.glancemap.glancemapwearos.presentation.features.recording.recordingTraceRenderState
import com.glancemap.trailcore.geo.GeoPoint
import org.junit.Assert.assertEquals
import org.junit.Test
import org.mapsforge.core.graphics.Canvas
import org.mapsforge.core.graphics.FillRule
import org.mapsforge.core.graphics.GraphicFactory
import org.mapsforge.core.graphics.Paint
import org.mapsforge.core.graphics.Path
import org.mapsforge.core.model.BoundingBox
import org.mapsforge.core.model.LatLong
import org.mapsforge.core.model.Point
import org.mapsforge.core.model.Rotation
import org.mapsforge.map.layer.overlay.Polyline
import org.mapsforge.map.model.DisplayModel
import java.lang.reflect.Proxy

class TrackLineLayerTest {
    @Test
    fun drawingMatchesMapsforgePolylines() {
        val drawing = RecordingDrawing()
        val segments =
            listOf(
                listOf(GeoPoint(45.0, 6.0), GeoPoint(45.0001, 6.0003), GeoPoint(45.0002, 6.0)),
                listOf(GeoPoint(45.001, 6.002), GeoPoint(45.002, 6.001)),
            )
        val display = drawing.display
        val bounds = BoundingBox(44.0, 5.0, 46.0, 7.0)
        val topLeft = Point(1_000.5, 2_000.75)
        val rotation = Rotation(45f, 100f, 100f)
        listOf(false, true).forEach { following ->
            val renderState = recordingTraceRenderState(segments, following)
            listOf(12, 16, 18).forEach { zoom ->
                drawing.paths.clear()
                drawing.drawPolylines(renderState.segments, zoom.toByte(), bounds, topLeft, rotation)
                val reference = drawing.paths.toList()
                drawing.paths.clear()
                TrackLineLayer(drawing.paint, drawing.factory).apply {
                    displayModel = display
                    setSegments(renderState.segments)
                    draw(bounds, zoom.toByte(), drawing.canvas, topLeft, rotation)
                }
                assertEquals(reference, drawing.paths)
            }
        }
    }

    @Test
    fun replacingTheTailAcrossSegmentsDrawsTheSameAsANewLayer() {
        val drawing = RecordingDrawing()
        val points = List(400) { index -> GeoPoint(45.0 + index * 0.0001, 6.0 + (index % 7) * 0.0002) }
        val live = TrackLineLayer(drawing.paint, drawing.factory).apply { displayModel = drawing.display }
        for (count in 2..400 step 3) {
            val corrected = points.take(count - 1) + GeoPoint(46.0, 6.0 + count * 0.0001)
            val segments = corrected.chunked(150)
            // The point corrected last time and everything after it are new.
            live.setSegments(segments, unchangedPoints = (count - 4).coerceAtLeast(0))
            val rebuilt = TrackLineLayer(drawing.paint, drawing.factory).apply { displayModel = drawing.display }
            rebuilt.setSegments(segments)

            assertEquals(drawing.pathsOf(rebuilt), drawing.pathsOf(live))
        }
    }

    @Test
    fun aTrackOutOfViewIsNotDrawn() {
        val drawing = RecordingDrawing()
        val layer = TrackLineLayer(drawing.paint, drawing.factory).apply { displayModel = drawing.display }
        layer.setSegments(listOf(listOf(GeoPoint(48.0, 9.0), GeoPoint(48.1, 9.1))))

        assertEquals(emptyList<Any>(), drawing.pathsOf(layer))
    }

    private class RecordingDrawing {
        val display = DisplayModel().apply { setFixedTileSize(256) }
        val paths = mutableListOf<List<Triple<String, Float, Float>>>()
        val paint: Paint = proxy { name, _ -> if (name == "getStrokeWidth") 5f else null }
        val factory: GraphicFactory = proxy { name, _ -> if (name == "createPath") RecordingPath() else null }
        val canvas: Canvas =
            proxy { name, arguments ->
                if (name == "drawPath") paths += (arguments?.first() as RecordingPath).commands.toList()
                null
            }

        fun pathsOf(layer: TrackLineLayer): List<List<Triple<String, Float, Float>>> {
            paths.clear()
            layer.draw(BoundingBox(44.0, 5.0, 47.0, 7.0), 15, canvas, Point(1_000.5, 2_000.75), Rotation.NULL_ROTATION)
            return paths.toList()
        }

        fun drawPolylines(
            segments: List<List<GeoPoint>>,
            zoom: Byte,
            bounds: BoundingBox,
            topLeft: Point,
            rotation: Rotation,
        ) {
            segments.filter { it.size >= 2 }.forEach { points ->
                Polyline(paint, factory).apply {
                    displayModel = display
                    setPoints(points.map { LatLong(it.latitude, it.longitude) })
                    draw(bounds, zoom, canvas, topLeft, rotation)
                }
            }
        }
    }

    private class RecordingPath : Path {
        val commands = mutableListOf<Triple<String, Float, Float>>()

        override fun clear() = commands.clear()

        override fun close() = Unit

        override fun isEmpty(): Boolean = commands.isEmpty()

        override fun lineTo(
            x: Float,
            y: Float,
        ) {
            commands += Triple("line", x, y)
        }

        override fun moveTo(
            x: Float,
            y: Float,
        ) {
            commands += Triple("move", x, y)
        }

        override fun quadTo(
            x1: Float,
            y1: Float,
            x2: Float,
            y2: Float,
        ) = Unit

        override fun setFillRule(fillRule: FillRule) = Unit
    }

    companion object {
        private inline fun <reified T : Any> proxy(crossinline call: (String, Array<out Any?>?) -> Any?): T =
            requireNotNull(
                T::class.java.cast(
                    Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, method, arguments ->
                        call(method.name, arguments)
                    },
                ),
            )
    }
}
