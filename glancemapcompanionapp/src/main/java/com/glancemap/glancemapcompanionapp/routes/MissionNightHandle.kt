package com.glancemap.glancemapcompanionapp.routes

import kotlin.math.abs
import kotlin.math.roundToLong

/**
 * A night stop that can slide along the GPX shared by two linked stages. Positions are on the Mission tab's
 * trip axis, where hiking days lie end to end; one metre there is one metre of the shared GPX.
 */
internal data class MissionNightHandle(
    /** The day whose finish moves; the next day's start follows it. */
    val dayId: String,
    val dayNumber: Int,
    val nextDayNumber: Int,
    val tripMeters: Double,
    /** Where the day finishes on its GPX today. */
    val gpxEndMeters: Double,
    val dayStartTripMeters: Double,
    val nextDayEndTripMeters: Double,
) {
    private val range: ClosedFloatingPointRange<Double>
        get() = (dayStartTripMeters + MIN_STAGE_METERS)..(nextDayEndTripMeters - MIN_STAGE_METERS)

    /** Snaps a dragged position to 50 m and keeps both days at least [MIN_STAGE_METERS] long. */
    fun targetTripMeters(draggedTripMeters: Double): Double {
        val snapped = (draggedTripMeters / SNAP_METERS).roundToLong() * SNAP_METERS
        return snapped.coerceIn(range)
    }

    /** The GPX finish to save for a night dropped at [targetTripMeters]. */
    fun gpxEndAt(targetTripMeters: Double): Double = gpxEndMeters + (targetTripMeters - tripMeters)

    val canMove: Boolean get() = !range.isEmpty()
}

/**
 * One handle per pair of consecutive hiking days that are linked stages of the same GPX and share a stop.
 * Days with their own GPX files, or stages too short to shorten further, have no handle.
 */
internal fun List<MissionTripStage>.nightHandles(
    profile: List<MissionTripProfileStage> = tripProfile(),
): List<MissionNightHandle> {
    val placed = profile.associateBy(MissionTripProfileStage::dayId)
    val hikes = filter { it.day.id in placed }
    return hikes
        .zipWithNext()
        .mapNotNull { (stage, next) ->
            val end = stage.day.endDistanceMeters
            // A done day's finish is where the hiker really stopped, so it no longer moves.
            val linked =
                !stage.day.completed &&
                    !next.day.completed &&
                    stage.day.stageGroupId != null &&
                    stage.day.stageGroupId == next.day.stageGroupId &&
                    end != null &&
                    end == next.day.startDistanceMeters
            if (!linked) return@mapNotNull null
            val here = placed.getValue(stage.day.id)
            MissionNightHandle(
                dayId = stage.day.id,
                dayNumber = stage.day.dayNumber,
                nextDayNumber = next.day.dayNumber,
                tripMeters = here.endMeters,
                gpxEndMeters = requireNotNull(end),
                dayStartTripMeters = here.startMeters,
                nextDayEndTripMeters = placed.getValue(next.day.id).endMeters,
            )
        }.filter(MissionNightHandle::canMove)
}

/** The handle a touch at [tripMeters] grabs, if one is within [reachMeters]. */
internal fun List<MissionNightHandle>.grabbedAt(
    tripMeters: Double,
    reachMeters: Double,
): MissionNightHandle? =
    minByOrNull { abs(it.tripMeters - tripMeters) }
        ?.takeIf { abs(it.tripMeters - tripMeters) <= reachMeters }

/** A night being dragged: the raw finger position, and where the night would land. */
internal data class MissionNightDrag(
    val handle: MissionNightHandle,
    val draggedTripMeters: Double,
) {
    val targetTripMeters: Double get() = handle.targetTripMeters(draggedTripMeters)
    val moved: Boolean get() = targetTripMeters != handle.tripMeters
    val dayMeters: Double get() = targetTripMeters - handle.dayStartTripMeters
    val nextDayMeters: Double get() = handle.nextDayEndTripMeters - targetTripMeters
}

private const val SNAP_METERS = 50.0
private const val MIN_STAGE_METERS = 500.0
