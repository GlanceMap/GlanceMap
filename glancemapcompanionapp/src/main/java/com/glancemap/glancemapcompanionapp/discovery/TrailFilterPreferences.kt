package com.glancemap.glancemapcompanionapp.discovery

import android.content.SharedPreferences
import androidx.core.content.edit

/** Keeps the Find trails filters as the hiker left them. */
internal class TrailFilterPreferences(
    private val preferences: SharedPreferences,
) {
    /** What the former sliders left, such as "up to 28 km", is dropped once. */
    fun load(): TrailFilters {
        if (preferences.getInt(FORMAT, 0) != CURRENT_FORMAT) return TrailFilters()
        return TrailFilters(
            loop = if (preferences.contains(LOOP)) preferences.getBoolean(LOOP, false) else null,
            distanceMeters = range(DISTANCE),
            seconds = range(TIME),
            ascentMeters = range(CLIMB),
            easiest = grade(EASIEST),
            hardest = grade(HARDEST),
            sourcesOff = sourcesOff(),
        )
    }

    fun save(filters: TrailFilters) =
        preferences.edit {
            clear()
            putInt(FORMAT, CURRENT_FORMAT)
            filters.loop?.let { putBoolean(LOOP, it) }
            put(DISTANCE, filters.distanceMeters)
            put(TIME, filters.seconds)
            put(CLIMB, filters.ascentMeters)
            filters.easiest?.let { putString(EASIEST, it.name) }
            filters.hardest?.let { putString(HARDEST, it.name) }
            if (filters.sourcesOff.isNotEmpty()) {
                putString(SOURCES_OFF, filters.sourcesOff.joinToString(",") { it.name })
            }
        }

    private fun range(key: String) = TrailRange(value(key + MIN), value(key + MAX))

    private fun grade(key: String): TrailDifficulty? {
        val name = preferences.getString(key, null)
        return TrailDifficulty.entries.find { it.name == name }
    }

    private fun sourcesOff(): Set<TrailOrigin> {
        val names = preferences.getString(SOURCES_OFF, null).orEmpty().split(',')
        return TrailOrigin.entries.filter { it.name in names }.toSet()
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
        private const val LOOP = "loop"
        private const val DISTANCE = "distance_m"
        private const val TIME = "time_s"
        private const val CLIMB = "climb_m"
        private const val EASIEST = "easiest"
        private const val HARDEST = "hardest"
        private const val SOURCES_OFF = "sources_off"
        private const val FORMAT = "format"
        private const val CURRENT_FORMAT = 2
        private const val MIN = "_min"
        private const val MAX = "_max"
    }
}
