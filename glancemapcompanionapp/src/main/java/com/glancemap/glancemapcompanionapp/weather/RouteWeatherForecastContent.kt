package com.glancemap.glancemapcompanionapp.weather

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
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

private data class WeatherHourTileData(
    val label: String,
    val code: Int?,
    val temperature: Double?,
    val rainChance: Double?,
    val wind: Double?,
    val windDirection: Double?,
    val isNow: Boolean = false,
)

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
    LazyRow(horizontalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.testTag("weather-hours")) {
        item {
            WeatherHourTile(nowTile, selectedHour == null, "weather-current") { onSelect(null) }
        }
        items(hours, key = { checkNotNull(it.timeIso8601) }) { outlook ->
            WeatherHourTile(
                WeatherHourTileData(
                    label = weatherClock(outlook.timeIso8601),
                    code = outlook.weatherCode,
                    temperature = outlook.temperatureCelsius,
                    rainChance = outlook.precipitationProbabilityPercent,
                    wind = outlook.windSpeedKilometersPerHour,
                    windDirection = outlook.windDirectionDegrees,
                ),
                outlook.timeIso8601 == selectedHour,
                "weather-hour-${outlook.timeIso8601}",
            ) { onSelect(outlook.timeIso8601) }
        }
    }
}

@Composable
private fun WeatherHourTile(
    tile: WeatherHourTileData,
    isSelected: Boolean,
    tag: String,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.medium,
        color = if (isSelected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
        modifier =
            Modifier.testTag(tag).semantics {
                selected = isSelected
                role = Role.Tab
            },
    ) {
        Column(
            modifier = Modifier.widthIn(min = 56.dp).padding(horizontal = 6.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                tile.label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (tile.isNow) FontWeight.Medium else null,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            WeatherConditionIcon(tile.code, Modifier.size(22.dp))
            Text(weatherTemperature(tile.temperature), style = MaterialTheme.typography.titleSmall)
            WeatherHourWind(tile.wind, tile.windDirection)
            WeatherNotableRain(tile.rainChance)
        }
    }
}

/** Wind speed with an arrow pointing where the wind blows to, so it reads like a map. */
@Composable
private fun WeatherHourWind(
    speed: Double?,
    directionDegrees: Double?,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.semantics(mergeDescendants = true) {},
    ) {
        directionDegrees?.takeIf(Double::isFinite)?.let { from ->
            Icon(
                Icons.Default.ArrowUpward,
                weatherCompassLabel(from)?.let { stringResource(R.string.route_weather_wind_from_direction, it) },
                Modifier.size(12.dp).rotate((from + 180.0).toFloat()),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(
            weatherWind(speed, withUnit = false),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
