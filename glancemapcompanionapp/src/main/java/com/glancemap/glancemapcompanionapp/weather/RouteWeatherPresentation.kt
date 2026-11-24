package com.glancemap.glancemapcompanionapp.weather

import com.glancemap.glancemapcompanionapp.routes.RouteWeatherUiState
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit

private const val WEATHER_HOURS_AHEAD = 24
private const val LOW_VISIBILITY_METERS = 5_000.0
private const val NOTABLE_RAIN_CHANCE_PERCENT = 10.0

/** What the History dialog can do: open one saved forecast, or delete them all. */
internal data class WeatherHistoryActions(
    val onOpen: (WeatherForecast) -> Unit = {},
    val onClear: () -> Unit = {},
)

internal data class RouteWeatherScreenState(
    val routeName: String?,
    val isPreparingRoute: Boolean,
    val weather: RouteWeatherUiState,
    val isRoute: Boolean = true,
    val isLocating: Boolean = false,
    val isSavedSnapshot: Boolean = false,
    val savedForecasts: List<WeatherForecast> = emptyList(),
)

internal fun weatherTime(value: String?): LocalDateTime? =
    value?.let {
        runCatching { LocalDateTime.parse(it) }.getOrNull()
    }

internal fun weatherDate(value: String?): LocalDate? = value?.let { runCatching { LocalDate.parse(it) }.getOrNull() }

internal fun WeatherForecast.localWeatherTime(epochMillis: Long): LocalDateTime =
    Instant
        .ofEpochMilli(epochMillis)
        .atZone(
            timeZoneId?.let { runCatching { ZoneId.of(it) }.getOrNull() } ?: ZoneId.systemDefault(),
        ).toLocalDateTime()

/** Open-Meteo's full hourly series starts at midnight; match by time rather than array index. */
internal fun WeatherForecast.currentWeatherHour(now: LocalDateTime): WeatherHourlyOutlook? =
    hourly.firstOrNull {
        weatherTime(it.timeIso8601) ==
            now.withMinute(0).withSecond(0).withNano(0)
    }

/** The hours after the current one, crossing midnight, so the strip always looks ahead. */
internal fun WeatherForecast.weatherHoursAhead(
    now: LocalDateTime,
    count: Int = WEATHER_HOURS_AHEAD,
): List<WeatherHourlyOutlook> {
    val currentHour = now.truncatedTo(ChronoUnit.HOURS)
    return timedHours()
        .filter { (time, _) -> time.isAfter(currentHour) }
        .sortedBy { (time, _) -> time }
        .take(count)
        .map { (_, hour) -> hour }
}

internal data class RouteWeatherSelection(
    val current: WeatherCurrentConditions?,
    val hour: WeatherHourlyOutlook?,
) {
    val temperature get() = if (current != null) current.temperatureCelsius else hour?.temperatureCelsius
    val code get() = if (current != null) current.weatherCode else hour?.weatherCode
    val rainChance get() = hour?.precipitationProbabilityPercent
    val wind get() = if (current != null) current.windSpeedKilometersPerHour else hour?.windSpeedKilometersPerHour
    val gusts get() = if (current != null) current.windGustKilometersPerHour else hour?.windGustKilometersPerHour
    val freezingLevel get() = hour?.freezingLevelHeightMeters
    val visibility get() = hour?.visibilityMeters
}

/** A chosen hour shows only that hour; otherwise current conditions plus their matching hour. */
internal fun WeatherForecast.weatherSelection(
    hour: String?,
    now: LocalDateTime,
): RouteWeatherSelection {
    val selectedHour = hour?.let { time -> hourly.firstOrNull { it.timeIso8601 == time } }
    return if (selectedHour != null) {
        RouteWeatherSelection(current = null, hour = selectedHour)
    } else {
        RouteWeatherSelection(current = current, hour = currentWeatherHour(now))
    }
}

/** Visibility is only called out when it is low enough to matter on the trail. */
internal fun isLowWeatherVisibility(visibilityMeters: Double?): Boolean {
    val meters = visibilityMeters ?: return false
    return meters.isFinite() && meters < LOW_VISIBILITY_METERS
}

/** Rain chance is only shown when it is worth noticing. */
internal fun isNotableRainChance(percent: Double?): Boolean {
    val chance = percent ?: return false
    return chance.isFinite() && chance >= NOTABLE_RAIN_CHANCE_PERCENT
}

internal fun WeatherForecast.timedHours(): List<Pair<LocalDateTime, WeatherHourlyOutlook>> {
    val timed = hourly.mapNotNull { hour -> weatherTime(hour.timeIso8601)?.let { time -> time to hour } }
    return timed
}

/** Report a material increase only when both probabilities are present in this day's data. */
internal fun rainIncreaseHour(hours: List<WeatherHourlyOutlook>): WeatherHourlyOutlook? {
    val known = hours.filter { it.precipitationProbabilityPercent != null && weatherTime(it.timeIso8601) != null }
    val baseline = known.firstOrNull()?.precipitationProbabilityPercent ?: return null
    return known.drop(1).firstOrNull { (it.precipitationProbabilityPercent ?: 0.0) >= baseline + 20.0 }
}
