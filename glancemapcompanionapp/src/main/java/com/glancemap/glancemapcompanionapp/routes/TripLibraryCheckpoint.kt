package com.glancemap.glancemapcompanionapp.routes

/**
 * The days whose finish is a night, as the trip POI file lists them: every hiking day with a GPX, so a new
 * trip shows its nights before any stay is chosen. Days marked as having no stay are left out, and so is
 * each trip's last hiking day unless a stay is chosen for it, since the trip ends there. Rest days stay
 * at the previous night's spot and add nothing.
 */
internal fun tripLibraryNightDays(days: List<TripPlanDay>): List<TripPlanDay> {
    val hiking = days.filter { it.routeId != null && it.tripId != null && !it.isRestDay }
    val lastDay = hiking.groupBy(TripPlanDay::tripId).mapValues { (_, trip) -> trip.maxOf { it.dayNumber } }
    return hiking
        .filter { day ->
            val endsTrip = day.dayNumber == lastDay[day.tripId]
            day.accommodation != TripOvernight.NONE &&
                (!endsTrip || day.accommodation != TripOvernight.UNPLANNED)
        }.sortedBy(TripPlanDay::dayNumber)
}
