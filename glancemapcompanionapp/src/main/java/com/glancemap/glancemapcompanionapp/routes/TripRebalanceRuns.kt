package com.glancemap.glancemapcompanionapp.routes

/**
 * What a rebalance can change in one trip: each of [runs] is spread between its own first start and last finish.
 * [leftOut] are the hiking days without a GPX that sit beside linked stages but have only fixed stops around them.
 */
internal class TripRebalanceRuns(
    val runs: List<List<TripRebalanceStage>>,
    val leftOut: List<TripPlanDay>,
)

/** A hiking day's place on its GPX while rebalancing; unlike a saved day, a joining day has no length yet. */
internal data class TripRebalanceStage(
    val day: TripPlanDay,
    val routeId: String? = day.routeId,
    val groupId: String? = day.stageGroupId,
    val start: Double = day.startDistanceMeters,
    val end: Double? = day.endDistanceMeters,
)

/** [routeEnd] gives a GPX's length; it is only needed to spread a single day that uses its GPX to the end. */
internal fun List<TripPlanDay>.rebalanceRuns(routeEnd: (routeId: String) -> Double? = { null }): TripRebalanceRuns {
    val bookedRestStops = bookedRestStops()
    val hikes = filterNot { it.isRestDay }.sortedBy { it.dayNumber }.toRebalanceStages(routeEnd)

    fun List<TripRebalanceStage>.runs(): List<List<TripRebalanceStage>> =
        filter { it.groupId != null }
            .groupBy { it.groupId }
            .values
            .flatMap { group -> group.filterNot { it.day.completed }.runsBetweenFixedNights(bookedRestStops) }
            .filter { it.size >= 2 && requireNotNull(it.last().end) > it.first().start }

    /** Days that got no room go back to having no GPX. */
    fun List<TripRebalanceStage>.keepingUsed(): List<TripRebalanceStage> {
        val used = runs().flatten().mapTo(mutableSetOf()) { it.day.id }
        return map { if (it.day.isOpenHike() && it.day.id !in used) TripRebalanceStage(it.day) else it }
    }

    // A day off is inserted before its stage, so a day switched back to hiking joins the following stages first.
    val placed =
        hikes
            .asReversed()
            .joinedToNeighbour { stage -> stage.start }
            .asReversed()
            .keepingUsed()
            .joinedToNeighbour { stage -> requireNotNull(stage.end) }
    val leftOut =
        placed
            .keepingUsed()
            .zip(placed)
            .filter { (kept, tried) -> kept != tried }
            .map { it.first.day }
    return TripRebalanceRuns(placed.runs(), leftOut)
}

/** The GPX files a rebalance of these days may need. */
internal fun List<TripPlanDay>.rebalanceRouteIds(): List<String> {
    val runs = rebalanceRuns().runs
    return runs.mapNotNull { it.first().routeId }.distinct()
}

private fun TripPlanDay.isOpenHike(): Boolean = !isRestDay && !completed && routeId == null

/** Places each day without a GPX, still without length, at [stopOf] the stage before it in this list. */
private fun List<TripRebalanceStage>.joinedToNeighbour(
    stopOf: (TripRebalanceStage) -> Double,
): List<TripRebalanceStage> {
    var neighbour: TripRebalanceStage? = null
    return map { stage ->
        val joined = neighbour?.takeIf { stage.day.isOpenHike() && stage.routeId == null && it.groupId != null }
        val placed =
            if (joined == null) {
                stage
            } else {
                val stop = stopOf(joined)
                TripRebalanceStage(stage.day, joined.routeId, joined.groupId, start = stop, end = stop)
            }
        placed.also { neighbour = it }
    }
}

/** A trip's only day with a GPX has no linked stages yet, but can still share its GPX with the days without one. */
private fun List<TripPlanDay>.toRebalanceStages(routeEnd: (String) -> Double?): List<TripRebalanceStage> {
    val single = singleOrNull { it.routeId != null }?.takeIf { it.stageGroupId == null }
    return map { day ->
        if (day === single) {
            val end = day.endDistanceMeters ?: routeEnd(requireNotNull(day.routeId)) ?: Double.MAX_VALUE
            TripRebalanceStage(day, groupId = TRIP_SINGLE_STAGE_GROUP, end = end)
        } else {
            TripRebalanceStage(day)
        }
    }
}

private fun List<TripPlanDay>.bookedRestStops(): Set<String> =
    buildSet {
        val previousHikeIds = mutableMapOf<String?, String>()
        for (day in sortedBy(TripPlanDay::dayNumber)) {
            if (!day.isRestDay) {
                previousHikeIds[day.tripId] = day.id
            } else if (day.booking == TripBooking.BOOKED) {
                previousHikeIds[day.tripId]?.let { add(it) }
            }
        }
    }

/**
 * Splits ordered stages after each booked night, whose position is a fixed point, and wherever the stages stop
 * being contiguous (a done day ticked out of order sits between them).
 */
private fun List<TripRebalanceStage>.runsBetweenFixedNights(
    bookedRestStops: Set<String>,
): List<List<TripRebalanceStage>> {
    val runs = mutableListOf<MutableList<TripRebalanceStage>>(mutableListOf())
    forEach { stage ->
        val previous = runs.last().lastOrNull()
        val contiguous = previous == null || previous.end == stage.start
        if (!contiguous) runs += mutableListOf<TripRebalanceStage>()
        runs.last() += stage
        val booked = stage.day.booking == TripBooking.BOOKED || stage.day.id in bookedRestStops
        if (booked) runs += mutableListOf<TripRebalanceStage>()
    }
    return runs.filter { it.isNotEmpty() }
}

/** Stands in for a group ID until the rebalance links the stages. */
internal const val TRIP_SINGLE_STAGE_GROUP = "single-stage"
