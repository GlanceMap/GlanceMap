package com.glancemap.glancemapcompanionapp.routes

import java.util.UUID

/** What a scenario copy keeps from the original adventure. GPX files are always shared, never copied. */
data class MissionAdventureDuplicate(
    val name: String,
    val keepLogistics: Boolean = true,
    val keepNotes: Boolean = true,
) {
    init {
        require(name.isNotBlank()) { "Give this adventure a name." }
    }
}

/**
 * Copies an adventure and its days under new IDs so the scenario can be edited independently. Linked stages get a
 * fresh group ID per original group, so their link is kept inside the copy without touching the original.
 */
internal fun MissionPlanRepository.MissionPlanIndex.withDuplicatedAdventure(
    adventureId: String,
    duplicate: MissionAdventureDuplicate,
    newId: () -> String = { UUID.randomUUID().toString() },
): MissionPlanRepository.MissionPlanIndex {
    val original =
        requireNotNull(adventures.firstOrNull { it.id == adventureId }) {
            "This adventure no longer exists. Reopen Adventures and try again."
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
            .filter { it.adventureId == adventureId }
            .map { day ->
                val copied =
                    day.copy(
                        id = newId(),
                        adventureId = copy.id,
                        stageGroupId = day.stageGroupId?.let { group -> groups.getOrPut(group, newId) },
                        notes = day.notes.takeIf { duplicate.keepNotes },
                    )
                if (duplicate.keepLogistics) copied else copied.withoutLogistics()
            }
    return copy(
        adventures = adventures + copy,
        days = days + copiedDays,
        selectedAdventureId = copy.id,
        selectedDayId = null,
    )
}

/** Removes an adventure and its days. The GPX files stay in the route library. */
internal fun MissionPlanRepository.MissionPlanIndex.withoutAdventure(
    adventureId: String,
): MissionPlanRepository.MissionPlanIndex {
    require(adventures.any { it.id == adventureId }) {
        "This adventure no longer exists. Reopen Adventures and try again."
    }
    val remainingDays = days.filterNot { it.adventureId == adventureId }
    val remaining = adventures.filterNot { it.id == adventureId }
    return copy(
        adventures = remaining,
        days = remainingDays,
        selectedAdventureId = selectedAdventureId.takeIf { it != adventureId } ?: remaining.firstOrNull()?.id,
        selectedDayId = selectedDayId?.takeIf { selected -> remainingDays.any { it.id == selected } },
    )
}

private fun MissionPlanDay.withoutLogistics(): MissionPlanDay =
    copy(
        breakfast = null,
        lunch = null,
        dinner = null,
        overnight = null,
        overnightType = null,
        booking = null,
        stopReviewRequired = false,
    )
