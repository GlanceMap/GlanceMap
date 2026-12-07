package com.glancemap.glancemapcompanionapp.routes

/**
 * The days whose finish is a night, as the mission POI file lists them: every hiking day with a GPX, so a new
 * mission shows its nights before any stay is chosen. Days marked as having no stay are left out, and so is
 * each mission's last hiking day unless a stay is chosen for it, since the mission ends there. Rest days stay
 * at the previous night's spot and add nothing.
 */
internal fun missionLibraryNightDays(days: List<MissionPlanDay>): List<MissionPlanDay> {
    val hiking = days.filter { it.routeId != null && it.adventureId != null && !it.isRestDay }
    val lastDay = hiking.groupBy(MissionPlanDay::adventureId).mapValues { (_, trip) -> trip.maxOf { it.dayNumber } }
    return hiking
        .filter { day ->
            val endsMission = day.dayNumber == lastDay[day.adventureId]
            day.accommodation != MissionOvernight.NONE &&
                (!endsMission || day.accommodation != MissionOvernight.UNPLANNED)
        }.sortedBy(MissionPlanDay::dayNumber)
}
