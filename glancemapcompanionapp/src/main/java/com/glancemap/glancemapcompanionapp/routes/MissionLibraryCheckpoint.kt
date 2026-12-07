package com.glancemap.glancemapcompanionapp.routes

/** The days whose finish is a confirmed night, as the mission POI file lists them. */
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
