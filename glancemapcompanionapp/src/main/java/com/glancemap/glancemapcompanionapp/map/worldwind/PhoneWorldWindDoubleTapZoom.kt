package com.glancemap.glancemapcompanionapp.map.worldwind

import android.content.Context
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.ViewConfiguration
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import com.glancemap.glancemapcompanionapp.map.controls.PhoneMapMode
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import earth.worldwind.WorldWind
import earth.worldwind.geom.AltitudeMode
import earth.worldwind.geom.Angle.Companion.degrees
import earth.worldwind.geom.LookAt
import kotlin.math.hypot

private const val DOUBLE_TAP_ZOOM_MS = 250
private const val DOUBLE_TAP_ZOOM_LEVELS = 1.0
private const val MAXIMUM_ZOOM = 22.0

/** Tells a confirmed single tap from a double tap; a second tap that turns into a drag is neither. */
internal class PhoneWorldWindTapListener(
    context: Context,
    private val onTap: (Float, Float) -> Boolean,
    private val onDoubleTap: (Float, Float) -> Unit,
) : GestureDetector.SimpleOnGestureListener() {
    private val slopPx = ViewConfiguration.get(context).scaledTouchSlop
    private var secondTapX = 0f
    private var secondTapY = 0f

    override fun onSingleTapConfirmed(event: MotionEvent): Boolean = onTap(event.x, event.y)

    override fun onDoubleTap(event: MotionEvent): Boolean {
        secondTapX = event.x
        secondTapY = event.y
        return true
    }

    override fun onDoubleTapEvent(event: MotionEvent): Boolean {
        val moved = hypot(event.x - secondTapX, event.y - secondTapY)
        if (event.actionMasked == MotionEvent.ACTION_UP && moved <= slopPx) onDoubleTap(secondTapX, secondTapY)
        return true
    }
}

/** One double tap: where the view is and how far it should go. */
private class DoubleTapZoom(
    val startLatitude: Double,
    val startLongitude: Double,
    val startZoom: Double,
    val target: PhoneMapCoordinate?,
)

/**
 * A double tap zooms in one level on the tapped ground, as on the 2D maps. The view zooms on its centre instead
 * when the sky was tapped, while it follows the location, and during a flyover. A touch ends the animation.
 */
@Composable
internal fun PhoneWorldWindDoubleTapZoomEffect(
    window: PhoneWorldWindWindow?,
    viewportReady: Boolean,
    gestureActive: Boolean,
    mode: PhoneMapMode,
) {
    val keepsCentre by rememberUpdatedState(!mode.isDetachedFromLocation)
    var request by remember(window) { mutableStateOf<DoubleTapZoom?>(null) }
    DisposableEffect(window, viewportReady) {
        window?.onDoubleTap =
            window.takeIf { viewportReady }?.let { view ->
                { x, y ->
                    val centre = view.currentLookAt.position
                    val latitude = centre.latitude.inDegrees
                    val ground =
                        if (keepsCentre || view.flyover?.isMoving == true) null else view.phoneWorldWindGroundAt(x, y)
                    request =
                        DoubleTapZoom(
                            startLatitude = latitude,
                            startLongitude = centre.longitude.inDegrees,
                            startZoom = phoneWorldWindZoomForRange(latitude, view.currentLookAt.range),
                            target = ground,
                        )
                }
            }
        onDispose { window?.onDoubleTap = null }
    }
    LaunchedEffect(window, request, gestureActive) {
        val view = window ?: return@LaunchedEffect
        val zoom = request ?: return@LaunchedEffect
        if (gestureActive) return@LaunchedEffect
        animate(0f, 1f, animationSpec = tween(DOUBLE_TAP_ZOOM_MS)) { progress, _ ->
            view.applyCamera(zoom.lookAt(view.currentLookAt, progress.toDouble()))
            WorldWind.requestRedraw()
        }
        view.publishCamera()
        request = null
    }
}

/** Keeps [current]'s heading and tilt, which following the location may change meanwhile. */
private fun DoubleTapZoom.lookAt(
    current: LookAt,
    progress: Double,
): LookAt {
    val levels = DOUBLE_TAP_ZOOM_LEVELS * progress
    val result = LookAt(current)
    target?.let {
        val centre = phoneWorldWindZoomCentre(PhoneMapCoordinate(startLatitude, startLongitude), it, levels)
        result.position.latitude = centre.latitude.degrees
        result.position.longitude = centre.longitude.degrees
        result.altitudeMode = AltitudeMode.CLAMP_TO_GROUND
    }
    val zoom = (startZoom + levels).coerceAtMost(MAXIMUM_ZOOM.coerceAtLeast(startZoom))
    result.range = phoneWorldWindRangeMeters(result.position.latitude.inDegrees, zoom)
    return result
}

/**
 * The view centre that keeps [tapped] under the finger after zooming in by [levels] from [start]: each level
 * halves the distance between them. Takes the short way across the 180° meridian.
 */
internal fun phoneWorldWindZoomCentre(
    start: PhoneMapCoordinate,
    tapped: PhoneMapCoordinate,
    levels: Double,
): PhoneMapCoordinate {
    val share = 1.0 - Math.pow(0.5, levels)
    val eastward = Math.IEEEremainder(tapped.longitude - start.longitude, 360.0)
    return PhoneMapCoordinate(
        latitude = start.latitude + (tapped.latitude - start.latitude) * share,
        longitude = Math.IEEEremainder(start.longitude + eastward * share, 360.0),
    )
}
