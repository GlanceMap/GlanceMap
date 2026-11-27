package com.glancemap.glancemapcompanionapp.weather

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AcUnit
import androidx.compose.material.icons.filled.Air
import androidx.compose.material.icons.filled.Thunderstorm
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material.icons.filled.WbTwilight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.PhoneClockFormat
import java.time.LocalDateTime

/** Conditions now on the left; today's range, sunrise and sunset, and daylight left on the right. */
@Composable
internal fun weatherTodaySummary(
    forecast: WeatherForecast,
    now: LocalDateTime,
    showDaylightLeft: Boolean,
) {
    val today = forecast.daily.firstOrNull { weatherDate(it.date) == now.toLocalDate() }
    val daylight = forecast.daylight(now)
    Row(
        Modifier.fillMaxWidth().testTag("weather-today"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        weatherConditionIcon(forecast.current.weatherCode, Modifier.size(32.dp))
        Column(Modifier.weight(1f)) {
            Text(
                weatherNumber(forecast.current.temperatureCelsius, "°"),
                style = MaterialTheme.typography.headlineMedium,
            )
            Text(
                stringResource(
                    R.string.route_weather_feels_like_condition,
                    weatherNumber(forecast.current.apparentTemperatureCelsius, "°"),
                    weatherConditionLabel(forecast.current.weatherCode),
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            today?.let {
                Text(
                    stringResource(
                        R.string.route_weather_today_range,
                        weatherNumber(it.minimumTemperatureCelsius, "°"),
                        weatherNumber(it.maximumTemperatureCelsius, "°"),
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            daylight?.let { weatherSunLine(it, showDaylightLeft) }
        }
    }
}

@Composable
private fun weatherSunLine(
    daylight: WeatherDaylight,
    showDaylightLeft: Boolean,
) {
    val times =
        listOfNotNull(daylight.sunrise, daylight.sunset)
            .joinToString(" – ") { it.format(PhoneClockFormat.time) }
    val left =
        daylight.minutesLeft?.takeIf { showDaylightLeft }?.let {
            stringResource(R.string.route_weather_daylight_left, (it / 60).toInt(), (it % 60).toInt())
        }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Icon(Icons.Default.WbTwilight, null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            listOfNotNull(times.takeIf(String::isNotEmpty), left).joinToString(" · "),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.End,
        )
    }
}

/** One line per warning for the next hours; nothing at all when there is none. */
@Composable
internal fun weatherWarningsCard(warnings: List<WeatherWarning>) {
    if (warnings.isEmpty()) return
    Surface(
        Modifier.fillMaxWidth().testTag("weather-warnings"),
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.tertiaryContainer,
        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
    ) {
        Column(
            Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            warnings.forEach { warning ->
                val (icon, text) = weatherWarningLine(warning)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(icon, null, Modifier.size(16.dp))
                    Text(text, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

@Composable
private fun weatherWarningLine(warning: WeatherWarning): Pair<ImageVector, String> =
    when (warning) {
        is WeatherWarning.Wet ->
            (if (warning.snow) Icons.Default.AcUnit else Icons.Default.WaterDrop) to
                stringResource(
                    if (warning.snow) R.string.route_weather_warning_snow else R.string.route_weather_warning_rain,
                    weatherClock(warning.from),
                    weatherNumber(warning.maxChancePercent, "%"),
                    weatherNumber(warning.millimeters, " mm", if (warning.millimeters < 10.0) 1 else 0),
                    warning.until.format(PhoneClockFormat.time),
                )
        is WeatherWarning.Gusts ->
            Icons.Default.Air to
                stringResource(
                    R.string.route_weather_warning_gusts,
                    weatherNumber(warning.kilometersPerHour, " km/h"),
                    weatherClock(warning.at),
                )
        is WeatherWarning.Cold ->
            Icons.Default.AcUnit to
                stringResource(
                    R.string.route_weather_warning_cold,
                    weatherNumber(warning.feelsLikeCelsius, "°"),
                    weatherClock(warning.at),
                )
        is WeatherWarning.Storm ->
            Icons.Default.Thunderstorm to
                stringResource(
                    R.string.route_weather_warning_storm,
                    weatherLevelLabel(warning.level),
                    weatherClock(warning.from),
                )
    }
