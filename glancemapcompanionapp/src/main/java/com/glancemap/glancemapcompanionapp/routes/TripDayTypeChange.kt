package com.glancemap.glancemapcompanionapp.routes

/** A day off that becomes a hiking day takes the trip's usual breaks, unless it has its own. */
internal fun TripPlanDay.withHikingDefaults(
    before: TripPlanDay,
    trip: Trip?,
): TripPlanDay =
    if (before.isRestDay && !isRestDay && breakMinutes == null) {
        copy(breakMinutes = trip?.defaultBreakMinutes)
    } else {
        this
    }

/** A day that gets its own GPX between two linked stages ends their link; they are no longer consecutive. */
internal fun List<TripPlanDay>.unlinkStagesAround(
    changed: TripPlanDay,
    before: TripPlanDay,
): List<TripPlanDay> {
    fun TripPlanDay.hasTrack() = !isRestDay && routeId != null
    if (before.hasTrack() || !changed.hasTrack()) return this
    val unlinked = filter { it.tripId == changed.tripId }.unlinkReorderedStageGroups().associateBy { it.id }
    return map { unlinked[it.id] ?: it }
}
