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
            val from = time(outlook.fromEpochSeconds)
            val end = weatherMapEndText(outlook, state.zone)
            val spell =
                when {
                    outlook.fromEpochSeconds <= state.nowEpochSeconds ->
                        stringResource(R.string.weather_map_until, kind, time(outlook.untilEpochSeconds))
                    state.onRoute -> stringResource(R.string.weather_map_route_wet, kind, from, end)
                    else -> stringResource(R.string.weather_map_wet, kind, from, end)
                }
            if (outlook.more) stringResource(R.string.weather_map_more_later, spell) else spell
        }
    }
}

/** The end of a spell after its start: the weekday shows again only when the spell runs into another day. */
internal fun weatherMapEndText(
    spell: WeatherMapOutlook.Wet,
    zone: ZoneId,
): String = weatherMapTimeText(spell.untilEpochSeconds.toFiveMinutes(), spell.fromEpochSeconds.toFiveMinutes(), zone)

/** The time on the slider and the weather then, where that is known. */
@Composable
internal fun weatherMapPickedText(
    state: WeatherMapBarState,
    separator: String,
): String {
    val time = weatherMapTimeText(state.epochSeconds, state.nowEpochSeconds, state.zone)
    return listOfNotNull(time, state.condition?.let { stringResource(it.nameRes()) }).joinToString(separator)
}

/** Forecasts are kept with the time they were made, so old weather is never taken for new. */
@Composable
internal fun weatherMapUpdatedText(
    forecast: WeatherMapForecast,
    state: WeatherMapBarState,
): String {
    val made = weatherMapTimeText(forecast.fetchedAtEpochMillis / MILLIS_PER_SECOND, state.nowEpochSeconds, state.zone)
    return stringResource(R.string.weather_map_updated, made)
}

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
private const val FIVE_MINUTES = 300.0

/** Arrival times are estimates; minutes would promise more than they know. */
private fun Long.toFiveMinutes(): Long = (this / FIVE_MINUTES).roundToLong() * FIVE_MINUTES.toLong()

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
