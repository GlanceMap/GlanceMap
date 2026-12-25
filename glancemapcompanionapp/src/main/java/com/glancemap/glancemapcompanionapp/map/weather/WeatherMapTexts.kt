package com.glancemap.glancemapcompanionapp.map.weather

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.settings.PhoneClockFormat
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.roundToLong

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

/** The bar's first line: what is coming, or why nothing can be said. */
@Composable
internal fun weatherMapBarTitle(state: WeatherMapBarState): String {
    val outlook = state.outlook
    return when {
        state.outsideArea -> stringResource(R.string.weather_map_outside_area)
        outlook != null -> weatherMapOutlookText(outlook, state)
        state.loading -> stringResource(R.string.weather_loading)
        state.failure == WeatherMapFailure.TOO_FAR_AHEAD -> stringResource(R.string.weather_map_too_far_ahead)
        state.failure == WeatherMapFailure.AREA -> stringResource(R.string.weather_map_area_unsupported)
        else -> stringResource(R.string.route_library_weather_forecast_is_unavailable_check_your_connection)
    }
}

@Composable
private fun weatherMapOutlookText(
    outlook: WeatherMapOutlook,
    state: WeatherMapBarState,
): String {
    fun time(epochSeconds: Long) = weatherMapTimeText(epochSeconds.toFiveMinutes(), state.nowEpochSeconds, state.zone)
    return when (outlook) {
        is WeatherMapOutlook.Dry ->
            when {
                state.onRoute && outlook.complete -> stringResource(R.string.weather_map_route_dry)
                else -> stringResource(R.string.weather_map_dry_until, time(outlook.untilEpochSeconds))
            }
        is WeatherMapOutlook.Wet -> {
            val kind = stringResource(outlook.kind.nameRes())
            val until = time(outlook.untilEpochSeconds)
            val spell =
                when {
                    outlook.fromEpochSeconds <= state.nowEpochSeconds ->
                        stringResource(R.string.weather_map_until, kind, until)
                    state.onRoute ->
                        stringResource(R.string.weather_map_route_wet, kind, time(outlook.fromEpochSeconds), until)
                    else -> stringResource(R.string.weather_map_wet, kind, time(outlook.fromEpochSeconds), until)
                }
            if (outlook.more) stringResource(R.string.weather_map_more_later, spell) else spell
        }
    }
}

/** Forecasts are kept with the time they were made, so old weather is never taken for new. */
@Composable
internal fun weatherMapSourceText(state: WeatherMapBarState): String {
    val source = stringResource(R.string.briefing_weather_data_by_open_meteo_com)
    val forecast = state.forecast ?: return source
    val made = weatherMapTimeText(forecast.fetchedAtEpochMillis / MILLIS_PER_SECOND, state.nowEpochSeconds, state.zone)
    return stringResource(R.string.weather_map_updated, made)
}

/** The weather models behind the map start afresh about every three hours. */
internal val WeatherMapBarState.isOld: Boolean
    get() = forecast != null && nowEpochSeconds - forecast.fetchedAtEpochMillis / MILLIS_PER_SECOND > OLD_AFTER_SECONDS

private const val OLD_AFTER_SECONDS = 3L * 3_600L
private const val MILLIS_PER_SECOND = 1_000L
private const val FIVE_MINUTES = 300.0

/** Arrival times are estimates; minutes would promise more than they know. */
private fun Long.toFiveMinutes(): Long = (this / FIVE_MINUTES).roundToLong() * FIVE_MINUTES.toLong()

/** The clock time, with the weekday when it is not today. */
internal fun weatherMapTimeText(
    epochSeconds: Long,
    nowEpochSeconds: Long,
    zone: ZoneId,
): String {
    val time = ZonedDateTime.ofInstant(Instant.ofEpochSecond(epochSeconds), zone)
    val today = ZonedDateTime.ofInstant(Instant.ofEpochSecond(nowEpochSeconds), zone).toLocalDate()
    val format = if (time.toLocalDate() == today) PhoneClockFormat.time else PhoneClockFormat.withDate("EEE ")
    return time.format(format)
}
