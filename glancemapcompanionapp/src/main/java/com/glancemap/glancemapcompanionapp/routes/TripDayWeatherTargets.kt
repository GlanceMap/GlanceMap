package com.glancemap.glancemapcompanionapp.routes

import com.glancemap.trailcore.profile.windowFromDistance
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.roundToLong

/**
 * Samples the day where the hiker is expected about every 1.5 hours of it, at most six points, always with the
 * exact start and finish of the planned GPX day. Each point's time comes from the same climb-aware pacing that gives
 * the day's walking time, with the day's breaks spread over it in proportion, so the finish lands at the arrival
 * the sheet shows. The daily forecast is selected separately by the view model using the planned date; a planned
 * start time turns each offset into a time of day.
 */
fun RouteLibraryRouteDetails.tripDayWeatherTargets(day: TripPlanDay): List<TripDayWeatherSampleTarget> {
    val window = tripPlanBriefing(day)
    if (window.distanceMeters <= 0.0) return emptyList()
    val walkingSeconds = window.estimatedDurationSeconds
    val daySeconds = walkingSeconds + (day.breakMinutes ?: 0) * SECONDS_PER_MINUTE
    val count = tripDayWeatherSampleCount(daySeconds)
    return (0 until count).mapNotNull { index ->
        val fraction = index.toDouble() / (count - 1)
        val position =
            when (index) {
                0 -> TripDayWeatherSamplePosition.START
                count - 1 -> TripDayWeatherSamplePosition.FINISH
                else -> TripDayWeatherSamplePosition.ALONG
            }
        val distance =
            when (position) {
                TripDayWeatherSamplePosition.START -> window.startDistanceMeters
                TripDayWeatherSamplePosition.FINISH -> window.endDistanceMeters
                // Where the pacing estimate puts the hiker after this share of the day's walking.
                else ->
                    profile
                        .windowFromDistance(window.startDistanceMeters, walkingSeconds * fraction)
                        .endDistanceMeters
                        .coerceIn(window.startDistanceMeters, window.endDistanceMeters)
            }
        val fromDayStart = distance - window.startDistanceMeters
        weatherLocationAt(distance, position.sampleLabel(day.dayNumber, fromDayStart))?.let { location ->
            TripDayWeatherSampleTarget(
                position = position,
                distanceFromDayStartMeters = fromDayStart,
                plannedOffsetSeconds = (daySeconds * fraction).roundToLong(),
                location = location,
            )
        }
    }
}

/** Points for a day of [daySeconds]: one about every 1.5 hours plus the start, two to six. */
internal fun tripDayWeatherSampleCount(daySeconds: Double): Int =
    (ceil(daySeconds / TRIP_WEATHER_SAMPLE_SPACING_SECONDS).toInt() + 1)
        .coerceIn(MIN_TRIP_WEATHER_SAMPLES, MAX_TRIP_WEATHER_SAMPLES)

private fun TripDayWeatherSamplePosition.sampleLabel(
    dayNumber: Int,
    fromDayStartMeters: Double,
): String =
    if (this == TripDayWeatherSamplePosition.ALONG) {
        "Day $dayNumber at %.1f km".format(Locale.ROOT, fromDayStartMeters / METERS_PER_KILOMETER)
    } else {
        "Day $dayNumber ${label.lowercase()}"
    }

private const val SECONDS_PER_MINUTE = 60.0
private const val METERS_PER_KILOMETER = 1_000.0
private const val TRIP_WEATHER_SAMPLE_SPACING_SECONDS = 90.0 * 60.0
private const val MIN_TRIP_WEATHER_SAMPLES = 2
private const val MAX_TRIP_WEATHER_SAMPLES = 6
