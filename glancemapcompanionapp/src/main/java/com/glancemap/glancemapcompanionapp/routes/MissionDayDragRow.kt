@file:Suppress("FunctionNaming")

package com.glancemap.glancemapcompanionapp.routes

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.zIndex
import com.glancemap.glancemapcompanionapp.R

@Composable
internal fun rememberMissionDayDragState(): MissionDayDragState = remember { MissionDayDragState() }

/**
 * Wraps one recap row. A day off lifts on long-press and previews its new date while it moves; hiking days only
 * slide aside, because their order follows the GPX and its linked stages.
 */
@Suppress("LongParameterList") // Drag geometry, the day list and the row content travel together.
@Composable
internal fun MissionDayDragRow(
    day: MissionPlanDay,
    days: List<MissionPlanDay>,
    state: MissionDayDragState,
    rowSpacingPx: Int,
    onMove: (String, Int) -> Unit,
    content: @Composable (displayed: MissionPlanDay, lifted: Boolean) -> Unit,
) {
    val index = days.indexOfFirst { it.id == day.id }
    val fromIndex = state.fromIndex(days)
    val targetIndex = state.targetIndex(days)
    val lifted = day.id == state.draggedDayId
    val latestDays by rememberUpdatedState(days)
    val latestOnMove by rememberUpdatedState(onMove)
    val shiftPx by animateFloatAsState(
        targetValue = missionDragShift(index, fromIndex, targetIndex) * state.draggedPitch(days).toFloat(),
        animationSpec = if (fromIndex < 0) snap() else spring(),
        label = "missionDayShift",
    )
    val dragModifier =
        if (day.canBeDragged()) {
            Modifier.missionDayDragGestures(day.id, index, days.lastIndex, state, latestDays, latestOnMove)
        } else {
            Modifier
        }
    Box(
        Modifier
            .zIndex(if (lifted) 1f else 0f)
            .graphicsLayer {
                translationY = if (lifted) state.offsetPx else shiftPx
                val scale = if (lifted) LIFTED_SCALE else 1f
                scaleX = scale
                scaleY = scale
            }.onSizeChanged { state.measure(day.id, it.height + rowSpacingPx) }
            .then(dragModifier),
    ) {
        val displayed = if (lifted) days.getOrNull(targetIndex)?.let(day::previewIn) ?: day else day
        content(displayed, lifted)
    }
}

/** Long-press drag for a day off, plus screen-reader actions that move it one slot without dragging. */
@Suppress("LongParameterList") // The gesture needs the live list and callback, not a snapshot.
@Composable
private fun Modifier.missionDayDragGestures(
    dayId: String,
    index: Int,
    lastIndex: Int,
    state: MissionDayDragState,
    latestDays: List<MissionPlanDay>,
    onMove: (String, Int) -> Unit,
): Modifier {
    val days by rememberUpdatedState(latestDays)
    val move by rememberUpdatedState(onMove)
    val haptics = LocalHapticFeedback.current
    val moveEarlier = stringResource(R.string.day_sheet_move_earlier)
    val moveLater = stringResource(R.string.day_sheet_move_later)
    return pointerInput(dayId) {
        detectDragGesturesAfterLongPress(
            onDragStart = {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                state.start(dayId)
            },
            onDragEnd = { state.finish(days)?.let { (id, target) -> move(id, target) } },
            onDragCancel = { state.finish(days) },
            onDrag = { change, amount ->
                change.consume()
                state.drag(amount.y)
            },
        )
    }.semantics {
        customActions =
            listOfNotNull(
                CustomAccessibilityAction(moveEarlier) {
                    move(dayId, index - 1)
                    true
                }.takeIf { index > 0 },
                CustomAccessibilityAction(moveLater) {
                    move(dayId, index + 1)
                    true
                }.takeIf { index < lastIndex },
            )
    }
}

private const val LIFTED_SCALE = 1.03f
