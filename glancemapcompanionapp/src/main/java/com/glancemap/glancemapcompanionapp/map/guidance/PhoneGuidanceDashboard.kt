package com.glancemap.glancemapcompanionapp.map.guidance

import android.content.Context
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.recording.encodePhoneDashboardPages
import com.glancemap.glancemapcompanionapp.map.settings.PhoneActivityProfile
import kotlinx.coroutines.flow.MutableStateFlow

internal enum class PhoneGuidanceMetric(
    val label: Int,
) {
    REMAINING(R.string.phone_guidance_metric_remaining),
    TIME(R.string.phone_guidance_metric_time),
    ASCENT(R.string.phone_guidance_metric_ascent),
    DESCENT(R.string.phone_guidance_metric_descent),
    DISTANCE_TRAVELLED(R.string.phone_guidance_metric_travelled),
    ALTITUDE(R.string.phone_guidance_metric_altitude),
    PROGRESS(R.string.phone_guidance_metric_progress),
    ETA(R.string.phone_guidance_metric_eta),
}

internal val DEFAULT_GUIDANCE_DASHBOARD = listOf(listOf("REMAINING", "TIME", "ASCENT", "DESCENT"))

internal fun decodeGuidanceDashboardPages(value: String): List<List<String>>? {
    val pages = value.split(';').map { it.split(',') }
    val known = PhoneGuidanceMetric.entries.map { it.name }.toSet()
    return pages.takeIf { it.size in 1..5 && it.all { page -> page.size in 1..4 && page.all(known::contains) } }
}

internal fun addGuidanceDashboardPage(pages: List<List<String>>): List<List<String>> {
    if (pages.size >= 5) return pages
    return pages + DEFAULT_GUIDANCE_DASHBOARD
}

internal object PhoneGuidanceDashboardChanges {
    val revision = MutableStateFlow(0)

    fun invalidate() {
        revision.value += 1
    }
}

internal class PhoneGuidanceDashboardPreferences(
    context: Context,
) {
    private val preferences =
        context.applicationContext.getSharedPreferences("phone_guidance_feedback", Context.MODE_PRIVATE)

    /** Pages saved before hike and bike were separate apply to both until one of them is edited. */
    fun load(profile: PhoneActivityProfile): List<List<String>> {
        val saved = preferences.getString(key(profile), null) ?: preferences.getString("dashboard_pages", null)
        return saved?.let(::decodeGuidanceDashboardPages) ?: DEFAULT_GUIDANCE_DASHBOARD
    }

    fun save(
        profile: PhoneActivityProfile,
        pages: List<List<String>>,
    ) {
        val encoded = encodePhoneDashboardPages(pages)
        require(decodeGuidanceDashboardPages(encoded) != null)
        preferences.edit().putString(key(profile), encoded).apply()
        PhoneGuidanceDashboardChanges.invalidate()
    }

    private fun key(profile: PhoneActivityProfile): String = "dashboard_pages_${profile.storageValue}"
}
