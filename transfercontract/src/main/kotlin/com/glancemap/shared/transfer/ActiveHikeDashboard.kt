package com.glancemap.shared.transfer

/**
 * The watch's own dashboard pages, so the phone can show the same tiles in the same order.
 *
 * Pages hold metric ids exactly as the watch stores them (recording and turn-by-turn ids do not
 * overlap). Recording values are raw measurements in SI units: metres, seconds, metres per second
 * (pace ids carry the speed they are derived from), bpm, steps, steps or revolutions per minute,
 * watts, hPa and kcal. Turn-by-turn values come from the snapshot's own route fields. A null value
 * means the watch shows "--" for that tile. Unknown ids are skipped by the phone.
 */
data class ActiveHikeDashboard(
    /** The recording's activity profile as the watch stores it, such as HIKE or BIKE. */
    val activityProfile: String?,
    /** Set while a recording runs, also during turn-by-turn navigation. */
    val recording: ActiveHikeRecordingState?,
    val recordingPages: List<List<String>>,
    val guidancePages: List<List<String>>,
    val recordingValues: Map<String, ActiveHikeMetricValue> = emptyMap(),
) {
    init {
        require(activityProfile == null || PROFILE_PATTERN.matches(activityProfile))
        requirePages(recordingPages)
        requirePages(guidancePages)
        require(recordingValues.keys.all(METRIC_ID_PATTERN::matches))
    }
}

enum class ActiveHikeRecordingState {
    RUNNING,
    PAUSED,
}

data class ActiveHikeMetricValue(
    val value: Double?,
    /** The watch shows this value with its Bluetooth sensor mark. */
    val bluetooth: Boolean = false,
) {
    init {
        require(value == null || value.isFinite())
    }
}

/** Extra snapshot lines; older phones ignore unknown keys, so the wire version does not change. */
internal object ActiveHikeDashboardCodec {
    private const val KEY_PROFILE = "dash_profile"
    private const val KEY_RECORDING = "dash_recording"
    private const val KEY_RECORDING_PAGES = "dash_rec_pages"
    private const val KEY_GUIDANCE_PAGES = "dash_tbt_pages"
    private const val KEY_VALUES = "dash_values"

    fun encode(dashboard: ActiveHikeDashboard): List<String> =
        listOf(
            "$KEY_PROFILE=${dashboard.activityProfile.orEmpty()}",
            "$KEY_RECORDING=${dashboard.recording?.name.orEmpty()}",
            "$KEY_RECORDING_PAGES=${encodePages(dashboard.recordingPages)}",
            "$KEY_GUIDANCE_PAGES=${encodePages(dashboard.guidancePages)}",
            "$KEY_VALUES=${encodeValues(dashboard.recordingValues)}",
        )

    /** A malformed dashboard is dropped on its own, so the rest of the snapshot still shows. */
    fun decode(values: Map<String, String>): ActiveHikeDashboard? {
        if (KEY_RECORDING_PAGES !in values) return null
        return runCatching {
            ActiveHikeDashboard(
                activityProfile = values[KEY_PROFILE]?.takeIf(String::isNotEmpty),
                recording =
                    values[KEY_RECORDING]
                        ?.takeIf(String::isNotEmpty)
                        ?.let(ActiveHikeRecordingState::valueOf),
                recordingPages = decodePages(values[KEY_RECORDING_PAGES]),
                guidancePages = decodePages(values[KEY_GUIDANCE_PAGES]),
                recordingValues = decodeValues(values[KEY_VALUES]),
            )
        }.getOrNull()
    }

    private fun encodePages(pages: List<List<String>>): String = pages.joinToString(";") { it.joinToString(",") }

    private fun decodePages(raw: String?): List<List<String>> =
        raw
            ?.takeIf(String::isNotEmpty)
            ?.split(';')
            ?.map { page -> page.split(',') }
            .orEmpty()

    private fun encodeValues(values: Map<String, ActiveHikeMetricValue>): String =
        values.entries.joinToString(",") { (id, metric) ->
            "$id:${metric.value?.toString().orEmpty()}:${if (metric.bluetooth) 1 else 0}"
        }

    private fun decodeValues(raw: String?): Map<String, ActiveHikeMetricValue> =
        raw
            ?.takeIf(String::isNotEmpty)
            ?.split(',')
            ?.associate { entry ->
                val parts = entry.split(':')
                require(parts.size == VALUE_PARTS)
                val value = parts[1].takeIf(String::isNotEmpty)?.let { it.toDoubleOrNull() ?: error("Invalid value.") }
                val bluetooth =
                    when (parts[2]) {
                        "0" -> false
                        "1" -> true
                        else -> error("Invalid Bluetooth flag.")
                    }
                parts[0] to ActiveHikeMetricValue(value, bluetooth)
            }.orEmpty()

    private const val VALUE_PARTS = 3
}

private const val MAX_PAGES = 12
private const val MAX_PAGE_SIZE = 8
private val METRIC_ID_PATTERN = Regex("[a-z0-9_]{1,40}")
private val PROFILE_PATTERN = Regex("[A-Z0-9_]{1,20}")

private fun requirePages(pages: List<List<String>>) {
    require(pages.size <= MAX_PAGES)
    require(pages.all { page -> page.size in 1..MAX_PAGE_SIZE && page.all(METRIC_ID_PATTERN::matches) })
}
