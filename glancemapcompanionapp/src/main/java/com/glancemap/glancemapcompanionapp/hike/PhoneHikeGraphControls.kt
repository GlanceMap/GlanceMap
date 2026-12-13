package com.glancemap.glancemapcompanionapp.hike

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.positionChange
import com.glancemap.glancemapcompanionapp.routes.ProfileFitButton
import kotlinx.coroutines.launch

private const val FIT_MILLIS = 350

/** The graph's fit button, shown only away from the default view; a tap animates back to the whole walk. */
@Composable
internal fun PhoneHikeGraphFitButton(
    zoom: PhoneHikeGraphZoom,
    modifier: Modifier = Modifier,
) {
    if (!zoom.isZoomed) return
    val scope = rememberCoroutineScope()
    ProfileFitButton(modifier) { scope.launch { zoom.fitWalk() } }
}

/** Back to the default view, the whole walk filling the width, animated; the cursor does not move. */
internal suspend fun PhoneHikeGraphZoom.fitWalk() {
    val from = window
    val to = from.copy(startMeters = 0.0, lengthMeters = axis.totalMeters)
    animate(0f, 1f, animationSpec = tween(FIT_MILLIS)) { fraction, _ ->
        window =
            from.copy(
                startMeters = from.startMeters + (to.startMeters - from.startMeters) * fraction,
                lengthMeters = from.lengthMeters + (to.lengthMeters - from.lengthMeters) * fraction,
            )
    }
    window = to
}

/**
 * Like [horizontalDrag] on [pointer], but a second finger landing ends the slide: the pinch then zooms without also
 * moving the cursor.
 */
internal suspend fun AwaitPointerEventScope.followUntilPinch(
    pointer: PointerId,
    onDrag: (PointerInputChange) -> Unit,
) {
    while (true) {
        val event = awaitPointerEvent()
        val change = event.changes.firstOrNull { it.id == pointer }
        if (change == null || !change.pressed || event.changes.count { it.pressed } >= 2) return
        if (change.positionChange().x != 0f) onDrag(change)
    }
}
