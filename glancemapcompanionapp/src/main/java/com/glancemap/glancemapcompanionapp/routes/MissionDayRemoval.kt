package com.glancemap.glancemapcompanionapp.routes

import kotlin.math.roundToLong

/** What happens to a removed linked stage's stretch of GPX. */
enum class MissionDayRemoval {
    /** The day before walks on to where the removed day finished. */
    TO_PREVIOUS,

    /** The day after starts where the removed day started. */
    TO_NEXT,

    /** The night between the two neighbours moves to the middle of the removed stretch. */
    SPLIT,

    /** First or last stage only: the stretch is dropped and the trip covers less of the GPX. */
    SHORTEN,

    /** Not a linked stage (a day off, or a day with its own GPX): the day just goes. */
    PLAIN,
}

/**
 * The ways [dayId] can be removed without leaving a gap in its linked stages. A done neighbour's finish is where
 * the hiker really stopped, so it never takes the removed stretch.
 */
internal fun List<MissionPlanDay>.removalOptions(dayId: String): List<MissionDayRemoval> {
    val day = firstOrNull { it.id == dayId } ?: return emptyList()
    val (previous, next) = linkedNeighbours(day)
    val canGivePrevious = previous != null && !previous.completed
    val canGiveNext = next != null && !next.completed
    return if (day.completed || (previous == null && next == null)) {
        listOf(MissionDayRemoval.PLAIN)
    } else {
        buildList {
            if (canGivePrevious) add(MissionDayRemoval.TO_PREVIOUS)
            if (canGiveNext) add(MissionDayRemoval.TO_NEXT)
            if (canGivePrevious && canGiveNext) add(MissionDayRemoval.SPLIT)
            if (previous == null || next == null) add(MissionDayRemoval.SHORTEN)
        }
    }
}

/**
 * The adventure's days without [dayId]. Linked stages stay linked: the neighbours take the removed stretch as
 * [mode] says, and a neighbour whose night moved is flagged so its place and booking get reviewed.
 */
internal fun List<MissionPlanDay>.withoutDay(
    dayId: String,
    mode: MissionDayRemoval,
): List<MissionPlanDay> {
    val day = firstOrNull { it.id == dayId }
    require(day != null) { "This day no longer exists. Reopen the adventure and try again." }
    require(mode in removalOptions(dayId)) { "This day can no longer be removed that way. Try again." }
    if (mode == MissionDayRemoval.PLAIN) {
        return unlinkStageGroups(setOfNotNull(day.stageGroupId)).filter { it.id != dayId }
    }
    val (previous, next) = linkedNeighbours(day)
    val (previousEnd, nextStart) = day.newNeighbourBoundaries(mode)
    return mapNotNull { other ->
        when {
            other.id == dayId -> null
            other.id == previous?.id && previousEnd != null ->
                other.copy(
                    endDistanceMeters = previousEnd,
                    stopReviewRequired = other.stopReviewRequired || other.hasPlannedStay(),
                )
            other.id == next?.id && nextStart != null -> other.copy(startDistanceMeters = nextStart)
            else -> other
        }
    }
}

/** Where the day before now finishes and the day after now starts; null leaves that side as it is. */
private fun MissionPlanDay.newNeighbourBoundaries(mode: MissionDayRemoval): Pair<Double?, Double?> {
    val start = startDistanceMeters
    val end = requireNotNull(endDistanceMeters)
    val middle = ((start + end) / 2.0).roundToLong().toDouble()
    return when (mode) {
        MissionDayRemoval.TO_PREVIOUS -> end to null
        MissionDayRemoval.TO_NEXT -> null to start
        MissionDayRemoval.SPLIT -> middle to middle
        else -> null to null
    }
}

/** The linked stages right before and after [day] in hiking order, when they share its stops. */
private fun List<MissionPlanDay>.linkedNeighbours(day: MissionPlanDay): Pair<MissionPlanDay?, MissionPlanDay?> {
    val group = day.stageGroupId?.takeUnless { day.isRestDay } ?: return null to null
    val hikes = filter { it.adventureId == day.adventureId && !it.isRestDay }.sortedBy { it.dayNumber }
    val index = hikes.indexOfFirst { it.id == day.id }
    val previous =
        hikes.getOrNull(index - 1)?.takeIf {
            it.stageGroupId == group && it.endDistanceMeters == day.startDistanceMeters
        }
    val next =
        hikes.getOrNull(index + 1)?.takeIf {
            it.stageGroupId == group && it.startDistanceMeters == day.endDistanceMeters
        }
    return previous to next
}
