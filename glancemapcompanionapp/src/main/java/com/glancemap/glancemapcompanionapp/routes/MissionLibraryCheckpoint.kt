package com.glancemap.glancemapcompanionapp.routes

import com.glancemap.trailcore.geo.GeoPoint

internal data class MissionLibraryCheckpoint(
    val adventure: MissionAdventure,
    val day: MissionPlanDay,
    val point: GeoPoint,
)

internal fun missionLibraryStages(
    days: List<MissionPlanDay>,
    adventures: List<MissionAdventure>,
    availableRouteIds: Set<String>,
): Map<String, List<MissionPlanDay>> {
    val adventuresById = adventures.associateBy(MissionAdventure::id)
    return days
        .filter { !it.isRestDay && it.adventureId != null && it.routeId in availableRouteIds }
        .sortedBy(MissionPlanDay::dayNumber)
        .groupBy { requireNotNull(it.adventureId) }
        .mapValues { (id, stages) -> stages.withDefaultStartTime(adventuresById[id]) }
}

internal fun missionLibraryNightDays(days: List<MissionPlanDay>): List<MissionPlanDay> =
    days
        .filter {
            it.routeId != null &&
                it.adventureId != null &&
                !it.isRestDay &&
                !it.stopReviewRequired &&
                it.accommodation != MissionOvernight.UNPLANNED &&
                it.accommodation != MissionOvernight.NONE
        }.sortedBy(MissionPlanDay::dayNumber)
