package com.glancemap.glancemapcompanionapp.activehike

import android.content.Context
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.measure.formatPhoneMapElevation
import com.glancemap.glancemapcompanionapp.map.recording.ActivityMetricFormatter
import com.glancemap.glancemapcompanionapp.map.recording.PhoneActivityMetric
import com.glancemap.shared.transfer.ActiveHikeSnapshot

/** Distance over active time, both as reported by the watch. */
internal fun ActiveHikeSnapshot.averageSpeedMps(): Double? {
    val seconds = activeDurationSeconds?.takeIf { it > 0L } ?: return null
    return distanceFromStartMeters?.div(seconds)
}

internal fun watchRecordingMetrics(
    context: Context,
    snapshot: ActiveHikeSnapshot,
    isMetric: Boolean,
): List<PhoneActivityMetric> {
    val format = ActivityMetricFormatter(context, isMetric)
    val averageSpeed = snapshot.averageSpeedMps()
    return listOf(
        PhoneActivityMetric(R.string.activity_distance, format.distance(snapshot.distanceFromStartMeters)),
        PhoneActivityMetric(
            R.string.activity_active_time,
            format.duration(snapshot.activeDurationSeconds?.toDouble()),
        ),
        PhoneActivityMetric(R.string.live_hike_speed, format.speed(snapshot.currentSpeedMetersPerSecond)),
        PhoneActivityMetric(R.string.activity_average_speed, format.speed(averageSpeed)),
        PhoneActivityMetric(
            R.string.live_hike_altitude,
            snapshot.currentAltitudeMeters?.let { formatPhoneMapElevation(it, isMetric) } ?: "—",
        ),
        PhoneActivityMetric(R.string.activity_average_pace, format.pace(averageSpeed)),
    )
}

internal fun watchRouteMetrics(
    context: Context,
    snapshot: ActiveHikeSnapshot,
    isMetric: Boolean,
): List<PhoneActivityMetric> {
    val format = ActivityMetricFormatter(context, isMetric)
    val eta = snapshot.estimatedRemainingSeconds?.let { snapshot.recordedAtEpochMillis + it * 1_000L }
    return listOf(
        PhoneActivityMetric(R.string.live_hike_done, format.distance(snapshot.distanceFromStartMeters)),
        PhoneActivityMetric(R.string.live_hike_left, format.distance(snapshot.distanceRemainingMeters)),
        PhoneActivityMetric(
            R.string.live_hike_time_left,
            format.duration(snapshot.estimatedRemainingSeconds?.toDouble()),
        ),
        PhoneActivityMetric(R.string.map_route_analyzer_eta_header, eta?.toLiveTimeText() ?: "—"),
        PhoneActivityMetric(R.string.live_hike_climb_left, format.elevation(snapshot.remainingAscentMeters)),
        PhoneActivityMetric(R.string.live_hike_descent_left, format.elevation(snapshot.remainingDescentMeters)),
    )
}
