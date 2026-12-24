@file:Suppress("MaxLineLength", "ReturnCount")

package com.glancemap.glancemapcompanionapp.routes

import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.weather.OpenMeteoWeatherForecastProvider
import com.glancemap.glancemapcompanionapp.weather.WeatherDailyOutlook
import com.glancemap.glancemapcompanionapp.weather.WeatherForecast
import com.glancemap.glancemapcompanionapp.weather.WeatherForecastLocation
import com.glancemap.glancemapcompanionapp.weather.WeatherHourlyOutlook
import com.glancemap.glancemapcompanionapp.weather.weatherOutlookAt
import com.glancemap.shared.transfer.ActiveHikeSnapshot
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneOffset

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

fun TripDayWeatherSampleTarget.plannedDateTime(day: TripPlanDay): LocalDateTime? = day.plannedStartDateTime()?.plusSeconds(plannedOffsetSeconds)

/** The forecast at [plannedDateTime], each value from the hour it describes (see [weatherOutlookAt]). */
fun WeatherForecast.hourlyOutlookNear(plannedDateTime: LocalDateTime): WeatherHourlyOutlook? {
    val stamped =
        hourly.mapNotNull { outlook ->
            outlook.timeIso8601
                ?.let { time -> runCatching { LocalDateTime.parse(time) }.getOrNull() }
                ?.let { time -> outlook to time.toEpochSecond(ZoneOffset.UTC) }
        }
    return weatherOutlookAt(stamped, plannedDateTime.toEpochSecond(ZoneOffset.UTC), { it.second }, { it.first })
}

private fun TripPlanDay.plannedStartDateTime(): LocalDateTime? {
    val date = plannedDate?.let { value -> runCatching { LocalDate.parse(value) }.getOrNull() } ?: return null
    val time = plannedStartTime?.let { value -> runCatching { LocalTime.parse(value) }.getOrNull() } ?: return null
    return LocalDateTime.of(date, time)
}

/** Where this forecast is: the stay's name, or how far along the day. Route points only carry an English label. */
internal fun TripDayWeatherSampleTarget.placeText(): String =
    if (position == TripDayWeatherSamplePosition.STAY) {
        location.label
    } else {
        distanceFromDayStartMeters.toTripPlanDistance()
    }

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
