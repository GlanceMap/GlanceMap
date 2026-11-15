package com.glancemap.glancemapcompanionapp.hike

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AcUnit
import androidx.compose.material.icons.filled.Air
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Thunderstorm
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material.icons.filled.WbTwilight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.weather.WeatherHourlyOutlook
import com.glancemap.glancemapcompanionapp.weather.weatherConditionText
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlin.math.roundToInt

private val hikeClock: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

/** Plain-language warnings for the planned timeline, or a short all-clear with the sunset time. */
@Suppress("FunctionNaming")
@Composable
internal fun PhoneHikeWeatherAlertsCard(
    summary: PhoneHikeWeatherSummary,
    zone: ZoneId,
    distance: @Composable (Double) -> String,
) {
    val warn = summary.alerts.isNotEmpty()
    Surface(
        color = if (warn) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.surfaceContainer,
        contentColor =
            if (warn) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth().testTag("hike-weather-alerts"),
    ) {
        Column(
            Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (!warn) {
                Text(stringResource(R.string.hike_no_weather_alerts), style = MaterialTheme.typography.bodyMedium)
            }
            summary.alerts.forEach { alert -> AlertLine(alert, zone, distance) }
            summary.sunset?.takeIf { summary.alerts.none { it is PhoneHikeWeatherAlert.AfterSunset } }?.let {
                Text(
                    stringResource(R.string.hike_sunset, it.atZone(zone).format(hikeClock)),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

@Suppress("FunctionNaming")
@Composable
private fun AlertLine(
    alert: PhoneHikeWeatherAlert,
    zone: ZoneId,
    distance: @Composable (Double) -> String,
) {
    val time = { instant: Instant -> instant.atZone(zone).format(hikeClock) }
    val (icon, text) =
        when (alert) {
            is PhoneHikeWeatherAlert.Wet ->
                phoneHikeConditionIcon(alert.condition) to
                    stringResource(
                        R.string.hike_alert_wet,
                        stringResource(conditionLabel(alert.condition)),
                        time(alert.start),
                        time(alert.end),
                        distance(alert.startMeters),
                        distance(alert.endMeters),
                    )
            is PhoneHikeWeatherAlert.Gusts ->
                Icons.Default.Air to
                    stringResource(
                        R.string.hike_alert_gusts,
                        alert.kilometersPerHour.roundToInt(),
                        time(alert.at),
                        distance(alert.meters),
                    )
            is PhoneHikeWeatherAlert.Cold ->
                Icons.Default.AcUnit to
                    stringResource(
                        R.string.hike_alert_cold,
                        alert.feelsLikeCelsius.roundToInt(),
                        time(alert.at),
                        distance(alert.meters),
                    )
            is PhoneHikeWeatherAlert.AfterSunset ->
                Icons.Default.WbTwilight to stringResource(R.string.hike_alert_after_sunset, time(alert.sunset))
        }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium)
    }
}

/** Weather at the profile cursor: one card instead of repeated text lines. */
@Suppress("FunctionNaming")
@Composable
internal fun PhoneHikeCursorWeatherCard(
    positionLabel: String,
    forecast: WeatherHourlyOutlook?,
    emptyMessage: String,
    emptyAction: Pair<String, () -> Unit>?,
) {
    OutlinedCard(Modifier.fillMaxWidth().testTag("hike-inspection-weather")) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                positionLabel,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag("hike-inspection-summary"),
            )
            if (forecast == null) {
                Text(emptyMessage, style = MaterialTheme.typography.bodySmall)
                emptyAction?.let { (label, action) -> TextButton(onClick = action) { Text(label) } }
            } else {
                ForecastRow(forecast)
            }
        }
    }
}

@Suppress("FunctionNaming")
@Composable
private fun ForecastRow(forecast: WeatherHourlyOutlook) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        val condition = phoneHikeCondition(forecast.weatherCode)
        Icon(
            condition?.let(::phoneHikeConditionIcon) ?: Icons.Default.Cloud,
            null,
            Modifier.size(32.dp),
            tint = MaterialTheme.colorScheme.primary,
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    forecast.temperatureCelsius?.let { "${it.roundToInt()}°C" } ?: "—",
                    style = MaterialTheme.typography.titleLarge,
                )
                forecast.apparentTemperatureCelsius?.let {
                    Spacer(Modifier.width(6.dp))
                    Text(
                        stringResource(R.string.hike_feels_like, it.roundToInt()),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Text(
                weatherConditionText(LocalResources.current, forecast.weatherCode),
                style = MaterialTheme.typography.bodySmall,
            )
        }
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
            forecast.precipitationProbabilityPercent?.let { probability ->
                MetricLine(
                    Icons.Default.WaterDrop,
                    forecast.precipitationMillimeters?.takeIf { it > 0.0 }?.let {
                        stringResource(R.string.hike_weather_rain_amount, probability.roundToInt(), it)
                    } ?: stringResource(R.string.hike_weather_rain_chance, probability.roundToInt()),
                )
            }
            forecast.windGustKilometersPerHour?.let { gust ->
                MetricLine(
                    Icons.Default.Air,
                    forecast.windSpeedKilometersPerHour?.let {
                        stringResource(R.string.hike_weather_wind, it.roundToInt(), gust.roundToInt())
                    } ?: stringResource(R.string.hike_weather_gust_only, gust.roundToInt()),
                )
            }
            forecast.visibilityMeters?.let {
                MetricLine(Icons.Default.Visibility, stringResource(R.string.hike_weather_visibility, it / 1_000.0))
            }
        }
    }
}

@Suppress("FunctionNaming")
@Composable
private fun MetricLine(
    icon: ImageVector,
    text: String,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(4.dp))
        Text(text, style = MaterialTheme.typography.bodySmall)
    }
}

/** Forecast freshness and Open-Meteo attribution; loading lives in the plan header. */
@Suppress("FunctionNaming")
@Composable
internal fun PhoneHikeWeatherFooter(
    samples: List<PhoneHikeWeatherSample>,
    zone: ZoneId,
    onAttribution: () -> Unit,
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            if (samples.isNotEmpty()) {
                val fetched =
                    Instant
                        .ofEpochMilli(samples.minOf { it.forecast.fetchedAtEpochMillis })
                        .atZone(zone)
                        .format(DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT))
                Text(
                    stringResource(
                        if (samples.any { it.stale }) R.string.hike_forecast_stale else R.string.hike_forecast_updated,
                        fetched,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                stringResource(R.string.briefing_weather_data_by_open_meteo_com),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.clickable(onClick = onAttribution),
            )
        }
    }
}

internal fun phoneHikeConditionIcon(condition: PhoneHikeCondition): ImageVector =
    when (condition) {
        PhoneHikeCondition.CLEAR -> Icons.Default.WbSunny
        PhoneHikeCondition.CLOUDY -> Icons.Default.Cloud
        PhoneHikeCondition.RAIN -> Icons.Default.WaterDrop
        PhoneHikeCondition.SNOW -> Icons.Default.AcUnit
        PhoneHikeCondition.STORM -> Icons.Default.Thunderstorm
    }

private fun conditionLabel(condition: PhoneHikeCondition): Int =
    when (condition) {
        PhoneHikeCondition.CLEAR -> R.string.hike_condition_clear
        PhoneHikeCondition.CLOUDY -> R.string.hike_condition_cloudy
        PhoneHikeCondition.RAIN -> R.string.hike_event_rain
        PhoneHikeCondition.SNOW -> R.string.hike_event_snow
        PhoneHikeCondition.STORM -> R.string.hike_event_storm
    }
