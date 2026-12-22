package com.glancemap.glancemapcompanionapp.discovery

import android.content.SharedPreferences
import androidx.core.content.edit

/** Keeps the Find trails filters as the hiker left them. */
internal class TrailFilterPreferences(
    private val preferences: SharedPreferences,
) {
    fun load() =
        TrailFilters(
            distanceMeters = range(DISTANCE),
            seconds = range(TIME),
            ascentMeters = range(CLIMB),
            hardest = hardest(),
        )

    fun save(filters: TrailFilters) =
        preferences.edit {
            clear()
            put(DISTANCE, filters.distanceMeters)
            put(TIME, filters.seconds)
            put(CLIMB, filters.ascentMeters)
            filters.hardest?.let { putString(HARDEST, it.name) }
        }

    private fun range(key: String) = TrailRange(value(key + MIN), value(key + MAX))

    private fun hardest(): TrailDifficulty? {
        val name = preferences.getString(HARDEST, null)
        return TrailDifficulty.entries.find { it.name == name }
    }

    private fun value(key: String): Double? {
        if (!preferences.contains(key)) return null
        return preferences.getFloat(key, 0f).toDouble()
    }

    private fun SharedPreferences.Editor.put(
        key: String,
        range: TrailRange,
    ) {
        range.min?.let { putFloat(key + MIN, it.toFloat()) }
        range.max?.let { putFloat(key + MAX, it.toFloat()) }
    }

    companion object {
        const val FILE = "find_trails_filters"
        private const val DISTANCE = "distance_m"
        private const val TIME = "time_s"
        private const val CLIMB = "climb_m"
        private const val HARDEST = "hardest"
        private const val MIN = "_min"
        private const val MAX = "_max"
    }
}
