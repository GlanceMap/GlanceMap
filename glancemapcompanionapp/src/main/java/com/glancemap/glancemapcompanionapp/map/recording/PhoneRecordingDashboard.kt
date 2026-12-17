package com.glancemap.glancemapcompanionapp.map.recording

import android.content.Context
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.settings.PhoneActivityProfile
import kotlinx.coroutines.flow.MutableStateFlow

internal enum class PhoneDashboardMetric(
    val label: Int,
) {
    DISTANCE(R.string.activity_distance),
    STEPS(R.string.activity_steps),
    TOTAL_TIME(R.string.activity_total_time),
    ACTIVE_TIME(R.string.activity_active_time),
    ASCENT(R.string.activity_ascent),
    DESCENT(R.string.activity_descent),
    AVERAGE_SPEED(R.string.activity_average_speed),
    MAX_SPEED(R.string.activity_max_speed),
    AVERAGE_PACE(R.string.activity_average_pace),
    BEST_PACE(R.string.activity_best_pace),
    AVERAGE_HR(R.string.activity_average_hr),
    MAX_HR(R.string.activity_max_hr),
    AVERAGE_CADENCE(R.string.activity_average_cadence),
    TOTAL_CALORIES(R.string.activity_total_calories),
    ACTIVE_CALORIES(R.string.activity_active_calories),
    RESTING_CALORIES(R.string.activity_resting_calories),
    CURRENT_ELEVATION(R.string.phone_rec_metric_current_elevation),
    CURRENT_SPEED(R.string.phone_rec_metric_current_speed),
    CURRENT_PACE(R.string.phone_rec_metric_current_pace),
    BAROMETRIC_PRESSURE(R.string.phone_rec_metric_pressure),
}

/**
 * The phone shows dashboard pages as rows. Storage keeps the watch's page model and its limits: up to
 * [MAX_PHONE_DASHBOARD_ROWS] rows of 1 to [MAX_PHONE_DASHBOARD_ROW_METRICS] metrics.
 */
internal const val MAX_PHONE_DASHBOARD_ROWS = 5
internal const val MAX_PHONE_DASHBOARD_ROW_METRICS = 4

internal fun encodePhoneDashboardPages(
    pages: List<List<String>>,
): String = pages.joinToString(";") { it.joinToString(",") }

internal fun decodePhoneDashboardPages(value: String): List<List<String>>? {
    val pages = value.split(';').map { it.split(',') }
    val known = PhoneDashboardMetric.entries.map { it.name }.toSet()
    return pages.takeIf {
        it.size in 1..MAX_PHONE_DASHBOARD_ROWS &&
            it.all { page -> page.size in 1..MAX_PHONE_DASHBOARD_ROW_METRICS && page.all(known::contains) }
    }
}

/** A new last row of [count] metrics chosen in the New row popup, led by metrics not yet on the dashboard. */
internal fun addPhoneDashboardPage(
    pages: List<List<String>>,
    count: Int,
    options: List<PhoneDashboardMetric>,
): List<List<String>> {
    if (pages.size >= MAX_PHONE_DASHBOARD_ROWS) return pages
    return pages + listOf(phoneDashboardRowOf(count, emptyList(), pages, options))
}

internal fun removePhoneDashboardPage(
    pages: List<List<String>>,
    index: Int,
): List<List<String>> = pages.filterIndexed { i, _ -> pages.size <= 1 || index !in pages.indices || i != index }

/** Metrics a hiker can put on an activity's dashboard; a bike has no step count. */
internal fun phoneDashboardMetricOptions(profile: PhoneActivityProfile): List<PhoneDashboardMetric> {
    val bike = profile == PhoneActivityProfile.BIKE
    return PhoneDashboardMetric.entries.filterNot { bike && it == PhoneDashboardMetric.STEPS }
}

/**
 * Defaults lead with active time, distance and ascent, which row 1 shows large. The phone records no heart
 * rate or cadence, so those stay off the defaults; a hiker can still add them.
 */
internal fun defaultPhoneDashboardPages(profile: PhoneActivityProfile): List<List<String>> =
    if (profile == PhoneActivityProfile.BIKE) {
        listOf(
            listOf("ACTIVE_TIME", "DISTANCE", "ASCENT"),
            listOf("AVERAGE_SPEED", "MAX_SPEED", "DESCENT", "TOTAL_TIME"),
            listOf("TOTAL_CALORIES", "ACTIVE_CALORIES"),
        )
    } else {
        listOf(
            listOf("ACTIVE_TIME", "DISTANCE", "ASCENT"),
            listOf("TOTAL_TIME", "DESCENT", "AVERAGE_SPEED", "AVERAGE_PACE"),
            listOf("STEPS", "TOTAL_CALORIES", "ACTIVE_CALORIES"),
        )
    }

/** How the REC panel shows the dashboard rows: all stacked, or one at a time with a swipe. */
internal enum class PhoneDashboardShowMode {
    ALL,
    ONE,
}

internal object PhoneRecordingDashboardChanges {
    val revision = MutableStateFlow(0)

    fun invalidate() {
        revision.value += 1
    }
}

internal class PhoneRecordingDashboardPreferences(
    context: Context,
) {
    private val preferences =
        context.applicationContext.getSharedPreferences("phone_recording_settings", Context.MODE_PRIVATE)

    fun load(profile: PhoneActivityProfile): List<List<String>> =
        preferences.getString(key(profile), null)?.let(::decodePhoneDashboardPages)
            ?: defaultPhoneDashboardPages(profile)

    fun save(
        profile: PhoneActivityProfile,
        pages: List<List<String>>,
    ) {
        val encoded = encodePhoneDashboardPages(pages)
        require(decodePhoneDashboardPages(encoded) != null)
        preferences.edit().putString(key(profile), encoded).apply()
        PhoneRecordingDashboardChanges.invalidate()
    }

    fun loadShowMode(): PhoneDashboardShowMode =
        PhoneDashboardShowMode.entries.firstOrNull { it.name == preferences.getString(KEY_SHOW_MODE, null) }
            ?: PhoneDashboardShowMode.ALL

    fun saveShowMode(mode: PhoneDashboardShowMode) {
        preferences.edit().putString(KEY_SHOW_MODE, mode.name).apply()
        PhoneRecordingDashboardChanges.invalidate()
    }

    fun reset(profile: PhoneActivityProfile) {
        preferences.edit().remove(key(profile)).apply()
        PhoneRecordingDashboardChanges.invalidate()
    }

    private fun key(profile: PhoneActivityProfile): String = "dashboard_${profile.storageValue}"

    private companion object {
        const val KEY_SHOW_MODE = "dashboard_show"
    }
}
