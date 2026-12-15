package com.glancemap.glancemapcompanionapp.weather

import java.time.LocalDateTime

/** The same gust threshold as the Hike weather warnings. */
internal const val WEATHER_GUST_WARNING_KMH = 50.0

/** Feels-like temperatures at or below this value are warned about, as in the Hike warnings. */
internal const val WEATHER_COLD_WARNING_CELSIUS = 0.0

/** An hour counts as wet from this rain chance, or when its weather code is rain, snow or storm. */
internal const val WEATHER_WET_CHANCE_PERCENT = 50.0

/** Warnings look this many hours ahead, the current hour included. */
internal const val WEATHER_WARNING_HOURS = 12

internal sealed interface WeatherWarning {
    /** The first wet stretch: [until] is the end of its last hour. */
    data class Wet(
        val snow: Boolean,
        val from: String?,
        val until: LocalDateTime,
        val maxChancePercent: Double?,
        val millimeters: Double,
    ) : WeatherWarning

    data class Gusts(
        val kilometersPerHour: Double,
        val at: String?,
    ) : WeatherWarning

    data class Cold(
        val feelsLikeCelsius: Double,
        val at: String?,
    ) : WeatherWarning

    data class Storm(
        val level: WeatherLevel,
        val from: String?,
    ) : WeatherWarning
}

/** Warnings for the next [WEATHER_WARNING_HOURS] hours at this place, the current hour included. */
internal fun WeatherForecast.weatherWarnings(now: LocalDateTime): List<WeatherWarning> {
    val start = now.withMinute(0).withSecond(0).withNano(0)
    val hours =
        timedHours()
            .filter { (time, _) -> !time.isBefore(start) }
            .sortedBy { (time, _) -> time }
            .take(WEATHER_WARNING_HOURS)
    return listOfNotNull(
        wetWarning(hours),
        hours
            .mapNotNull { (_, hour) -> hour.windGustKilometersPerHour?.takeIf(Double::isFinite)?.let { hour to it } }
            .maxByOrNull { it.second }
            ?.takeIf { it.second >= WEATHER_GUST_WARNING_KMH }
            ?.let { (hour, gust) -> WeatherWarning.Gusts(gust, hour.timeIso8601) },
        hours
            .mapNotNull { (_, hour) -> hour.apparentTemperatureCelsius?.takeIf(Double::isFinite)?.let { hour to it } }
            .minByOrNull { it.second }
            ?.takeIf { it.second <= WEATHER_COLD_WARNING_CELSIUS }
            ?.let { (hour, feels) -> WeatherWarning.Cold(feels, hour.timeIso8601) },
        hours
            .firstOrNull { (_, hour) -> (hour.stormRisk() ?: WeatherLevel.LOW) >= WeatherLevel.MEDIUM }
            ?.let { (_, first) ->
                val worst = hours.mapNotNull { (_, hour) -> hour.stormRisk() }.max()
                WeatherWarning.Storm(worst, first.timeIso8601)
            },
    )
}

private fun wetWarning(hours: List<Pair<LocalDateTime, WeatherHourlyOutlook>>): WeatherWarning.Wet? {
    val isWet = { hour: WeatherHourlyOutlook ->
        hour.weatherCode in weatherWetCodes ||
            (hour.precipitationProbabilityPercent ?: 0.0) >= WEATHER_WET_CHANCE_PERCENT
    }
    val first = hours.indexOfFirst { isWet(it.second) }.takeIf { it >= 0 } ?: return null
    val run = hours.drop(first).takeWhile { isWet(it.second) }
    return WeatherWarning.Wet(
        snow = run.any { it.second.weatherCode in weatherSnowCodes },
        from = run.first().second.timeIso8601,
        until = run.last().first.plusHours(1),
        maxChancePercent = run.mapNotNull { it.second.precipitationProbabilityPercent }.maxOrNull(),
        millimeters = run.sumOf { it.second.precipitationMillimeters?.takeIf(Double::isFinite) ?: 0.0 },
    )
}
