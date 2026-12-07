package com.glancemap.glancemapcompanionapp.hike

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Thunderstorm
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material.icons.filled.WbTwilight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.settings.PhoneClockFormat
import com.glancemap.glancemapcompanionapp.weather.WeatherHourlyOutlook
import com.glancemap.glancemapcompanionapp.weather.weatherDataCredit
import com.glancemap.glancemapcompanionapp.weather.weatherDistance
import com.glancemap.glancemapcompanionapp.weather.weatherRain
import com.glancemap.glancemapcompanionapp.weather.weatherTemperature
import com.glancemap.glancemapcompanionapp.weather.weatherWind
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

private val hikeClock: DateTimeFormatter get() = PhoneClockFormat.time

/**
 * Warnings for the planned timeline on one line: the first one, with "+N" to show the rest. Nothing is drawn
 * when there is nothing to warn about.
 */
@Composable
internal fun PhoneHikeWeatherAlertsCard(
    summary: PhoneHikeWeatherSummary,
    zone: ZoneId,
    distance: @Composable (Double) -> String,
) {
    if (summary.alerts.isEmpty()) return
    var expanded by rememberSaveable { mutableStateOf(false) }
    val more = summary.alerts.size - 1
    Surface(
        color = MaterialTheme.colorScheme.tertiaryContainer,
        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
        shape = MaterialTheme.shapes.small,
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable(enabled = more > 0) { expanded = !expanded }
                .testTag("hike-weather-alerts"),
    ) {
        Column(
            Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { AlertLine(summary.alerts.first(), zone, distance) }
                if (more > 0) {
                    Text(
                        if (expanded) "–" else "+$more",
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(start = 8.dp),
                    )
                }
            }
            if (expanded) summary.alerts.drop(1).forEach { alert -> AlertLine(alert, zone, distance) }
        }
    }
}

/**
 * The weather warnings and Find best start on one row under the start slider, so neither takes a full row; with no
 * warning, Find best start stands alone. [onBestStart] is null before any forecast is loaded.
 */
@Composable
internal fun PhoneHikeWeatherAlertsRow(
    summary: PhoneHikeWeatherSummary?,
    zone: ZoneId,
    distance: @Composable (Double) -> String,
    onBestStart: (() -> Unit)?,
) {
    if (summary?.alerts.isNullOrEmpty() && onBestStart == null) return
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (summary != null && summary.alerts.isNotEmpty()) {
            Box(Modifier.weight(1f)) { PhoneHikeWeatherAlertsCard(summary, zone, distance) }
        }
        onBestStart?.let { onClick ->
            TextButton(onClick = onClick, modifier = Modifier.testTag("hike-best-start-button")) {
                Icon(Icons.Default.AutoAwesome, null, Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.hike_best_start), maxLines = 1)
            }
        }
    }
}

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
                        weatherWind(alert.kilometersPerHour),
                        time(alert.at),
                        distance(alert.meters),
                    )
            is PhoneHikeWeatherAlert.Cold ->
                Icons.Default.AcUnit to
                    stringResource(
                        R.string.hike_alert_cold,
                        weatherTemperature(alert.feelsLikeCelsius, withUnit = true),
                        time(alert.at),
                        distance(alert.meters),
                    )
            is PhoneHikeWeatherAlert.AfterSunset ->
                Icons.Default.WbTwilight to stringResource(R.string.hike_alert_after_sunset, time(alert.sunset))
            is PhoneHikeWeatherAlert.LowDaylight ->
                Icons.Default.WbTwilight to
                    stringResource(R.string.hike_alert_low_daylight, alert.minutesLeft.toInt(), time(alert.sunset))
        }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text(text, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/**
 * What the cursor points at, in two short lines: where and when, then the forecast there; [trailing] (Add) ends the
 * line, so acting at the cursor needs no scrolling away from the profile.
 */
@Composable
internal fun PhoneHikeCursorWeatherCard(
    positionLabel: String,
    forecast: WeatherHourlyOutlook?,
    emptyMessage: String,
    emptyAction: Pair<String, () -> Unit>?,
    trailing: @Composable () -> Unit = {},
) {
    Row(
        Modifier.fillMaxWidth().testTag("hike-inspection-weather"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            phoneHikeCondition(forecast?.weatherCode)?.let(::phoneHikeConditionIcon) ?: Icons.Default.Cloud,
            null,
            Modifier.size(22.dp),
            tint = if (forecast == null) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.primary,
        )
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Text(
                positionLabel,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag("hike-inspection-summary"),
            )
            Text(
                forecast?.let { forecastLine(it) } ?: emptyMessage,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (forecast == null) emptyAction?.let { (label, action) -> TextButton(onClick = action) { Text(label) } }
        trailing()
    }
}

@Composable
private fun forecastLine(forecast: WeatherHourlyOutlook): String =
    listOfNotNull(
        forecast.temperatureCelsius?.let { weatherTemperature(it, withUnit = true) },
        forecast.apparentTemperatureCelsius?.let { stringResource(R.string.hike_feels_like, weatherTemperature(it)) },
        forecast.precipitationProbabilityPercent?.let { probability ->
            forecast.precipitationMillimeters?.takeIf { it > 0.0 }?.let {
                stringResource(R.string.hike_bubble_rain_amount, probability.roundToInt(), weatherRain(it, 1))
            } ?: stringResource(R.string.hike_bubble_rain, probability.roundToInt())
        },
        forecast.windGustKilometersPerHour?.let { stringResource(R.string.hike_weather_gust_only, weatherWind(it)) },
        forecast.visibilityMeters?.takeIf { it < LOW_VISIBILITY_METERS }?.let {
            stringResource(R.string.hike_weather_visibility, weatherDistance(it))
        },
    ).joinToString(" · ")

/** Visibility is only worth a mention in the cursor line when it is poor. */
private const val LOW_VISIBILITY_METERS = 5_000.0

/** Forecast freshness and Open-Meteo attribution on one small line; loading lives in the plan header. */
@Composable
internal fun PhoneHikeWeatherFooter(
    samples: List<PhoneHikeWeatherSample>,
    zone: ZoneId,
    onAttribution: () -> Unit,
) {
    if (samples.isEmpty()) return
    val fetched =
        PhoneClockFormat.shortDateTime(
            Instant.ofEpochMilli(samples.minOf { it.forecast.fetchedAtEpochMillis }).atZone(zone),
        )
    val freshness =
        stringResource(
            if (samples.any { it.stale }) R.string.hike_forecast_stale else R.string.hike_forecast_updated,
            fetched,
        )
    Text(
        "$freshness · ${weatherDataCredit(samples.firstNotNullOfOrNull { it.forecast.model })}",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onAttribution).testTag("hike-weather-footer"),
    )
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
