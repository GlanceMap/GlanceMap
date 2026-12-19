package com.glancemap.glancemapcompanionapp.map.gestures

import android.graphics.PointF
import android.view.MotionEvent
import com.glancemap.glancemapcompanionapp.map.controls.PhoneMapFollowMode
import com.glancemap.glancemapcompanionapp.map.controls.PhoneMapMode
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView

/**
 * Follow mode always zooms and turns around the visible centre. While browsing, only a pinch does, so a
 * double tap still zooms on the tapped point (MapLibre uses a fixed focal point for double taps too).
 */
internal fun phoneMapUsesCenteredFocalPoint(
    mode: PhoneMapMode,
    centeredPinch: Boolean,
): Boolean = mode.follow == PhoneMapFollowMode.FOLLOW_LOCATION || centeredPinch

// Reads the same map padding that applyPhoneMapMarkerAnchor sets, so the focal point follows it.
@Suppress("DEPRECATION")
internal fun MapLibreMap.applyPhoneMapGestureSettings(
    mode: PhoneMapMode,
    centeredPinch: Boolean = false,
) {
    uiSettings.isRotateGesturesEnabled = mode.allowsManualRotation
    if (!mode.allowsManualRotation) gesturesManager.rotateGestureDetector.interrupt()
    val rotation = gesturesManager.rotateGestureDetector
    if (!rotation.isInProgress) rotation.angleThreshold = phoneMapRotationActivationDegrees(mode)
    // Like the offline map, a pinch stops when the fingers lift. The one-finger fling keeps its momentum.
    uiSettings.isScaleVelocityAnimationEnabled = false
    uiSettings.isRotateVelocityAnimationEnabled = false
    val insets = padding
    uiSettings.focalPoint =
        if (phoneMapUsesCenteredFocalPoint(mode, centeredPinch)) {
            PointF((width + insets[0] - insets[2]) / 2f, (height + insets[1] - insets[3]) / 2f)
        } else {
            null
        }
}

/**
 * Retains native scale/rotation while preventing two-finger translation, in follow mode and while
 * browsing: a pinch zooms around the visible centre, and its remaining finger does not pan.
 */
internal class PhoneOnlineCenteredGestures(
    private val view: MapView,
    private val map: () -> MapLibreMap?,
    private val mode: () -> PhoneMapMode,
) {
    private val touch = PhoneMapCenteredTouchSequence(locksWhileBrowsing = true)
    private var restoreMoveEnabled: Boolean? = null
    private var restoreFlingEnabled: Boolean? = null
    private var sequence = 0

    fun onTouch(event: MotionEvent) {
        val activeMap = map() ?: return
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            reset()
            sequence += 1
        }
        touch.onTouch(event.actionMasked, event.pointerCount, mode())
        activeMap.applyPhoneMapGestureSettings(mode(), centeredPinch = touch.isLocked)
        if (touch.isLocked && restoreMoveEnabled == null) {
            val move = activeMap.gesturesManager.moveGestureDetector
            restoreMoveEnabled = move.isEnabled
            move.isEnabled = false
            // MapLibre flings outside the move detector, so the finger left after a pinch could still fling.
            restoreFlingEnabled = activeMap.uiSettings.isFlingVelocityAnimationEnabled
            activeMap.uiSettings.isFlingVelocityAnimationEnabled = false
        }
        if (event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL) {
            val endingSequence = sequence
            // Keep translation and fling disabled until the SDK has processed the final UP/CANCEL.
            view.post { if (sequence == endingSequence) reset() }
        }
    }

    fun reset() {
        restoreMoveEnabled?.let { map()?.gesturesManager?.moveGestureDetector?.isEnabled = it }
        restoreMoveEnabled = null
        restoreFlingEnabled?.let { map()?.uiSettings?.isFlingVelocityAnimationEnabled = it }
        restoreFlingEnabled = null
        touch.reset()
    }
}
