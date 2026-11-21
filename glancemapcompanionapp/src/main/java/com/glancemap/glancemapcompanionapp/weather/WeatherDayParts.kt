package com.glancemap.glancemapcompanionapp.weather

import java.time.LocalDate

private const val DAY_PART_HOURS = 6L

internal enum class WeatherDayPartKind(
    val startHour: Long,
) {
    MORNING(6),
    AFTERNOON(12),
    EVENING(18),

    /** The night that follows the evening: 00:00–06:00 of the next calendar day. */
    NIGHT(24),
}

internal data class WeatherDayPart(
    val kind: WeatherDayPartKind,
    val weatherCode: Int?,
    val minimumTemperatureCelsius: Double?,
    val maximumTemperatureCelsius: Double?,
    val rainChancePercent: Double?,
)

/**
 * Splits a day into six-hour parts from the hourly series. The most severe WMO code stands for
 * the part; parts without any hourly data (end of the forecast, legacy caches) are omitted.
 */
internal fun WeatherForecast.weatherDayParts(date: LocalDate): List<WeatherDayPart> {
    val timed = timedHours()
    return WeatherDayPartKind.entries.mapNotNull { kind ->
        val from = date.atStartOfDay().plusHours(kind.startHour)
        val until = from.plusHours(DAY_PART_HOURS)
        val hours = timed.filter { (time, _) -> !time.isBefore(from) && time.isBefore(until) }.map { it.second }
        if (hours.isEmpty()) return@mapNotNull null
        val temperatures = hours.mapNotNull { it.temperatureCelsius?.takeIf(Double::isFinite) }
        WeatherDayPart(
            kind = kind,
            weatherCode = hours.mapNotNull { it.weatherCode }.maxOrNull(),
            minimumTemperatureCelsius = temperatures.minOrNull(),
            maximumTemperatureCelsius = temperatures.maxOrNull(),
            rainChancePercent =
                hours.mapNotNull { it.precipitationProbabilityPercent?.takeIf(Double::isFinite) }.maxOrNull(),
        )
    }
}
