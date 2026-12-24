package com.glancemap.glancemapcompanionapp.map.mapsforge

import com.glancemap.glancemapcompanionapp.map.gpx.PHONE_GPX_ARROW_MIN_STEP_DP
import com.glancemap.glancemapcompanionapp.map.gpx.PHONE_GPX_ARROW_OFFLINE_SPACING_DP
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneGpxArrowPainter
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneGpxArrowPlacement
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneGpxArrowStyle
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxOverlay
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxSettings
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapRouteSegment
import com.glancemap.glancemapcompanionapp.map.gpx.compactPhoneGpxScreenRun
import com.glancemap.glancemapcompanionapp.map.gpx.forEachPhoneGpxArrow
import com.glancemap.glancemapcompanionapp.map.gpx.phoneGpxArrowAlpha
import com.glancemap.glancemapcompanionapp.map.gpx.phoneGpxArrowStyle
import com.glancemap.glancemapcompanionapp.map.gpx.phoneGpxDirectionArrowRuns
import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.map.TrackLineShape
import org.mapsforge.core.graphics.Canvas
import org.mapsforge.core.model.BoundingBox
import org.mapsforge.core.model.Point
import org.mapsforge.core.model.Rotation
import org.mapsforge.core.util.MercatorProjection
import org.mapsforge.map.android.graphics.AndroidGraphicFactory
import org.mapsforge.map.layer.Layer
import org.mapsforge.map.layer.Layers
import org.mapsforge.map.model.MapViewPosition

/**
 * Offline GPX direction arrows, drawn in screen space above every GPX line. Each run is projected once
 * per rendered zoom level and reused while panning; runs off screen are skipped, and drawing allocates
 * nothing. Arrows keep a fixed on-screen size (counter-scaled like [PhoneOfflineScreenMarker]) and are
 * spaced on the rendered zoom level, so they stay still while pinching. They turn with a rotated map
 * because they are drawn into the map frame, like the lines.
 */
internal class PhoneOfflineGpxArrowLayer(
    private val density: Float,
    private val mapViewPosition: MapViewPosition,
) : Layer() {
    private val painter = PhoneGpxArrowPainter(density)

    /** Replaced whole on the main thread; projections inside runs are only touched by the drawing thread. */
    @Volatile private var runs: List<ArrowRun> = emptyList()

    /**
     * Shows the arrows of [overlays], which replace [previousOverlays], and keeps this layer just above
     * the GPX [lines], or removes it when no track has arrows.
     */
    fun sync(
        layers: Layers,
        overlays: List<PhoneMapGpxOverlay>,
        previousOverlays: List<PhoneMapGpxOverlay>,
        gpxSettings: PhoneMapGpxSettings,
        lines: Collection<List<Layer>>,
    ) {
        val previous = runs
        val next =
            overlays.flatMap { overlay ->
                val settings = overlay.settings ?: gpxSettings
                val look = arrowLook(settings)
                val firstChanged = overlay.firstChangedSince(previousOverlays.firstOrNull { it.id == overlay.id })
                overlay.segments.phoneGpxDirectionArrowRuns(settings).map { segment ->
                    previous.firstOrNull { run -> run.matches(segment.points, look) }
                        ?: ArrowRun(
                            source = segment.points,
                            recordingStart = segment.recordingStartIndex,
                            look = look,
                            continued = previous.firstOrNull { firstChanged > 0 && it.isStartOf(segment) },
                            firstChanged = firstChanged - (segment.recordingStartIndex ?: 0),
                        )
                }
            }
        if (next != previous) {
            runs = next
            requestRedraw()
        }
        if (next.isEmpty()) {
            if (layers.contains(this)) layers.remove(this)
            return
        }
        val current = layers.indexOf(this)
        if (current >= 0 && current > topLineIndex(layers, lines)) return
        if (current >= 0) layers.remove(this)
        layers.add(topLineIndex(layers, lines) + 1, this)
    }

    override fun draw(
        boundingBox: BoundingBox,
        zoomLevel: Byte,
        canvas: Canvas,
        topLeftPoint: Point,
        rotation: Rotation,
    ) {
        val drawnRuns = runs
        if (drawnRuns.isEmpty()) return
        val tileSize = displayModel.tileSize
        val scale = phoneOfflineMarkerBitmapScale(zoomLevel, mapViewPosition.scaleFactor)
        val margin = MARGIN_DP * density
        val left = topLeftPoint.x - margin
        val top = topLeftPoint.y - margin
        val right = topLeftPoint.x + canvas.width + margin
        val bottom = topLeftPoint.y + canvas.height + margin
        val androidCanvas = AndroidGraphicFactory.getCanvas(canvas)
        for (run in drawnRuns) {
            run.project(zoomLevel, tileSize, PHONE_GPX_ARROW_MIN_STEP_DP * density.toDouble())
            if (run.isOutside(left, top, right, bottom)) continue
            painter.begin(run.look.style, scale)
            forEachPhoneGpxArrow(run.xs, run.ys, run.count, run.look.placement) { x, y, unitX, unitY ->
                if (x in left..right && y in top..bottom) {
                    painter.add(
                        (x - topLeftPoint.x).toFloat(),
                        (y - topLeftPoint.y).toFloat(),
                        unitX.toFloat(),
                        unitY.toFloat(),
                    )
                }
            }
            painter.draw(androidCanvas, run.look.alpha)
        }
    }

    private fun arrowLook(settings: PhoneMapGpxSettings): ArrowLook {
        val style = phoneGpxArrowStyle(settings.trackWidth)
        return ArrowLook(
            style = style,
            alpha = phoneGpxArrowAlpha(settings.trackOpacityPercent),
            placement =
                PhoneGpxArrowPlacement(
                    spacingPx = PHONE_GPX_ARROW_OFFLINE_SPACING_DP * density.toDouble(),
                    endMarginPx = style.depthDp * density.toDouble(),
                ),
        )
    }

    private fun topLineIndex(
        layers: Layers,
        lines: Collection<List<Layer>>,
    ): Int = lines.maxOfOrNull { run -> run.maxOfOrNull(layers::indexOf) ?: -1 } ?: -1

    private data class ArrowLook(
        val style: PhoneGpxArrowStyle,
        val alpha: Int,
        val placement: PhoneGpxArrowPlacement,
    )

    /**
     * One arrowed run and its projection on the last drawn zoom level. While recording, every position makes a
     * new run that takes over the [continued] one, so only the points from [firstChanged] are read again.
     */
    private class ArrowRun(
        val source: List<GeoPoint>,
        val recordingStart: Int?,
        val look: ArrowLook,
        continued: ArrowRun?,
        firstChanged: Int,
    ) {
        private val shape: TrackLineShape = continued?.shape ?: TrackLineShape()

        /** Only the drawing thread uses it, and it never draws the older of two runs after the newer. */
        private val projection: Projection = continued?.projection ?: Projection()
        private var projectedZoom: Byte = -1
        private var projectedTileSize = 0
        private val sourceSize = source.size

        val xs: DoubleArray get() = projection.xs
        val ys: DoubleArray get() = projection.ys
        var count = 0
        private var minX = 0.0
        private var minY = 0.0
        private var maxX = 0.0
        private var maxY = 0.0

        init {
            shape.setPoints(source, if (continued == null) 0 else firstChanged)
        }

        fun isOutside(
            left: Double,
            top: Double,
            right: Double,
            bottom: Double,
        ): Boolean = maxX < left || minX > right || isOutsideVertically(top, bottom)

        private fun isOutsideVertically(
            top: Double,
            bottom: Double,
        ): Boolean = maxY < top || minY > bottom

        fun matches(
            points: List<GeoPoint>,
            look: ArrowLook,
        ): Boolean = source === points && sourceSize == points.size && this.look == look

        fun isStartOf(segment: PhoneMapRouteSegment): Boolean {
            val start = recordingStart ?: return false
            return start == segment.recordingStartIndex
        }

        fun project(
            zoomLevel: Byte,
            tileSize: Int,
            minStepPx: Double,
        ) {
            if (zoomLevel == projectedZoom && tileSize == projectedTileSize) return
            projection.makeRoomFor(sourceSize)
            val mapSize = MercatorProjection.getMapSize(zoomLevel, tileSize)
            val projected = minOf(shape.copyPixels(mapSize.toDouble(), xs, ys), sourceSize)
            count = compactPhoneGpxScreenRun(xs, ys, projected, minStepPx)
            minX = Double.MAX_VALUE
            minY = Double.MAX_VALUE
            maxX = -Double.MAX_VALUE
            maxY = -Double.MAX_VALUE
            for (index in 0 until count) {
                minX = minOf(minX, xs[index])
                minY = minOf(minY, ys[index])
                maxX = maxOf(maxX, xs[index])
                maxY = maxOf(maxY, ys[index])
            }
            projectedZoom = zoomLevel
            projectedTileSize = tileSize
        }
    }

    private class Projection {
        var xs = DoubleArray(0)
        var ys = DoubleArray(0)

        fun makeRoomFor(count: Int) {
            if (count <= xs.size) return
            val capacity = if (xs.isEmpty()) count else count + count / 2
            xs = DoubleArray(capacity)
            ys = DoubleArray(capacity)
        }
    }

    private companion object {
        /** Arrows just outside the frame are still drawn, so none pops in at the edge while panning. */
        const val MARGIN_DP = 16f
    }
}
