package com.glancemap.glancemapcompanionapp.layout

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.ScrollableDefaults
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.gestures.stopScroll
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollDispatcher
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.scrollBy
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Velocity
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Scrolls the content of a bottom sheet while the sheet stays at half height; use it in place of
 * `verticalScroll`, after `clipSheetContentAboveNavigationBar`.
 *
 * Material's sheet takes every upward drag of scrolling content for itself until it is fully open. Here the
 * content is dragged directly at half height, so only the sheet's handle opens it fully. A downward drag at the
 * top of the content still moves the sheet, so the sheet can be closed from its content as before. The part of
 * the content that a half-open sheet keeps below the screen is added to the scroll range, so the last row can
 * be reached. A fully open sheet scrolls as usual.
 */
@Composable
@OptIn(ExperimentalMaterial3Api::class)
internal fun Modifier.halfHeightSheetScroll(
    sheetState: SheetState,
    scrollState: ScrollState,
): Modifier {
    val halfOpen = sheetState.currentValue == SheetValue.PartiallyExpanded
    val dispatcher = remember { NestedScrollDispatcher() }
    val drag = remember(scrollState) { HalfHeightSheetDrag(scrollState::dispatchRawDelta, dispatcher.sheetPull()) }
    val flingBehavior = ScrollableDefaults.flingBehavior()
    val scope = rememberCoroutineScope()
    val navigationBarPx = WindowInsets.navigationBars.getBottom(LocalDensity.current)
    var belowScreenPx by remember { mutableFloatStateOf(0f) }
    return onGloballyPositioned { coordinates ->
        val height = coordinates.size.height.toFloat()
        val room = coordinates.findRootCoordinates().size.height - coordinates.localToRoot(Offset.Zero).y
        belowScreenPx = height - sheetContentVisibleHeightPx(height, room, navigationBarPx)
    }.nestedScroll(NoNestedScroll, dispatcher)
        .draggable(
            state = rememberDraggableState(drag::onDrag),
            orientation = Orientation.Vertical,
            enabled = halfOpen,
            startDragImmediately = scrollState.isScrollInProgress,
            onDragStarted = { scrollState.stopScroll() },
            onDragStopped = { velocity ->
                if (drag.finishSheetPull()) {
                    dispatcher.dispatchPostFling(Velocity.Zero, Velocity(0f, velocity.coerceAtLeast(0f)))
                } else {
                    scrollState.scroll { with(flingBehavior) { performFling(-velocity) } }
                }
            },
        )
        // verticalScroll offers this action only while enabled; TalkBack needs it at half height too.
        .semantics {
            if (halfOpen) {
                scrollBy { _, y ->
                    scope.launch { scrollState.animateScrollBy(y) }
                    true
                }
            }
        }.verticalScroll(scrollState, enabled = !halfOpen)
        .layout { measurable, constraints ->
            val content = measurable.measure(constraints.copy(minHeight = 0))
            val height = (content.height + belowScreenPx.roundToInt()).coerceAtLeast(constraints.minHeight)
            layout(content.width, height) { content.place(0, 0) }
        }
}

private object NoNestedScroll : NestedScrollConnection

/** Moves the sheet by a drag distance (down is positive) and returns how much of it the sheet took. */
private fun NestedScrollDispatcher.sheetPull(): (Float) -> Float =
    { delta ->
        val available = Offset(0f, delta)
        if (delta < 0f) {
            dispatchPreScroll(available, NestedScrollSource.UserInput).y
        } else {
            dispatchPostScroll(Offset.Zero, available, NestedScrollSource.UserInput).y
        }
    }

/**
 * Shares one drag between the content and the sheet: the content first, then a downward rest pulls the sheet
 * down, and an upward drag puts a pulled sheet back before the content scrolls again.
 */
internal class HalfHeightSheetDrag(
    /** Scrolls the content by this much (down the list is positive) and returns how much it moved. */
    private val scrollContent: (Float) -> Float,
    /** Moves the sheet by this much (down is positive) and returns how much it moved. */
    private val moveSheet: (Float) -> Float,
) {
    private var pulledPx = 0f

    fun onDrag(delta: Float) {
        var rest = delta
        if (rest < 0f && pulledPx > 0f) {
            val back = moveSheet(rest.coerceAtLeast(-pulledPx))
            pulledPx += back
            rest -= back
        }
        rest += scrollContent(-rest)
        if (rest > 0f) pulledPx += moveSheet(rest)
    }

    /** True when the drag ended with the sheet pulled down, so the sheet must settle. */
    fun finishSheetPull(): Boolean = (pulledPx > 0f).also { pulledPx = 0f }
}
