package com.glancemap.glancemapcompanionapp.routes

import com.glancemap.glancemapcompanionapp.hike.PHONE_HIKE_COLD_ALERT_CELSIUS
import com.glancemap.glancemapcompanionapp.hike.PHONE_HIKE_GUST_ALERT_KMH
import com.glancemap.glancemapcompanionapp.hike.PhoneHikeCondition
import com.glancemap.glancemapcompanionapp.hike.phoneHikeCondition
import com.glancemap.glancemapcompanionapp.weather.WeatherHourlyOutlook
import java.time.LocalDateTime
import java.time.LocalTime

/**
 * One day's forecast folded into the day sheet's single weather line: the worst condition, the temperature range,
 * the highest rain chance and gust, and at most one warning. It reads the samples the Trip tab already loaded
 * (points along the day at their planned times, or the stay of a day off), so it makes no request.
 */
internal data class TripDayWeatherSummary(
    val condition: PhoneHikeCondition?,
    val minimumCelsius: Double?,
    val maximumCelsius: Double?,
    val rainPercent: Double?,
    val gustKilometersPerHour: Double?,
    val warning: TripDayWeatherWarning?,
    /** When the oldest of the forecasts was fetched. */
    val fetchedAtEpochMillis: Long,
    /** True when an older saved forecast stands in for one that could not be loaded. */
    val stale: Boolean,
)

/** The one warning the line has room for, the most serious first: wet weather, then strong gusts, then cold. */
internal sealed interface TripDayWeatherWarning {
    data class Wet(
        val condition: PhoneHikeCondition,
        val from: LocalTime,
    ) : TripDayWeatherWarning

    data class Gusts(
        val kilometersPerHour: Double,
    ) : TripDayWeatherWarning

    data class Cold(
        val feelsLikeCelsius: Double,
    ) : TripDayWeatherWarning
}

/**
 * The line's numbers from the day's hours, each from the point the hiker is expected nearest to then (the same
 * hours as [tripDayWeatherHours]), else from the samples' planned-time outlooks, or from the day's daily outlook
 * when no start time
 * places them (a day off, or no planned start). Warnings use the same thresholds as the Activity's warnings card,
 * and only planned-time outlooks, since a daily figure has no time. Null before any forecast is loaded.
 */
internal fun tripDayWeatherSummary(weather: TripDayWeatherUiState?): TripDayWeatherSummary? {
    val samples = weather?.samples?.filter { it.forecast != null }.orEmpty()
    val fetchedAt = samples.mapNotNull { it.forecast?.fetchedAtEpochMillis }.minOrNull() ?: return null
    val hourly =
        tripDayWeatherHours(weather).ifEmpty {
            samples.mapNotNull { it.scheduledOutlook }.sortedBy { it.timeIso8601 }
        }
    val daily = samples.firstNotNullOfOrNull { it.dailyOutlook }
    val temperatures = hourly.mapNotNull { it.temperatureCelsius }
    val gust = hourly.mapNotNull { it.windGustKilometersPerHour }.maxOrNull() ?: daily?.windGustKilometersPerHour
    return TripDayWeatherSummary(
        condition = worstCondition(hourly) ?: phoneHikeCondition(daily?.weatherCode),
        minimumCelsius = temperatures.minOrNull() ?: daily?.minimumTemperatureCelsius,
        maximumCelsius = temperatures.maxOrNull() ?: daily?.maximumTemperatureCelsius,
        rainPercent =
            hourly.mapNotNull { it.precipitationProbabilityPercent }.maxOrNull()
                ?: daily?.precipitationProbabilityPercent,
        gustKilometersPerHour = gust,
        warning = dayWarning(hourly),
        fetchedAtEpochMillis = fetchedAt,
        stale = samples.any { it.isStale },
    )
}

private fun worstCondition(hourly: List<WeatherHourlyOutlook>): PhoneHikeCondition? {
    val conditions = hourly.mapNotNull { phoneHikeCondition(it.weatherCode) }
    return conditions.maxByOrNull(CONDITION_SEVERITY::indexOf)
}

/** The first wet outlook with its time, else gusts at the alert level, else a feels-like at or below freezing. */
private fun dayWarning(hourly: List<WeatherHourlyOutlook>): TripDayWeatherWarning? {
    val gust = hourly.mapNotNull { it.windGustKilometersPerHour }.maxOrNull()
    val feelsLike = hourly.mapNotNull { it.apparentTemperatureCelsius }.minOrNull()
    return hourly.firstNotNullOfOrNull(::wetWarning)
        ?: gust?.takeIf { it >= PHONE_HIKE_GUST_ALERT_KMH }?.let(TripDayWeatherWarning::Gusts)
        ?: feelsLike?.takeIf { it <= PHONE_HIKE_COLD_ALERT_CELSIUS }?.let(TripDayWeatherWarning::Cold)
}

private fun wetWarning(outlook: WeatherHourlyOutlook): TripDayWeatherWarning.Wet? {
    val condition = phoneHikeCondition(outlook.weatherCode)?.takeIf { it in WET_CONDITIONS } ?: return null
    val time = outlook.timeIso8601?.let { runCatching { LocalDateTime.parse(it).toLocalTime() }.getOrNull() }
    return time?.let { TripDayWeatherWarning.Wet(condition, it) }
}

private val WET_CONDITIONS = setOf(PhoneHikeCondition.RAIN, PhoneHikeCondition.SNOW, PhoneHikeCondition.STORM)

/** Mildest first, so the line's icon shows the worst weather of the day. */
private val CONDITION_SEVERITY =
    listOf(
        PhoneHikeCondition.CLEAR,
        PhoneHikeCondition.CLOUDY,
        PhoneHikeCondition.RAIN,
        PhoneHikeCondition.SNOW,
        PhoneHikeCondition.STORM,
    )
