package com.glancemap.glancemapcompanionapp.weather

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.settings.PhoneClockFormat
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit

/**
 * Today at a glance, warnings for the next hours, the hourly row led by current conditions, detail
 * tiles for the selected hour, then the days from today, each opening into four parts of the day.
 */
@Composable
internal fun RouteWeatherForecastContent(
    forecast: WeatherForecast,
    isSavedSnapshot: Boolean = false,
) {
    var hour by rememberSaveable(forecast.location, forecast.fetchedAtEpochMillis) { mutableStateOf<String?>(null) }
    var openDay by rememberSaveable(forecast.location, forecast.fetchedAtEpochMillis) { mutableStateOf<String?>(null) }
    val updated = forecast.localWeatherTime(forecast.fetchedAtEpochMillis)
    val now = if (isSavedSnapshot) updated else forecast.localWeatherTime(System.currentTimeMillis())
    val hours = forecast.weatherHoursAhead(now)
    val nowLabel = if (isSavedSnapshot) updated.format(PhoneClockFormat.time) else weatherNowLabel(updated, now)
    WeatherTodaySummary(forecast, now, showDaylightLeft = !isSavedSnapshot)
    WeatherWarningsCard(forecast.weatherWarnings(now))
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(stringResource(R.string.route_weather_next_hours), style = MaterialTheme.typography.titleSmall)
        val nowTile =
            WeatherHourTileData(
                label = nowLabel,
                code = forecast.current.weatherCode,
                temperature = forecast.current.temperatureCelsius,
                rainChance = forecast.currentWeatherHour(updated)?.precipitationProbabilityPercent,
                wind = forecast.current.windSpeedKilometersPerHour,
                windDirection = forecast.current.windDirectionDegrees,
                rainMillimeters = forecast.currentWeatherHour(updated)?.precipitationMillimeters,
                isNow = true,
            )
        WeatherHoursStrip(nowTile, hours, hour) { hour = it }
    }
    WeatherDetailsGrid(
        forecast,
        forecast.weatherSelection(hour, updated),
        hour?.let { stringResource(R.string.route_weather_details_at, weatherClock(it)) }
            ?: stringResource(R.string.route_weather_details_now).takeUnless { isSavedSnapshot }
            ?: stringResource(R.string.route_weather_details_at, nowLabel),
    )
    val today = now.toLocalDate()
    val days = forecast.daily.filter { day -> weatherDate(day.date)?.isBefore(today) == false }
    if (days.isNotEmpty()) {
        Column(Modifier.testTag("weather-days")) {
            val title = if (isSavedSnapshot) R.string.route_weather_forecast_days else R.string.route_weather_days
            Text(
                stringResource(title),
                Modifier.padding(bottom = 2.dp),
                style = MaterialTheme.typography.titleSmall,
            )
            days.forEach { day ->
                WeatherDayRow(forecast, day, today.takeUnless { isSavedSnapshot }, openDay == day.date) {
                    openDay = day.date.takeUnless { it == openDay }
                }
            }
        }
    }
}

/** "Now" while the forecast is from the current hour, otherwise the update time. */
@Composable
private fun weatherNowLabel(
    updated: LocalDateTime,
    now: LocalDateTime,
): String =
    if (updated.truncatedTo(ChronoUnit.HOURS) == now.truncatedTo(ChronoUnit.HOURS)) {
        stringResource(R.string.route_weather_now)
    } else {
        updated.format(PhoneClockFormat.time)
    }

@Composable
private fun WeatherHoursStrip(
    nowTile: WeatherHourTileData,
    hours: List<WeatherHourlyOutlook>,
    selectedHour: String?,
    onSelect: (String?) -> Unit,
) {
    val tiles = remember(nowTile, hours) { (listOf(nowTile) + hours.map { it.toHourTile() }).withRainAmountsIfAny() }
    LazyRow(horizontalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.testTag("weather-hours")) {
        item {
            WeatherHourTile(tiles.first(), selectedHour == null, "weather-current") { onSelect(null) }
        }
        itemsIndexed(hours, key = { _, outlook -> checkNotNull(outlook.timeIso8601) }) { index, outlook ->
            WeatherHourTile(
                tiles[index + 1],
                outlook.timeIso8601 == selectedHour,
                "weather-hour-${outlook.timeIso8601}",
            ) { onSelect(outlook.timeIso8601) }
        }
    }
}
