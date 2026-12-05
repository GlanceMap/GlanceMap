package com.glancemap.glancemapcompanionapp.map.recording

/** Fix counts for the recording service's periodic `fix_summary` diagnostics line. */
internal data class PhoneRecordingCounters(
    val accepted: Int = 0,
    val cadence: Int = 0,
    val invalid: Int = 0,
    val older: Int = 0,
    val movement: Int = 0,
    val quality: Int = 0,
    val obsolete: Int = 0,
) {
    val total get() = accepted + cadence + invalid + older + movement + quality + obsolete

    /** Counts a fix rejected for [category] in its bucket; unknown categories are not counted. */
    fun rejected(category: String): PhoneRecordingCounters =
        when {
            category == "cadence" -> copy(cadence = cadence + 1)
            category == "invalid_timestamp" || category == "invalid_coordinates" ->
                copy(invalid = invalid + 1)
            category == "older_fix" || category == "stale_append" -> copy(older = older + 1)
            category.startsWith("movement_") -> copy(movement = movement + 1)
            category.startsWith("quality_") -> copy(quality = quality + 1)
            else -> this
        }

    fun fixSummary(): String =
        "fix_summary accepted=$accepted rejected_cadence=$cadence " +
            "rejected_invalid=$invalid rejected_older=$older " +
            "rejected_movement=$movement rejected_quality=$quality " +
            "obsolete_callbacks=$obsolete"
}
