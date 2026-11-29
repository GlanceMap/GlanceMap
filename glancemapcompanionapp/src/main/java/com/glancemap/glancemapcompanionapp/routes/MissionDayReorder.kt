package com.glancemap.glancemapcompanionapp.routes

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * The slot a dragged recap row would drop into. Rows have different heights (a day off is shorter), so the
 * dragged row passes a neighbour once it has covered half of that neighbour's pitch (height plus spacing).
 */
internal fun missionDragTargetIndex(
    fromIndex: Int,
    dragOffsetPx: Float,
    rowPitchesPx: List<Int>,
): Int {
    if (fromIndex !in rowPitchesPx.indices) return fromIndex
    var target = fromIndex
    var remaining = kotlin.math.abs(dragOffsetPx)
    val step = if (dragOffsetPx >= 0f) 1 else -1
    while (target + step in rowPitchesPx.indices && remaining > rowPitchesPx[target + step] / 2f) {
        remaining -= rowPitchesPx[target + step]
        target += step
    }
    return target
}

/** How far a non-dragged row slides, in units of the dragged row's pitch: toward the dragged row's old slot. */
internal fun missionDragShift(
    index: Int,
    fromIndex: Int,
    targetIndex: Int,
): Int =
    when {
        fromIndex < 0 || index == fromIndex -> 0
        fromIndex < targetIndex && index in (fromIndex + 1)..targetIndex -> -1
        targetIndex < fromIndex && index in targetIndex until fromIndex -> 1
        else -> 0
    }

/** Only days off move: hiking days follow the GPX order and their linked stages. */
internal fun MissionPlanDay.canBeDragged(): Boolean = isRestDay

/** How the dragged day would read in its target slot, so the row previews its new date while moving. */
internal fun MissionPlanDay.previewIn(
    slot: MissionPlanDay,
): MissionPlanDay = copy(dayNumber = slot.dayNumber, plannedDate = slot.plannedDate)

/** Long-press drag state for the recap list; only one day off moves at a time. */
@Stable
internal class MissionDayDragState {
    var draggedDayId by mutableStateOf<String?>(null)
        private set
    var offsetPx by mutableFloatStateOf(0f)
        private set
    private val pitchesPx = mutableStateMapOf<String, Int>()

    fun start(dayId: String) {
        draggedDayId = dayId
        offsetPx = 0f
    }

    fun drag(amountPx: Float) {
        offsetPx += amountPx
    }

    fun measure(
        dayId: String,
        pitchPx: Int,
    ) {
        pitchesPx[dayId] = pitchPx
    }

    fun fromIndex(days: List<MissionPlanDay>): Int = days.indexOfFirst { it.id == draggedDayId }

    fun targetIndex(
        days: List<MissionPlanDay>,
    ): Int = missionDragTargetIndex(fromIndex(days), offsetPx, days.map { pitchesPx[it.id] ?: 0 })

    fun draggedPitch(days: List<MissionPlanDay>): Int = days.getOrNull(fromIndex(days))?.let { pitchesPx[it.id] } ?: 0

    /** Ends the drag and returns the dragged day and its drop slot when it actually moved. */
    fun finish(days: List<MissionPlanDay>): Pair<String, Int>? {
        val from = fromIndex(days)
        val target = targetIndex(days)
        val dayId = draggedDayId
        draggedDayId = null
        offsetPx = 0f
        return if (dayId != null && from >= 0 && target != from) dayId to target else null
    }
}
