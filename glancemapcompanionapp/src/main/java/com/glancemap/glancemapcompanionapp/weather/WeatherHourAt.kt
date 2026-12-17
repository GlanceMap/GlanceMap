package com.glancemap.glancemapcompanionapp.weather

import kotlin.math.abs

/** The nearest forecast hour is used up to this far from the moment asked for. */
private const val NEAREST_HOUR_MAX_SECONDS = 90L * 60L

private const val HOUR_SECONDS = 3600L

/** The standard fall in temperature with height, the one Open-Meteo uses for its own elevation correction. */
internal const val WEATHER_LAPSE_RATE_CELSIUS_PER_METER = 0.0065

/**
 * The forecast for one moment, from hourly values stamped [epochSeconds] each, in any order.
 *
 * Open-Meteo stamps two kinds of hourly value. Temperature, wind speed, cloud, visibility, the freezing level and
 * the 700 hPa values are what the model gives at that time, so the nearest stamp within 90 minutes is used for them.
 * Rain, snowfall, rain chance, gusts and the weather code describe the hour before their stamp: the 14:00 value is
 * the rain from 13:00 to 14:00. For a hiker there at 13:20, those come from the 14:00 hour, the one the moment falls
 * in, not from 13:00, which would be the hour before. Past the last hour, the nearest hour's values stand.
 */
internal fun <T> weatherOutlookAt(
    hours: List<T>,
    atEpochSeconds: Long,
    epochSeconds: (T) -> Long,
    outlook: (T) -> WeatherHourlyOutlook,
): WeatherHourlyOutlook? {
    val nearest =
        hours
            .minByOrNull { abs(epochSeconds(it) - atEpochSeconds) }
            ?.takeIf { abs(epochSeconds(it) - atEpochSeconds) <= NEAREST_HOUR_MAX_SECONDS }
            ?.let(outlook)
            ?: return null
    val within =
        hours
            .filter { epochSeconds(it) - atEpochSeconds in 1..HOUR_SECONDS }
            .minByOrNull(epochSeconds)
            ?.let(outlook)
    return within?.let(nearest::withHourBefore) ?: nearest
}

/** [this] moment's values, with those that describe the hour before their stamp taken from [hour]. */
private fun WeatherHourlyOutlook.withHourBefore(hour: WeatherHourlyOutlook): WeatherHourlyOutlook =
    copy(
        precipitationProbabilityPercent = hour.precipitationProbabilityPercent,
        precipitationMillimeters = hour.precipitationMillimeters,
        snowfallCentimeters = hour.snowfallCentimeters,
        windGustKilometersPerHour = hour.windGustKilometersPerHour,
        weatherCode = hour.weatherCode,
    )

/** Forecast detail is hourly up to this many days ahead, ... */
private const val HOURLY_DETAIL_DAYS = 2L

/** ... then 3-hourly up to this many days ahead, and 6-hourly beyond. */
private const val THREE_HOURLY_DETAIL_DAYS = 5L

/**
 * How many hours apart to show forecast detail for a day [leadDays] ahead. Forecasts lose skill with lead time, and
 * beyond about day 4 the global models behind them only step every 3 to 6 hours, so hourly values there would look
 * more precise than they are. Mountain forecasters do the same: hourly for the next two days, then blocks.
 */
internal fun weatherDetailStepHours(leadDays: Long): Int =
    when {
        leadDays < HOURLY_DETAIL_DAYS -> 1
        leadDays < THREE_HOURLY_DETAIL_DAYS -> 3
        else -> 6
    }
