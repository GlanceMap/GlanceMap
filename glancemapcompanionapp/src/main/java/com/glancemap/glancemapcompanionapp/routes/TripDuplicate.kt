package com.glancemap.glancemapcompanionapp.routes

import java.util.UUID

/** What a scenario copy keeps from the original trip. GPX files are always shared, never copied. */
data class TripDuplicate(
    val name: String,
    val keepLogistics: Boolean = true,
    val keepNotes: Boolean = true,
) {
    init {
        require(name.isNotBlank()) { "Give this trip a name." }
    }
}

/**
 * Copies a trip and its days under new IDs so the scenario can be edited independently. Linked stages get a
 * fresh group ID per original group, so their link is kept inside the copy without touching the original.
 */
internal fun TripPlanRepository.TripPlanIndex.withDuplicatedTrip(
    tripId: String,
    duplicate: TripDuplicate,
    newId: () -> String = { UUID.randomUUID().toString() },
): TripPlanRepository.TripPlanIndex {
    val original =
        requireNotNull(trips.firstOrNull { it.id == tripId }) {
            "This trip no longer exists. Reopen Trips and try again."
        }
    val copy =
        original.copy(
            id = newId(),
            name = duplicate.name.trim(),
            notes = original.notes.takeIf { duplicate.keepNotes },
        )
    val groups = mutableMapOf<String, String>()
    val copiedDays =
        days
            .filter { it.tripId == tripId }
            .map { day ->
                val copied =
                    day.copy(
                        id = newId(),
                        tripId = copy.id,
                        stageGroupId = day.stageGroupId?.let { group -> groups.getOrPut(group, newId) },
                        notes = day.notes.takeIf { duplicate.keepNotes },
                    )
                if (duplicate.keepLogistics) copied else copied.withoutLogistics()
            }
    return copy(
        trips = trips + copy,
        days = days + copiedDays,
        selectedTripId = copy.id,
        selectedDayId = null,
    )
}

/** Removes a trip and its days. The GPX files stay in the route library. */
internal fun TripPlanRepository.TripPlanIndex.withoutTrip(
    tripId: String,
): TripPlanRepository.TripPlanIndex {
    require(trips.any { it.id == tripId }) {
        "This trip no longer exists. Reopen Trips and try again."
    }
    val remainingDays = days.filterNot { it.tripId == tripId }
    val remaining = trips.filterNot { it.id == tripId }
    return copy(
        trips = remaining,
        days = remainingDays,
        selectedTripId = selectedTripId.takeIf { it != tripId } ?: remaining.firstOrNull()?.id,
        selectedDayId = selectedDayId?.takeIf { selected -> remainingDays.any { it.id == selected } },
    )
}

private fun TripPlanDay.withoutLogistics(): TripPlanDay =
    copy(
        breakfast = null,
        lunch = null,
        dinner = null,
        overnight = null,
        overnightType = null,
        booking = null,
        stopReviewRequired = false,
    )
