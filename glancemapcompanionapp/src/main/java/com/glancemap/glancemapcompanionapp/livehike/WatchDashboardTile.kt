package com.glancemap.glancemapcompanionapp.livehike

import android.content.Context
import androidx.annotation.StringRes
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.measure.formatPhoneMapElevation
import com.glancemap.glancemapcompanionapp.map.recording.ActivityMetricFormatter
import com.glancemap.glancemapcompanionapp.map.settings.PhoneActivityProfile
import com.glancemap.shared.transfer.ActiveHikeDashboard
import com.glancemap.shared.transfer.ActiveHikeMetricValue
import com.glancemap.shared.transfer.ActiveHikeRecordingState
import com.glancemap.shared.transfer.ActiveHikeSnapshot
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/** One tile of a watch dashboard page, formatted in the phone's units and language. */
internal data class WatchDashboardTile(
    @param:StringRes val label: Int,
    val value: String,
    val bluetooth: Boolean = false,
)

private const val NO_VALUE = "—"

/**
 * Every recording metric the watch reports, as pages of tiles: see [liveRecordingMetricPages]. Ids the
 * phone does not know (from a newer watch app) are left out.
 */
internal fun watchRecordingPages(
    context: Context,
    dashboard: ActiveHikeDashboard,
    values: Map<String, ActiveHikeMetricValue>,
    isMetric: Boolean,
    keptIds: Set<String>,
): List<List<WatchDashboardTile>> {
    val bike = dashboard.activityProfile == PhoneActivityProfile.BIKE.storageValue
    val format = WatchTileFormat(context, isMetric, bike)
    return dashboardPages(liveRecordingMetricPages(dashboard.recordingPages, values, keptIds)) { id ->
        format.recordingTile(id, values[id])
    }
}

/** The recording metric ids the phone has a tile for, in the order extra metrics are listed. */
internal val PHONE_RECORDING_METRIC_IDS =
    listOf(
        "distance",
        "total_time",
        "duration",
        "elevation_gain",
        "elevation_loss",
        "current_elevation",
        "current_speed",
        "average_speed",
        "max_speed",
        "current_pace",
        "average_pace",
        "max_pace",
        "heart_rate",
        "max_heart_rate",
        "steps",
        "cadence",
        "average_cadence",
        "max_cadence",
        "power",
        "average_power",
        "max_power",
        "barometric_pressure",
        "calories",
        "active_calories",
        "resting_calories",
    )

private const val LIVE_RECORDING_PAGE_SIZE = 4

/**
 * All the recording metrics to show, not only the watch dashboard's tiles: the dashboard's ids first, in
 * the watch's order (shown even without a reading, as on the watch), then every other metric the watch
 * sent a value for, now or earlier in the recording ([keptIds]), so a tile stays in place when a reading
 * lapses. An older watch sends values for its dashboard tiles only, so it shows just those.
 */
internal fun liveRecordingMetricPages(
    pages: List<List<String>>,
    values: Map<String, ActiveHikeMetricValue>,
    keptIds: Set<String> = emptySet(),
): List<List<String>> {
    val extra = PHONE_RECORDING_METRIC_IDS.filter { id -> values[id]?.value != null || id in keptIds }
    return (pages.flatten() + extra)
        .distinct()
        .filter { id -> id in PHONE_RECORDING_METRIC_IDS }
        .chunked(LIVE_RECORDING_PAGE_SIZE)
}

/** The watch's turn-by-turn dashboard pages, from the route values every snapshot carries. */
internal fun watchGuidancePages(
    context: Context,
    pages: List<List<String>>,
    snapshot: ActiveHikeSnapshot,
    isMetric: Boolean,
): List<List<WatchDashboardTile>> {
    val format = WatchTileFormat(context, isMetric, bike = false)
    return dashboardPages(pages) { id -> format.guidanceTile(id, snapshot) }
}

/** Between watch updates, durations go on counting on the phone for at most this long. */
private const val MAX_TICK_SECONDS = 60.0

/**
 * Seconds since the phone received the update, so time tiles keep counting between updates
 * instead of jumping. Capped: a watch that stopped answering must not seem to keep recording.
 */
internal fun elapsedSinceUpdateSeconds(
    receivedAtEpochMillis: Long,
    nowEpochMillis: Long,
): Double = ((nowEpochMillis - receivedAtEpochMillis) / 1_000.0).coerceIn(0.0, MAX_TICK_SECONDS)

/** Active time counts only while the recording runs; total time also counts during a pause. */
internal fun tickedRecordingValues(
    values: Map<String, ActiveHikeMetricValue>,
    recording: ActiveHikeRecordingState?,
    elapsedSeconds: Double,
): Map<String, ActiveHikeMetricValue> {
    if (recording == null || elapsedSeconds <= 0.0) return values

    fun Map<String, ActiveHikeMetricValue>.plus(id: String): Map<String, ActiveHikeMetricValue> {
        val metric = get(id)
        val seconds = metric?.value ?: return this
        return this + (id to metric.copy(value = seconds + elapsedSeconds))
    }

    val withTotal = values.plus("total_time")
    return if (recording == ActiveHikeRecordingState.RUNNING) withTotal.plus("duration") else withTotal
}

/** Keeps the watch's order; ids without a tile are skipped and pages left empty are dropped. */
internal fun <T : Any> dashboardPages(
    pages: List<List<String>>,
    tile: (String) -> T?,
): List<List<T>> = pages.map { page -> page.mapNotNull(tile) }.filter(List<T>::isNotEmpty)

private class WatchTileFormat(
    private val context: Context,
    private val isMetric: Boolean,
    private val bike: Boolean,
) {
    private val format = ActivityMetricFormatter(context, isMetric)

    @Suppress("CyclomaticComplexMethod") // One branch per watch metric id.
    fun recordingTile(
        id: String,
        metric: ActiveHikeMetricValue?,
    ): WatchDashboardTile? {
        val value = metric?.value
        val (label, text) =
            when (id) {
                "distance" -> R.string.activity_distance to format.distance(value)
                "total_time" -> R.string.activity_total_time to format.duration(value)
                "duration" -> R.string.activity_active_time to format.duration(value)
                "elevation_gain" -> R.string.activity_ascent to format.elevation(value)
                "elevation_loss" -> R.string.activity_descent to format.elevation(value)
                "current_elevation" -> R.string.live_hike_altitude to altitude(value)
                "current_speed" -> R.string.live_hike_speed to format.speed(value)
                "average_speed" -> R.string.activity_average_speed to format.speed(value)
                "max_speed" -> R.string.activity_max_speed to format.speed(value)
                "current_pace" -> R.string.live_watch_pace to format.pace(value)
                "average_pace" -> R.string.activity_average_pace to format.pace(value)
                "max_pace" -> R.string.activity_best_pace to format.pace(value)
                "heart_rate" -> R.string.live_watch_heart_rate to format.heartRate(value?.roundToInt())
                "max_heart_rate" -> R.string.activity_max_hr to format.heartRate(value?.roundToInt())
                "steps" -> R.string.activity_steps to (value?.roundToLong()?.toString() ?: NO_VALUE)
                "cadence" -> R.string.live_watch_cadence to cadence(value)
                "average_cadence" -> R.string.activity_average_cadence to cadence(value)
                "max_cadence" -> R.string.activity_max_cadence to cadence(value)
                "power" -> R.string.live_watch_power to format.power(value?.roundToInt())
                "average_power" -> R.string.activity_average_power to format.power(value?.roundToInt())
                "max_power" -> R.string.activity_max_power to format.power(value?.roundToInt())
                "barometric_pressure" -> R.string.live_watch_pressure to pressure(value)
                "calories" -> R.string.activity_total_calories to format.calories(value)
                "active_calories" -> R.string.activity_active_calories to format.calories(value)
                "resting_calories" -> R.string.activity_resting_calories to format.calories(value)
                else -> return null
            }
        return WatchDashboardTile(label, text, bluetooth = metric?.bluetooth == true && text != NO_VALUE)
    }

    fun guidanceTile(
        id: String,
        snapshot: ActiveHikeSnapshot,
    ): WatchDashboardTile? {
        val (label, text) =
            with(snapshot) {
                when (id) {
                    "remaining_distance" -> R.string.live_hike_left to format.distance(distanceRemainingMeters)
                    "remaining_ascent" -> R.string.live_hike_climb_left to format.elevation(remainingAscentMeters)
                    "remaining_descent" -> R.string.live_hike_descent_left to format.elevation(remainingDescentMeters)
                    "eta" -> R.string.map_route_analyzer_eta_header to eta()
                    "remaining_time" ->
                        R.string.live_hike_time_left to format.duration(estimatedRemainingSeconds?.toDouble())
                    "progress" -> R.string.live_watch_progress to progress(progressFraction)
                    "distance_covered" -> R.string.live_hike_done to format.distance(distanceFromStartMeters)
                    "current_altitude" -> R.string.live_hike_altitude to altitude(currentAltitudeMeters)
                    else -> return null
                }
            }
        return WatchDashboardTile(label, text)
    }

    /** Altitude can be below sea level, which the activity formatter treats as no value. */
    private fun altitude(meters: Double?): String {
        val altitude = meters?.takeIf(Double::isFinite) ?: return NO_VALUE
        return formatPhoneMapElevation(altitude, isMetric)
    }

    /** A bike's cadence is pedal revolutions, as on the watch. */
    private fun cadence(value: Double?): String {
        val cadence = value?.roundToInt()?.takeIf { it > 0 } ?: return NO_VALUE
        return if (bike) context.getString(R.string.live_watch_unit_rpm, cadence) else format.cadence(cadence)
    }

    private fun pressure(hpa: Double?): String {
        val pressure = hpa?.takeIf { it.isFinite() && it > 0.0 } ?: return NO_VALUE
        return context.getString(R.string.live_watch_unit_hpa, pressure)
    }

    private fun progress(fraction: Double?): String {
        val percent = fraction?.let { (it * 100).roundToInt() } ?: return NO_VALUE
        return context.getString(R.string.live_watch_unit_percent, percent)
    }

    private fun ActiveHikeSnapshot.eta(): String {
        val seconds = estimatedRemainingSeconds ?: return NO_VALUE
        return (recordedAtEpochMillis + seconds * 1_000L).toLiveTimeText()
    }
}
