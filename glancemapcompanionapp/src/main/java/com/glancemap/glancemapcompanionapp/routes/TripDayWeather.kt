@file:Suppress("MaxLineLength", "ReturnCount")

package com.glancemap.glancemapcompanionapp.routes

import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.weather.OpenMeteoWeatherForecastProvider
import com.glancemap.glancemapcompanionapp.weather.WeatherDailyOutlook
import com.glancemap.glancemapcompanionapp.weather.WeatherForecast
import com.glancemap.glancemapcompanionapp.weather.WeatherForecastLocation
import com.glancemap.glancemapcompanionapp.weather.WeatherHourlyOutlook
import com.glancemap.shared.transfer.ActiveHikeSnapshot
import com.glancemap.trailcore.profile.windowFromDistance
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToLong

/** Where a weather sample sits: the day's start and finish, points along the way between them, or a day off's stay. */
enum class TripDayWeatherSamplePosition(
    val label: String,
) {
    STAY("Stay"),
    START("Start"),
    ALONG("On the way"),
    FINISH("Finish"),
}

data class TripDayWeatherSampleTarget(
    val position: TripDayWeatherSamplePosition,
    val distanceFromDayStartMeters: Double,
    val plannedOffsetSeconds: Long,
    val location: WeatherForecastLocation,
)

data class TripDayWeatherSampleUi(
    val target: TripDayWeatherSampleTarget,
    val forecast: WeatherForecast? = null,
    val dailyOutlook: WeatherDailyOutlook? = null,
    val scheduledOutlook: WeatherHourlyOutlook? = null,
    val scheduledTimeIso8601: String? = null,
    val isCached: Boolean = false,
    val isStale: Boolean = false,
    val savedSnapshotCount: Int = 0,
    val message: String? = null,
)

data class TripDayWeatherUiState(
    val plannedDate: String? = null,
    val plannedStartTime: String? = null,
    val planKey: String? = null,
    val isLoading: Boolean = false,
    val samples: List<TripDayWeatherSampleUi> = emptyList(),
    val message: String? = null,
)

/** Prepared Trip Plan weather that can be safely shown for the matching watch route. */
data class LiveHikeWeatherContext(
    val dayName: String,
    val plannedDate: String?,
    val plannedStartTime: String?,
    val samples: List<TripDayWeatherSampleUi>,
    val isLoading: Boolean,
    val message: String?,
)

fun TripPlanDayUi.matchesActiveHike(snapshot: ActiveHikeSnapshot): Boolean {
    val activeFileName = snapshot.routeId?.substringAfterLast('/')?.substringAfterLast('\\')
    val isTripDayExport = activeFileName == "trip-day-${day.id}.gpx"
    val isOriginalRoute = activeFileName == route.storedFileName
    val expectedDayTitle = "${route.displayName} — Day ${day.dayNumber}"
    val isMatchingTitle =
        snapshot.routeTitle?.trim()?.let { title ->
            title.equals(route.displayName.trim(), ignoreCase = true) ||
                title.equals(route.metadataTitle?.trim(), ignoreCase = true) ||
                title.equals(expectedDayTitle, ignoreCase = true)
        } == true
    return isTripDayExport || isOriginalRoute || isMatchingTitle
}

fun TripPlanDayUi.liveHikeWeatherContext(weather: TripDayWeatherUiState?): LiveHikeWeatherContext =
    LiveHikeWeatherContext(
        dayName = day.name ?: route.displayName,
        plannedDate = day.plannedDate,
        plannedStartTime = day.plannedStartTime,
        samples = weather?.samples.orEmpty(),
        isLoading = weather?.isLoading == true,
        message = weather?.message,
    )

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

fun TripDayWeatherSampleTarget.plannedDateTime(day: TripPlanDay): LocalDateTime? = day.plannedStartDateTime()?.plusSeconds(plannedOffsetSeconds)

fun WeatherForecast.hourlyOutlookNear(plannedDateTime: LocalDateTime): WeatherHourlyOutlook? =
    hourly
        .mapNotNull { outlook ->
            outlook.timeIso8601
                ?.let { time -> runCatching { LocalDateTime.parse(time) }.getOrNull() }
                ?.let { time -> outlook to abs(Duration.between(time, plannedDateTime).seconds) }
        }.minByOrNull { (_, differenceSeconds) -> differenceSeconds }
        ?.takeIf { (_, differenceSeconds) -> differenceSeconds <= MAX_HOURLY_MATCH_DIFFERENCE_SECONDS }
        ?.first

private fun TripPlanDay.plannedStartDateTime(): LocalDateTime? {
    val date = plannedDate?.let { value -> runCatching { LocalDate.parse(value) }.getOrNull() } ?: return null
    val time = plannedStartTime?.let { value -> runCatching { LocalTime.parse(value) }.getOrNull() } ?: return null
    return LocalDateTime.of(date, time)
}

private const val MAX_HOURLY_MATCH_DIFFERENCE_SECONDS = 90L * 60L
private const val SECONDS_PER_MINUTE = 60.0
private const val METERS_PER_KILOMETER = 1_000.0
private const val TRIP_WEATHER_SAMPLE_SPACING_SECONDS = 90.0 * 60.0
private const val MIN_TRIP_WEATHER_SAMPLES = 2
private const val MAX_TRIP_WEATHER_SAMPLES = 6

internal fun TripDayWeatherSamplePosition.labelResource(): Int =
    when (this) {
        TripDayWeatherSamplePosition.STAY -> R.string.trip_weather_stay
        TripDayWeatherSamplePosition.START -> R.string.trip_weather_start
        TripDayWeatherSamplePosition.ALONG -> R.string.trip_weather_along
        TripDayWeatherSamplePosition.FINISH -> R.string.trip_weather_finish
    }

internal fun TripPlanDay.forecastTooFarAhead(today: LocalDate = LocalDate.now()): Boolean =
    plannedDate?.let { date ->
        val lastDay = today.plusDays((OpenMeteoWeatherForecastProvider.FORECAST_DAYS - 1).toLong())
        runCatching { LocalDate.parse(date).isAfter(lastDay) }.getOrDefault(false)
    } == true

internal fun TripPlanDay.hasForecastDate(): Boolean = plannedDate != null && !forecastTooFarAhead()
