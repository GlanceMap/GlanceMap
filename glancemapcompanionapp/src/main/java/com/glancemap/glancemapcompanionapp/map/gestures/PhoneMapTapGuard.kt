package com.glancemap.glancemapcompanionapp.map.gestures

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToDownIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot

/** The on-map buttons whose surroundings the guard protects. */
internal enum class PhoneMapGuardedControl {
    MENU,
    NORTH,
    ZOOM,
    MODE,
    FULLSCREEN_EXIT,
}

/**
 * Remembers whether the latest map touch began in a guarded ring around a shown on-map button, so
 * a tap that just misses a button is not treated as a map tap (no place card, no selection change).
 * Drags are unaffected: the map still receives every touch, only the resulting plain tap is ignored.
 */
internal class PhoneMapTapGuard(
    private val marginPx: Float,
) {
    private val guardedAreas = mutableMapOf<PhoneMapGuardedControl, Rect>()
    private var observerOriginInRoot = Offset.Zero
    private var lastTouchGuarded = false

    /** Bounds of [control] in root coordinates, or null while it is not shown. */
    fun updateGuardedBounds(
        control: PhoneMapGuardedControl,
        boundsInRoot: Rect?,
    ) {
        if (boundsInRoot == null) {
            guardedAreas.remove(control)
            lastTouchGuarded = false
        } else {
            guardedAreas[control] = boundsInRoot.inflate(marginPx)
        }
    }

    fun updateObserverOrigin(originInRoot: Offset) {
        observerOriginInRoot = originInRoot
    }

    fun onTouchDown(localPosition: Offset) {
        val root = observerOriginInRoot + localPosition
        lastTouchGuarded = guardedAreas.values.any { area -> area.contains(root) }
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

/**
 * Reports where [control] is drawn while it is shown, and withdraws it when it leaves the screen,
 * so the guard only protects buttons the user can see.
 */
@Composable
internal fun phoneMapGuardedBounds(
    control: PhoneMapGuardedControl,
    onBounds: (PhoneMapGuardedControl, Rect?) -> Unit,
): Modifier {
    DisposableEffect(control) { onDispose { onBounds(control, null) } }
    return Modifier.onGloballyPositioned { coordinates -> onBounds(control, coordinates.boundsInRoot()) }
}

/** Room around each on-map button where a missed tap is ignored rather than hitting the map. */
internal const val PHONE_MAP_BUTTON_TAP_GUARD_DP = 24f
