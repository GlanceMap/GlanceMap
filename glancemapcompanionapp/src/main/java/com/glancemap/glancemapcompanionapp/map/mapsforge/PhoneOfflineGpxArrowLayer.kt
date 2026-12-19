package com.glancemap.glancemapcompanionapp.map.mapsforge

import com.glancemap.glancemapcompanionapp.map.gpx.PHONE_GPX_ARROW_MIN_STEP_DP
import com.glancemap.glancemapcompanionapp.map.gpx.PHONE_GPX_ARROW_OFFLINE_SPACING_DP
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneGpxArrowPainter
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneGpxArrowPlacement
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneGpxArrowStyle
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxOverlay
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxSettings
import com.glancemap.glancemapcompanionapp.map.gpx.compactPhoneGpxScreenRun
import com.glancemap.glancemapcompanionapp.map.gpx.forEachPhoneGpxArrow
import com.glancemap.glancemapcompanionapp.map.gpx.phoneGpxArrowAlpha
import com.glancemap.glancemapcompanionapp.map.gpx.phoneGpxArrowStyle
import com.glancemap.glancemapcompanionapp.map.gpx.phoneGpxDirectionArrowRuns
import com.glancemap.trailcore.geo.GeoPoint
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
     * Shows the arrows of [overlays] and keeps this layer just above the GPX [lines], or removes it
     * when no track has arrows.
     */
    fun sync(
        layers: Layers,
        overlays: List<PhoneMapGpxOverlay>,
        gpxSettings: PhoneMapGpxSettings,
        lines: Collection<List<Layer>>,
    ) {
        val previous = runs
        val next =
            overlays.flatMap { overlay ->
                val settings = overlay.settings ?: gpxSettings
                // Offline lines are drawn trackWidth pixels wide.
                val style = phoneGpxArrowStyle(settings.trackWidth / density)
                val alpha = phoneGpxArrowAlpha(settings.trackOpacityPercent)
                overlay.segments.phoneGpxDirectionArrowRuns(settings).map { points ->
                    previous.firstOrNull { run -> run.matches(points, style, alpha) }
                        ?: ArrowRun(points, style, alpha, placementFor(style))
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
            painter.begin(run.style, scale)
            forEachPhoneGpxArrow(run.xs, run.ys, run.count, run.placement) { x, y, unitX, unitY ->
                if (x in left..right && y in top..bottom) {
                    painter.add(
                        (x - topLeftPoint.x).toFloat(),
                        (y - topLeftPoint.y).toFloat(),
                        unitX.toFloat(),
                        unitY.toFloat(),
                    )
                }
            }
            painter.draw(androidCanvas, run.alpha)
        }
    }

    private fun placementFor(style: PhoneGpxArrowStyle): PhoneGpxArrowPlacement =
        PhoneGpxArrowPlacement(
            spacingPx = PHONE_GPX_ARROW_OFFLINE_SPACING_DP * density.toDouble(),
            endMarginPx = style.depthDp * density.toDouble(),
        )

    private fun topLineIndex(
        layers: Layers,
        lines: Collection<List<Layer>>,
    ): Int = lines.maxOfOrNull { run -> run.maxOfOrNull(layers::indexOf) ?: -1 } ?: -1

    /** One arrowed run: its coordinates copied when set, and their projection on the last drawn zoom level. */
    private class ArrowRun(
        val source: List<GeoPoint>,
        val style: PhoneGpxArrowStyle,
        val alpha: Int,
        val placement: PhoneGpxArrowPlacement,
    ) {
        private val sourceSize = source.size
        private val latitudes = DoubleArray(sourceSize) { index -> source[index].latitude }
        private val longitudes = DoubleArray(sourceSize) { index -> source[index].longitude }
        val xs = DoubleArray(sourceSize)
        val ys = DoubleArray(sourceSize)
        var count = 0
        var minX = 0.0
        var minY = 0.0
        var maxX = 0.0
        var maxY = 0.0
        private var projectedZoom: Byte = -1
        private var projectedTileSize = 0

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
            style: PhoneGpxArrowStyle,
            alpha: Int,
        ): Boolean = source === points && sourceSize == points.size && this.style == style && this.alpha == alpha

        fun project(
            zoomLevel: Byte,
            tileSize: Int,
            minStepPx: Double,
        ) {
            if (zoomLevel == projectedZoom && tileSize == projectedTileSize) return
            val mapSize = MercatorProjection.getMapSize(zoomLevel, tileSize)
            for (index in 0 until sourceSize) {
                xs[index] = MercatorProjection.longitudeToPixelX(longitudes[index], mapSize)
                ys[index] = MercatorProjection.latitudeToPixelY(latitudes[index], mapSize)
            }
            count = compactPhoneGpxScreenRun(xs, ys, sourceSize, minStepPx)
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

    private companion object {
        /** Arrows just outside the frame are still drawn, so none pops in at the edge while panning. */
        const val MARGIN_DP = 16f
    }
}
