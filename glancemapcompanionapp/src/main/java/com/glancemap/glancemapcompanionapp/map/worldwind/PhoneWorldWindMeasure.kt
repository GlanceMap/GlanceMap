package com.glancemap.glancemapcompanionapp.map.worldwind

import android.content.Context
import android.view.MotionEvent
import com.glancemap.glancemapcompanionapp.map.gestures.PhoneTwoFingerTapDetector
import com.glancemap.glancemapcompanionapp.map.measure.PHONE_MAP_MEASUREMENT_CASING_WIDTH
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapDistanceMeasurement
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapMeasureInput
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapScreenPoint
import com.glancemap.glancemapcompanionapp.map.measure.createPhoneMapMeasurementMarkerBitmap
import com.glancemap.glancemapcompanionapp.map.measure.phoneMapMeasurementHandleIndex
import com.glancemap.glancemapcompanionapp.map.measure.phoneMapMeasurementPalette
import earth.worldwind.WorldWindow
import earth.worldwind.geom.AltitudeMode
import earth.worldwind.geom.Angle.Companion.degrees
import earth.worldwind.geom.Position
import earth.worldwind.geom.Vec2
import earth.worldwind.layer.RenderableLayer
import earth.worldwind.render.Color
import earth.worldwind.render.image.ImageSource
import earth.worldwind.shape.Path
import earth.worldwind.shape.Placemark
import earth.worldwind.shape.PlacemarkAttributes
import earth.worldwind.shape.ShapeAttributes

/** The ground drawn at a screen point, so a ridge in front hides what is behind it; null on the sky. */
internal fun WorldWindow.phoneWorldWindGroundAt(
    x: Float,
    y: Float,
): PhoneMapCoordinate? {
    val ground = Position()
    return if (engine.pickTerrainPosition(x.toDouble(), y.toDouble(), ground)) {
        PhoneMapCoordinate(ground.latitude.inDegrees, ground.longitude.inDegrees)
    } else {
        null
    }
}

/**
 * Measuring in 3D, with the gestures of the 2D maps: two fingers held still place A and B on the ground below them,
 * and one finger drags either point. Fingers that move straight away tilt, zoom or turn the view as usual.
 */
internal class PhoneWorldWindMeasure(
    context: Context,
    private val window: WorldWindow,
    private val input: PhoneMapMeasureInput,
    cancelMapGesture: () -> Unit,
) {
    private val detector =
        PhoneTwoFingerTapDetector(
            context = context,
            onTwoFingerTap = ::place,
            onTwoFingerMove = ::place,
            measurementHandleAt = ::handleAt,
            onMeasurementPointMove = { index, x, y ->
                window.phoneWorldWindGroundAt(x, y)?.let { input.movePoint(index, it) }
            },
            onMeasurementGestureStart = cancelMapGesture,
            onMeasurementPointDragStart = input::onDragChanged,
            onMeasurementPointDragEnd = { input.onDragChanged(null) },
            isMeasurementEnabled = { input.enabled },
        )

    /** True while measuring owns the gesture; the map must not see it then. */
    fun onTouchEvent(event: MotionEvent): Boolean = detector.onTouchEvent(event)

    /** The view has started to tilt, zoom or turn, so these two fingers do not measure. */
    fun onMapGesture() = detector.cancelPendingMeasurement()

    fun reset() = detector.reset()

    /** Places nothing unless both fingers are on the ground. */
    private fun place(
        firstX: Float,
        firstY: Float,
        secondX: Float,
        secondY: Float,
    ) {
        val first = window.phoneWorldWindGroundAt(firstX, firstY) ?: return
        val second = window.phoneWorldWindGroundAt(secondX, secondY) ?: return
        input.place(first, second)
    }

    private fun handleAt(
        x: Float,
        y: Float,
    ): Int? =
        input.measurement?.let { measurement ->
            phoneMapMeasurementHandleIndex(
                first = screenPoint(measurement.first),
                second = screenPoint(measurement.second),
                x = x,
                y = y,
                maxDistancePx = HANDLE_REACH_DP * window.resources.displayMetrics.density,
            )
        }

    private fun screenPoint(point: PhoneMapCoordinate): PhoneMapScreenPoint? {
        val latitude = point.latitude.degrees
        val longitude = point.longitude.degrees
        val screen = Vec2()
        val altitude = window.engine.globe.getElevation(latitude, longitude)
        return if (window.engine.geographicToScreenPoint(latitude, longitude, altitude, screen)) {
            PhoneMapScreenPoint(screen.x.toFloat(), screen.y.toFloat())
        } else {
            null
        }
    }
}

/** A and B as on the 2D maps, and the line between them laid over the relief. */
internal class PhoneWorldWindMeasureLayer(
    context: Context,
) {
    val layer = RenderableLayer("Measure")
    private val palette = context.resources.phoneMapMeasurementPalette()
    private val density = context.resources.displayMetrics.density
    private val markers = mutableMapOf<Pair<String, Boolean>, PlacemarkAttributes>()
    private val line =
        ShapeAttributes().apply {
            outlineColor = Color().set(palette.accent)
            outlineWidth = PHONE_MAP_MEASUREMENT_CASING_WIDTH * density
            isDrawInterior = false
        }

    /** The same line seen through the relief, faint, so a part behind a ridge still shows where it goes. */
    private val hiddenLine =
        ShapeAttributes().apply {
            outlineColor = Color().set(palette.accent).apply { alpha = HIDDEN_LINE_ALPHA }
            outlineWidth = PHONE_MAP_MEASUREMENT_CASING_WIDTH * density * HIDDEN_LINE_WIDTH_SCALE
            isDrawInterior = false
            isDepthTest = false
        }

    fun update(
        measurement: PhoneMapDistanceMeasurement?,
        draggedEndpoint: Int?,
    ) {
        layer.clearRenderables()
        if (measurement == null) return
        val ends = listOf(measurement.first, measurement.second)
        // The faint line goes first, so the visible parts of the solid one cover it.
        listOf(hiddenLine, line).forEach { attributes ->
            layer.addRenderable(
                Path(
                    ends.map { Position.fromDegrees(it.latitude, it.longitude, LINE_HEIGHT_METERS) },
                    attributes,
                ).apply {
                    altitudeMode = AltitudeMode.RELATIVE_TO_GROUND
                    isFollowTerrain = true
                },
            )
        }
        ends.forEachIndexed { index, point ->
            val marker = marker(if (index == 0) "A" else "B", dragged = draggedEndpoint == index)
            layer.addRenderable(
                Placemark(Position.fromDegrees(point.latitude, point.longitude, 0.0), marker).apply {
                    altitudeMode = AltitudeMode.CLAMP_TO_GROUND
                },
            )
        }
    }

    /** Drawn in front of the relief, so a point behind a ridge can still be found and dragged. */
    private fun marker(
        label: String,
        dragged: Boolean,
    ): PlacemarkAttributes =
        markers.getOrPut(label to dragged) {
            val bitmap = createPhoneMapMeasurementMarkerBitmap(label, palette, dragged, density)
            PlacemarkAttributes.createWithImage(ImageSource.fromBitmap(bitmap)).apply { isDepthTest = false }
        }
}

private const val HANDLE_REACH_DP = 36f
private const val LINE_HEIGHT_METERS = 3.0
private const val HIDDEN_LINE_ALPHA = 0.45f
private const val HIDDEN_LINE_WIDTH_SCALE = 0.6f
