package com.glancemap.glancemapcompanionapp.map.recording

import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.glancemap.glancemapcompanionapp.R
import kotlin.math.roundToInt

/**
 * A short list whose items move by dragging their grip; the others slide aside while one is held. With
 * [longPress] the grip must be held first, with a haptic tick, and the held item grows slightly, as the
 * online map order does. Screen readers get move up and move down actions on the grip instead.
 */
@Composable
internal fun PhoneReorderableColumn(
    count: Int,
    onMove: (from: Int, to: Int) -> Unit,
    spacing: Dp = 8.dp,
    longPress: Boolean = false,
    item: @Composable (index: Int, grip: Modifier) -> Unit,
) {
    val state = remember { PhoneReorderState() }
    val move by rememberUpdatedState(onMove)
    val moveUp = stringResource(R.string.phone_rec_dashboard_move_up)
    val moveDown = stringResource(R.string.phone_rec_dashboard_move_down)
    val spacingPx = with(LocalDensity.current) { spacing.roundToPx() }
    val haptics = LocalHapticFeedback.current
    val target = state.target(count)
    Column(verticalArrangement = Arrangement.spacedBy(spacing)) {
        repeat(count) { index ->
            val grip =
                Modifier
                    .pointerInput(index, count, longPress) {
                        detectReorderDrag(
                            longPress = longPress,
                            onStart = {
                                if (longPress) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                state.start(index)
                            },
                            onEnd = { state.finish(count)?.let { (from, to) -> move(from, to) } },
                            onCancel = { state.finish(count) },
                            onDrag = { state.offsetPx += it },
                        )
                    }.semantics {
                        customActions =
                            listOfNotNull(
                                CustomAccessibilityAction(moveUp) { move(index, index - 1).let { true } }
                                    .takeIf { index > 0 },
                                CustomAccessibilityAction(moveDown) { move(index, index + 1).let { true } }
                                    .takeIf { index < count - 1 },
                            )
                    }
            val held = index == state.dragged
            val shift = phoneReorderShift(index, state.dragged, target) * state.pitch()
            Box(
                Modifier
                    .zIndex(if (held) 1f else 0f)
                    .graphicsLayer {
                        translationY = if (held) state.offsetPx else shift
                        val scale = if (held && longPress) HELD_SCALE else 1f
                        scaleX = scale
                        scaleY = scale
                    }.onSizeChanged { state.pitches[index] = it.height + spacingPx },
            ) {
                item(index, grip)
            }
        }
    }
}

/** A drag on the grip, straight away or after a long press, reporting the vertical movement. */
private suspend fun PointerInputScope.detectReorderDrag(
    longPress: Boolean,
    onStart: () -> Unit,
    onEnd: () -> Unit,
    onCancel: () -> Unit,
    onDrag: (Float) -> Unit,
) {
    val drag = { change: PointerInputChange, amount: Offset ->
        change.consume()
        onDrag(amount.y)
    }
    if (longPress) {
        detectDragGesturesAfterLongPress({ onStart() }, onEnd, onCancel, drag)
    } else {
        detectDragGestures({ onStart() }, onEnd, onCancel, drag)
    }
}

private const val HELD_SCALE = 1.03f

/** The held item, how far it has moved, and each item's height plus spacing. */
private class PhoneReorderState {
    var dragged by mutableIntStateOf(-1)
    var offsetPx by mutableFloatStateOf(0f)
    val pitches = mutableStateMapOf<Int, Int>()

    fun pitch(): Float = pitches[dragged]?.toFloat() ?: 0f

    fun target(count: Int): Int = phoneReorderTarget(dragged, offsetPx, pitch(), count)

    fun start(index: Int) {
        dragged = index
        offsetPx = 0f
    }

    /** Ends the drag; returns the move to make, if the item landed somewhere else. */
    fun finish(count: Int): Pair<Int, Int>? {
        val from = dragged
        val to = target(count)
        dragged = -1
        offsetPx = 0f
        return (from to to).takeIf { from >= 0 && to != from }
    }
}

/** Where a held item would land: its start plus whole item pitches dragged, kept inside the list. */
internal fun phoneReorderTarget(
    from: Int,
    offsetPx: Float,
    pitchPx: Float,
    count: Int,
): Int =
    when {
        from !in 0 until count -> -1
        pitchPx <= 0f -> from
        else -> (from + (offsetPx / pitchPx).roundToInt()).coerceIn(0, count - 1)
    }

/** -1, 0 or 1 pitch: items between the held item and its target slide aside to make room. */
internal fun phoneReorderShift(
    index: Int,
    from: Int,
    target: Int,
): Float =
    when {
        from < 0 || index == from -> 0f
        index in (from + 1)..target -> -1f
        index in target until from -> 1f
        else -> 0f
    }
