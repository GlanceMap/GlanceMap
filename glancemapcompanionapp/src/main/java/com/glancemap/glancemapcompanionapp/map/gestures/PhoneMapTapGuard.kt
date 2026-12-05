package com.glancemap.glancemapcompanionapp.map.gestures

import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToDownIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot

/**
 * Remembers whether the latest map touch began in a guarded ring around an on-map button, so a
 * tap that just misses the button is not treated as a map tap. Drags are unaffected: the map
 * still receives every touch, only the resulting plain tap is ignored.
 */
internal class PhoneMapTapGuard(
    private val marginPx: Float,
) {
    private var guardedArea: Rect? = null
    private var observerOriginInRoot = Offset.Zero
    private var lastTouchGuarded = false

    /** Bounds of the protected button in root coordinates, or null while it is not shown. */
    fun updateGuardedBounds(boundsInRoot: Rect?) {
        guardedArea = boundsInRoot?.inflate(marginPx)
        if (guardedArea == null) lastTouchGuarded = false
    }

    fun updateObserverOrigin(originInRoot: Offset) {
        observerOriginInRoot = originInRoot
    }

    fun onTouchDown(localPosition: Offset) {
        lastTouchGuarded = guardedArea?.contains(observerOriginInRoot + localPosition) == true
    }

    fun isLastTouchGuarded(): Boolean = lastTouchGuarded
}

/** Watches where touches begin without consuming them, so the map below still gets them. */
internal fun Modifier.observePhoneMapTouchDowns(guard: PhoneMapTapGuard): Modifier =
    this
        .onGloballyPositioned { coordinates -> guard.updateObserverOrigin(coordinates.positionInRoot()) }
        .pointerInput(guard) {
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val down = event.changes.firstOrNull { change -> change.changedToDownIgnoreConsumed() }
                    if (down != null && event.changes.count { change -> change.pressed } == 1) {
                        guard.onTouchDown(down.position)
                    }
                }
            }
        }

/** Room around the 48 dp mode button where a missed tap is ignored rather than hitting the map. */
internal const val PHONE_MAP_MODE_BUTTON_TAP_GUARD_DP = 24f
