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

/** Metrics added after the first dashboard release; they are opt-in so default pages do not change. */
private val optionalPhoneDashboardMetrics =
    setOf(
        PhoneDashboardMetric.CURRENT_ELEVATION,
        PhoneDashboardMetric.CURRENT_SPEED,
        PhoneDashboardMetric.CURRENT_PACE,
        PhoneDashboardMetric.BAROMETRIC_PRESSURE,
    )

internal fun encodePhoneDashboardPages(
    pages: List<List<String>>,
): String = pages.joinToString(";") { it.joinToString(",") }

internal fun decodePhoneDashboardPages(value: String): List<List<String>>? {
    val pages = value.split(';').map { it.split(',') }
    val known = PhoneDashboardMetric.entries.map { it.name }.toSet()
    return pages.takeIf { it.size in 1..5 && it.all { page -> page.size in 1..4 && page.all(known::contains) } }
}

internal fun addPhoneDashboardPage(pages: List<List<String>>): List<List<String>> {
    if (pages.size >= 5) return pages
    return pages + listOf(listOf("DISTANCE", "ACTIVE_TIME", "ASCENT", "DESCENT"))
}

internal fun removePhoneDashboardPage(
    pages: List<List<String>>,
    index: Int,
): List<List<String>> = pages.filterIndexed { i, _ -> pages.size <= 1 || index !in pages.indices || i != index }

internal fun visiblePhoneDashboardPages(
    pages: List<List<String>>,
    index: Int,
): List<List<String>> = if (index in pages.indices) listOf(pages[index]) else pages

/** Defaults follow the existing phone live statistics grid, including its bike-specific order. */
internal fun defaultPhoneDashboardPages(profile: PhoneActivityProfile): List<List<String>> {
    val names =
        if (profile == PhoneActivityProfile.BIKE) {
            listOf(
                "DISTANCE",
                "TOTAL_CALORIES",
                "ACTIVE_CALORIES",
                "RESTING_CALORIES",
                "ACTIVE_TIME",
                "TOTAL_TIME",
                "ASCENT",
                "DESCENT",
                "AVERAGE_HR",
                "MAX_HR",
                "AVERAGE_SPEED",
                "MAX_SPEED",
                "AVERAGE_PACE",
                "BEST_PACE",
                "AVERAGE_CADENCE",
            )
        } else {
            PhoneDashboardMetric.entries.filterNot { it in optionalPhoneDashboardMetrics }.map { it.name }
        }
    return names.chunked(4)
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

    private fun key(profile: PhoneActivityProfile): String = "dashboard_${profile.storageValue}"
}
