package com.glancemap.glancemapcompanionapp.map.magnifier

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapMeasureInput
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapSettings

/**
 * The Magnifier shortcut: while it is on, holding a finger still on the map opens a round, enlarged picture of the
 * map above the finger. It follows the finger and closes when the finger is lifted.
 */
@Stable
internal class PhoneMapMagnifierState(
    private val isArmed: () -> Boolean,
) {
    /** A long press opens the magnifier now, so the map must not act on it as well. */
    val armed: Boolean get() = isArmed()

    /** Where the finger is on the map while the magnifier is open. */
    var finger by mutableStateOf<Offset?>(null)
}

/** [longPressTaken] is true while a long press picks a point the hiker was asked for; that keeps working. */
@Composable
internal fun rememberMapMagnifier(
    settings: PhoneMapSettings,
    measure: PhoneMapMeasureInput?,
    longPressTaken: () -> Boolean = { false },
): PhoneMapMagnifierState {
    val on by rememberUpdatedState(settings.magnifierEnabled)
    val taken by rememberUpdatedState(longPressTaken)
    return remember(measure) {
        PhoneMapMagnifierState { on && measure?.draggedEndpoint == null && !taken() }
    }
}

/**
 * Goes on the box that holds only the map renderers, so buttons and cards over the map keep their own presses. It
 * sees each touch before the map does; from the moment the magnifier opens the map's own gesture is cancelled.
 */
@Composable
internal fun Modifier.phoneMapMagnifierGesture(state: PhoneMapMagnifierState): Modifier {
    val haptics by rememberUpdatedState(LocalHapticFeedback.current)
    return pointerInput(state) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            if (!state.armed || !isHeldStill(down) || !state.armed) return@awaitEachGesture
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            try {
                state.finger = down.position
                follow(down.id) { state.finger = it }
            } finally {
                state.finger = null
            }
        }
    }
}

/** False as soon as the finger moves away, is lifted or is joined by another one. */
private suspend fun AwaitPointerEventScope.isHeldStill(down: PointerInputChange): Boolean {
    val ended =
        withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
            var still = true
            while (still) {
                val finger = awaitPointerEvent(PointerEventPass.Initial).changes.singleOrNull()
                still = finger != null && finger.pressed && isNear(finger.position, down.position)
            }
        }
    return ended == null
}

private fun AwaitPointerEventScope.isNear(
    position: Offset,
    start: Offset,
): Boolean = (position - start).getDistance() <= viewConfiguration.touchSlop

private suspend fun AwaitPointerEventScope.follow(
    finger: PointerId,
    onMoved: (Offset) -> Unit,
) {
    var pressed = true
    while (pressed) {
        val changes = awaitPointerEvent(PointerEventPass.Initial).changes
        changes.forEach { it.consume() }
        val change = changes.firstOrNull { it.id == finger }
        pressed = change?.pressed == true
        if (change != null && pressed) onMoved(change.position)
    }
}
