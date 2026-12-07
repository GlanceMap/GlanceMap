package com.glancemap.glancemapcompanionapp.routes

/** The days whose finish is a confirmed night, as the trip POI file lists them. */
internal fun tripLibraryNightDays(days: List<TripPlanDay>): List<TripPlanDay> =
    days
        .filter {
            it.routeId != null &&
                it.tripId != null &&
                !it.isRestDay &&
                !it.stopReviewRequired &&
                it.accommodation != TripOvernight.UNPLANNED &&
                it.accommodation != TripOvernight.NONE
        }.sortedBy(TripPlanDay::dayNumber)
