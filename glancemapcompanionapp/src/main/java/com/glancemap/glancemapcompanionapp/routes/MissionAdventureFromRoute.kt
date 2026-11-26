package com.glancemap.glancemapcompanionapp.routes

import java.time.LocalDate

internal const val MISSING_GPX = "This GPX is no longer in your library. Import it again or choose another route."

/** A one-hiker adventure of [days] consecutive hiking days from [startDate], for one GPX split into its stages. */
internal fun missionAdventureUpdateForRoute(
    name: String,
    startDate: LocalDate,
    days: Int,
    startTime: String?,
): MissionAdventureUpdate =
    MissionAdventureUpdate(
        name = name,
        startDate = startDate.toString(),
        endDate = startDate.plusDays(days - 1L).toString(),
        people = 1,
        notes = null,
        defaultStartTime = startTime,
    )

/** One GPX for the whole selected adventure, split evenly in walking time across its hiking days. */
internal suspend fun MissionPlanRepository.planSelectedAdventureRoute(
    routeId: String,
    details: RouteLibraryRouteDetails,
): MissionPlanRepository.MissionPlanIndex {
    val current = load()
    val adventureId =
        requireNotNull(current.selectedAdventureId) { "Choose an adventure before loading its GPX." }
    val hikes =
        current.days
            .filter { it.adventureId == adventureId && !it.isRestDay }
            .sortedBy { it.dayNumber }
    require(hikes.isNotEmpty()) { "Add a hiking day before loading a GPX." }
    return if (hikes.size == 1) {
        assignRoute(hikes.single().id, routeId)
    } else {
        planStages(
            adventureId,
            routeId,
            hikes.map { it.id },
            details.profile.suggestStageStops(hikes.size),
            details.profile.totalDistanceMeters,
        )
    }
}
