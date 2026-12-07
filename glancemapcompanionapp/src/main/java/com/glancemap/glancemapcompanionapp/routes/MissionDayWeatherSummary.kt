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
 * the highest rain chance and gust, and at most one warning. It reads the samples the Mission tab already loaded
 * (start, midpoint and finish at their planned times, or the stay of a day off), so it makes no request.
 */
internal data class MissionDayWeatherSummary(
    val condition: PhoneHikeCondition?,
    val minimumCelsius: Double?,
    val maximumCelsius: Double?,
    val rainPercent: Double?,
    val gustKilometersPerHour: Double?,
    val warning: MissionDayWeatherWarning?,
    /** When the oldest of the forecasts was fetched. */
    val fetchedAtEpochMillis: Long,
    /** True when an older saved forecast stands in for one that could not be loaded. */
    val stale: Boolean,
)

/** The one warning the line has room for, the most serious first: wet weather, then strong gusts, then cold. */
internal sealed interface MissionDayWeatherWarning {
    data class Wet(
        val condition: PhoneHikeCondition,
        val from: LocalTime,
    ) : MissionDayWeatherWarning

    data class Gusts(
        val kilometersPerHour: Double,
    ) : MissionDayWeatherWarning

    data class Cold(
        val feelsLikeCelsius: Double,
    ) : MissionDayWeatherWarning
}

/**
 * The line's numbers from the samples' planned-time outlooks, or from the day's daily outlook when no start time
 * places them (a day off, or no planned start). Warnings use the same thresholds as the Activity's warnings card,
 * and only planned-time outlooks, since a daily figure has no time. Null before any forecast is loaded.
 */
internal fun missionDayWeatherSummary(weather: MissionDayWeatherUiState?): MissionDayWeatherSummary? {
    val samples = weather?.samples?.filter { it.forecast != null }.orEmpty()
    val fetchedAt = samples.mapNotNull { it.forecast?.fetchedAtEpochMillis }.minOrNull() ?: return null
    val hourly = samples.mapNotNull { it.scheduledOutlook }.sortedBy { it.timeIso8601 }
    val daily = samples.firstNotNullOfOrNull { it.dailyOutlook }
    val temperatures = hourly.mapNotNull { it.temperatureCelsius }
    val gust = hourly.mapNotNull { it.windGustKilometersPerHour }.maxOrNull() ?: daily?.windGustKilometersPerHour
    return MissionDayWeatherSummary(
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
private fun dayWarning(hourly: List<WeatherHourlyOutlook>): MissionDayWeatherWarning? {
    val gust = hourly.mapNotNull { it.windGustKilometersPerHour }.maxOrNull()
    val feelsLike = hourly.mapNotNull { it.apparentTemperatureCelsius }.minOrNull()
    return hourly.firstNotNullOfOrNull(::wetWarning)
        ?: gust?.takeIf { it >= PHONE_HIKE_GUST_ALERT_KMH }?.let(MissionDayWeatherWarning::Gusts)
        ?: feelsLike?.takeIf { it <= PHONE_HIKE_COLD_ALERT_CELSIUS }?.let(MissionDayWeatherWarning::Cold)
}

private fun wetWarning(outlook: WeatherHourlyOutlook): MissionDayWeatherWarning.Wet? {
    val condition = phoneHikeCondition(outlook.weatherCode)?.takeIf { it in WET_CONDITIONS } ?: return null
    val time = outlook.timeIso8601?.let { runCatching { LocalDateTime.parse(it).toLocalTime() }.getOrNull() }
    return time?.let { MissionDayWeatherWarning.Wet(condition, it) }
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
