package com.glancemap.glancemapcompanionapp.map

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import kotlin.math.roundToInt

/** Where a resize drag starts: a full panel drags down from the largest split size. */
private fun MapToolPanelState.dragStartFraction(fractionRange: ClosedFloatingPointRange<Float>): Float {
    val full = mode == MapToolPanelMode.EXPANDED
    return if (full) fractionRange.endInclusive else splitFraction.coerceIn(fractionRange)
}

/** What a grip drag reports to: panel actions, the slide below the smallest size, and opening a closed panel. */
internal class MapToolPanelResizeHandlers(
    val actions: MapToolScaffoldActions,
    val onCloseOverscroll: (overscrollPx: Float, animate: Boolean) -> Unit,
    val onOpen: (() -> Unit)?,
)

/**
 * One drag on a panel grip. A closed panel opens on the first upward move and grows from the toolbar
 * with the finger; any panel dragged below its smallest size slides down and closes on release past
 * [closeFraction], otherwise it springs back.
 */
private class MapToolPanelResizeGesture(
    private val axis: MapToolPanelResizeAxis,
    private val closeFraction: Float,
    private val isRtl: Boolean,
    private val handlers: () -> MapToolPanelResizeHandlers,
) {
    private var rawFraction = DEFAULT_MAP_TOOL_PANEL_FRACTION
    private var stateBeforeDrag: MapToolPanelState? = null
    private var didResize = false
    private var openOnMove = false

    fun start(state: MapToolPanelState) {
        stateBeforeDrag = state
        didResize = false
        openOnMove = state.mode == MapToolPanelMode.CLOSED && !axis.isWide && handlers().onOpen != null
        rawFraction = if (openOnMove) axis.closedStartFraction() else state.dragStartFraction(axis.fractionRange)
    }

    /** Returns whether the move crossed the close point, for a haptic tick. */
    fun move(amount: Offset): Boolean {
        val delta = if (axis.isWide) amount.x * (if (isRtl) -1 else 1) else amount.y
        // A closed panel only opens upwards.
        val ignored = delta == 0f || openOnMove && delta > 0f
        if (axis.axisSizePx <= 0 || ignored) return false
        val wasPastClose = rawFraction < closeFraction
        rawFraction -= delta / axis.axisSizePx
        val current = handlers()
        // Set the slide first, so a panel opening here never shows a frame at its smallest size.
        if (!axis.isWide) current.onCloseOverscroll(axis.closeOverscrollPx(rawFraction), false)
        if (openOnMove) {
            openOnMove = false
            current.onOpen?.invoke()
        }
        current.actions.onResize(rawFraction.coerceIn(axis.fractionRange))
        didResize = true
        return !axis.isWide && wasPastClose != rawFraction < closeFraction
    }

    /** Ends the drag; a release swallowed by the long-press guard arrives as a cancel and ends it too. */
    fun end() {
        val current = handlers()
        val before = stateBeforeDrag
        val pastClose = !axis.isWide && rawFraction < closeFraction
        if (didResize && before != null && pastClose) {
            // Closing must not keep the tiny size the drag passed through.
            current.actions.onDragClose?.invoke(before) ?: current.actions.onClose()
            current.onCloseOverscroll(0f, false)
        } else {
            if (didResize) current.actions.onResizeFinished()
            current.onCloseOverscroll(0f, true)
        }
        didResize = false
        openOnMove = false
    }
}

/**
 * Long-press and drag resizes the panel; on a closed panel it opens [handlers]' `onOpen` panel and pulls
 * it up from the toolbar.
 */
@Composable
internal fun mapToolPanelResizeModifier(
    state: MapToolPanelState,
    axis: MapToolPanelResizeAxis,
    handlers: MapToolPanelResizeHandlers,
): Modifier {
    val currentState by rememberUpdatedState(state)
    val currentHandlers by rememberUpdatedState(handlers)
    val haptics = LocalHapticFeedback.current
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    // Portrait only: pulling the docked handle this far below the smallest size closes the panel.
    val closeOverscrollPx = with(LocalDensity.current) { MAP_TOOL_PANEL_DRAG_CLOSE_OVERSCROLL.toPx() }
    return Modifier
        .consumeLongPressRelease()
        .pointerInput(axis, isRtl) {
            val closeFraction = axis.fractionRange.start - closeOverscrollPx / axis.axisSizePx.coerceAtLeast(1)
            val gesture = MapToolPanelResizeGesture(axis, closeFraction, isRtl) { currentHandlers }
            detectDragGesturesAfterLongPress(
                onDragStart = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    gesture.start(currentState)
                },
                onDragEnd = gesture::end,
                onDragCancel = gesture::end,
                onDrag = { change, amount ->
                    change.consume()
                    if (gesture.move(amount)) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                },
            )
        }.then(mapToolPanelResizeSemantics(state, axis.fractionRange, handlers.actions))
}

private val MAP_TOOL_PANEL_DRAG_CLOSE_OVERSCROLL = 24.dp

// Consume held releases before IconButton sees them, even when no drag event arrives.
private fun Modifier.consumeLongPressRelease(): Modifier =
    pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val timeout = viewConfiguration.longPressTimeoutMillis
            do {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val change = event.changes.firstOrNull { it.id == down.id }
                if (change != null && !change.pressed && change.uptimeMillis - down.uptimeMillis >= timeout) {
                    change.consume()
                }
            } while (event.changes.any { it.pressed })
        }
    }

@Composable
private fun mapToolPanelResizeSemantics(
    state: MapToolPanelState,
    fractionRange: ClosedFloatingPointRange<Float>,
    actions: MapToolScaffoldActions,
): Modifier {
    val increaseDescription = stringResource(R.string.map_tool_resize_increase)
    val decreaseDescription = stringResource(R.string.map_tool_resize_decrease)
    val sizeDescription =
        if (state.mode == MapToolPanelMode.EXPANDED) {
            stringResource(R.string.map_tool_size_full_screen)
        } else {
            stringResource(
                R.string.map_tool_size_percent,
                (state.splitFraction.coerceIn(fractionRange) * 100).roundToInt(),
            )
        }
    return Modifier.semantics {
        stateDescription = sizeDescription
        customActions =
            listOf(
                CustomAccessibilityAction(increaseDescription) {
                    if (state.mode == MapToolPanelMode.EXPANDED) return@CustomAccessibilityAction false
                    val fraction = state.splitFraction.coerceIn(fractionRange)
                    actions.onResize((fraction + 0.05f).coerceIn(fractionRange))
                    actions.onResizeFinished()
                    true
                },
                CustomAccessibilityAction(decreaseDescription) {
                    val fraction =
                        if (state.mode == MapToolPanelMode.EXPANDED) {
                            fractionRange.endInclusive
                        } else {
                            state.splitFraction.coerceIn(fractionRange)
                        }
                    actions.onResize((fraction - 0.05f).coerceIn(fractionRange))
                    actions.onResizeFinished()
                    true
                },
            )
    }
}
