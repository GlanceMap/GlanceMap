package com.glancemap.glancemapcompanionapp.map.weather

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.settings.PhoneClockFormat
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime

@StringRes
internal fun WeatherMapKind.nameRes(): Int =
    when (this) {
        WeatherMapKind.RAIN -> R.string.weather_condition_rain
        WeatherMapKind.SNOW -> R.string.weather_condition_snow
        WeatherMapKind.STORM -> R.string.weather_condition_thunderstorm
    }

@StringRes
internal fun WeatherMapCondition.nameRes(): Int {
    val level = WeatherMapLevel.entries.last { millimetersPerHour >= it.fromMillimetersPerHour || it.ordinal == 0 }
    return when (kind) {
        null -> R.string.weather_map_dry
        WeatherMapKind.STORM -> kind.nameRes()
        WeatherMapKind.SNOW ->
            when (level) {
                WeatherMapLevel.LIGHT -> R.string.weather_map_snow_light
                WeatherMapLevel.MODERATE -> kind.nameRes()
                WeatherMapLevel.HEAVY -> R.string.weather_map_snow_heavy
            }
        WeatherMapKind.RAIN ->
            when (level) {
                WeatherMapLevel.LIGHT -> R.string.weather_map_rain_light
                WeatherMapLevel.MODERATE -> kind.nameRes()
                WeatherMapLevel.HEAVY -> R.string.weather_map_rain_heavy
            }
    }
}

/**
 * The bar's first line, up to how much falls: the time on the slider and the weather then, or why there is none. With a
 * forecast it fits on one line.
 */
@Composable
internal fun weatherMapBarTitle(state: WeatherMapBarState): String {
    val known = state.condition != null && !state.outsideArea
    return when {
        known -> weatherMapPickedText(state, separator = " · ")
        state.loading && state.forecast == null -> stringResource(R.string.weather_loading)
        state.failure == WeatherMapFailure.TOO_FAR_AHEAD -> stringResource(R.string.weather_map_too_far_ahead)
        state.failure == WeatherMapFailure.AREA -> stringResource(R.string.weather_map_area_unsupported)
        state.forecast != null ->
            state.pickedTime + " · " + stringResource(R.string.weather_map_outside_area)
        else -> stringResource(R.string.route_library_weather_forecast_is_unavailable_check_your_connection)
    }
}

/** The time on the slider and the weather then, where that is known. */
@Composable
internal fun weatherMapPickedText(
    state: WeatherMapBarState,
    separator: String,
): String =
    listOfNotNull(state.pickedTime, state.condition?.let { stringResource(it.nameRes()) })
        .joinToString(separator)

private val WeatherMapBarState.pickedTime: String
    get() = weatherMapTimeText(epochSeconds, nowEpochSeconds, zone)

/** Forecasts are kept with the time they were made, so old weather is never taken for new. */
internal fun weatherMapUpdatedText(
    forecast: WeatherMapForecast,
    state: WeatherMapBarState,
): String = weatherMapTimeText(forecast.fetchedAtEpochMillis / MILLIS_PER_SECOND, state.nowEpochSeconds, state.zone)

/** The forecast's credit, among the map's own while it is on; the 3D view shows no forecast. */
internal fun weatherMapAttribution(
    enabled: Boolean,
    terrain: Boolean,
): String? = "<a href=\"https://open-meteo.com/\">Open-Meteo.com</a>".takeIf { enabled && !terrain }

/** The weather models behind the map start afresh about every three hours. */
internal val WeatherMapBarState.isOld: Boolean
    get() = forecast != null && nowEpochSeconds - forecast.fetchedAtEpochMillis / MILLIS_PER_SECOND > OLD_AFTER_SECONDS

private const val OLD_AFTER_SECONDS = 3L * 3_600L
private const val MILLIS_PER_SECOND = 1_000L

/** The clock time, with the weekday when it is not the day of [todayEpochSeconds]. */
internal fun weatherMapTimeText(
    epochSeconds: Long,
    todayEpochSeconds: Long,
    zone: ZoneId,
): String {
    val time = ZonedDateTime.ofInstant(Instant.ofEpochSecond(epochSeconds), zone)
    val today = ZonedDateTime.ofInstant(Instant.ofEpochSecond(todayEpochSeconds), zone).toLocalDate()
    val format = if (time.toLocalDate() == today) PhoneClockFormat.time else PhoneClockFormat.withDate("EEE ")
    return time.format(format)
}
