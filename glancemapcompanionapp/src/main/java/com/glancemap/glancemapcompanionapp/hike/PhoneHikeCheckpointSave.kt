package com.glancemap.glancemapcompanionapp.hike

import kotlin.math.abs

private const val PHONE_HIKE_CHECKPOINT_SAME_FRACTION = 0.0001
private const val PHONE_HIKE_CHECKPOINT_NAME_MAX_LENGTH = 100
private const val PHONE_HIKE_CHECKPOINT_MAX_STOP_MINUTES = 1_440

/**
 * Whether saving [draft] would only repeat another checkpoint of this plan: the same place at the same point of the
 * route. Editing a checkpoint never counts as repeating itself.
 */
internal fun PhoneHikePlan.repeatsCheckpoint(draft: PhoneHikeCheckpointDraft): Boolean =
    checkpoints.any { checkpoint ->
        checkpoint.id != draft.checkpointId && checkpoint.isAtSameSpot(draft)
    }

private fun PhoneHikeCheckpoint.isAtSameSpot(draft: PhoneHikeCheckpointDraft): Boolean =
    placeId == draft.placeId &&
        segmentIndex == draft.position.segmentIndex &&
        abs(fraction - draft.position.fraction) < PHONE_HIKE_CHECKPOINT_SAME_FRACTION

/**
 * The checkpoint a saved draft becomes: a new one gets [newId], a blank name gets [defaultName], the name is trimmed
 * and cut to 100 characters, and the stop is kept between 0 and 24 hours.
 */
internal fun PhoneHikeCheckpointDraft.toCheckpoint(
    name: String,
    stopMinutes: Int,
    newId: () -> String,
    defaultName: () -> String,
): PhoneHikeCheckpoint =
    PhoneHikeCheckpoint(
        checkpointId ?: newId(),
        placeId,
        name.trim().take(PHONE_HIKE_CHECKPOINT_NAME_MAX_LENGTH).ifBlank { defaultName() },
        location.latitude,
        location.longitude,
        position.segmentIndex,
        position.fraction,
        stopMinutes.coerceIn(0, PHONE_HIKE_CHECKPOINT_MAX_STOP_MINUTES),
    )

/** Adds [checkpoint], or replaces the one with its id, moving it to the end as a save always has. */
internal fun PhoneHikePlan.withCheckpoint(checkpoint: PhoneHikeCheckpoint): PhoneHikePlan =
    copy(
        checkpoints = checkpoints.filterNot { it.id == checkpoint.id } + checkpoint,
    )
