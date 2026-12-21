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
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Thunderstorm
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material.icons.filled.WbTwilight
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.settings.PhoneClockFormat
import com.glancemap.glancemapcompanionapp.weather.weatherDataCredit
import com.glancemap.glancemapcompanionapp.weather.weatherDetailStepHours
import com.glancemap.glancemapcompanionapp.weather.weatherTemperature
import com.glancemap.glancemapcompanionapp.weather.weatherWind
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val hikeClock: DateTimeFormatter get() = PhoneClockFormat.time

/**
 * Warnings for the planned timeline on one line: the first one, with "+N" to show the rest. Nothing is drawn
 * when there is nothing to warn about.
 */
@Composable
internal fun PhoneHikeWeatherAlertsCard(
    alerts: List<PhoneHikeWeatherAlert>,
    zone: ZoneId,
    distance: @Composable (Double) -> String,
    walk: PhoneHikeAlertWalk? = null,
) {
    if (alerts.isEmpty()) return
    var expanded by rememberSaveable { mutableStateOf(false) }
    val more = alerts.size - 1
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
                Box(Modifier.weight(1f)) { AlertLine(alerts.first(), AlertWording(zone, walk, distance)) }
                if (more > 0) {
                    Text(
                        if (expanded) "–" else "+$more",
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(start = 8.dp),
                    )
                }
            }
            if (expanded) alerts.drop(1).forEach { alert -> AlertLine(alert, AlertWording(zone, walk, distance)) }
        }
    }
}

/**
 * The weather warnings under the start slider, whose row also holds Find best start, after a line saying how much
 * to trust a forecast two or more days ahead. Without a forecast, a calculated sunset still shows and warns.
 */
@Composable
internal fun PhoneHikeWeatherAlertsRow(
    summary: PhoneHikeWeatherSummary?,
    sun: PhoneHikeSunTimes?,
    zone: ZoneId,
    distance: @Composable (Double) -> String,
) {
    summary?.let { PhoneHikeForecastLeadNote(it.leadDays) }
    sun?.sunset?.takeIf { sun.isSunsetEstimated }?.let { sunset ->
        Text(
            stringResource(R.string.hike_sunset_estimate, sunset.atZone(zone).format(hikeClock)),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.fillMaxWidth().testTag("hike-sunset-estimate"),
        )
    }
    PhoneHikeWeatherAlertsCard(
        summary?.alerts.orEmpty() + listOfNotNull(sun?.estimatedAlert),
        zone,
        distance,
        summary?.walk,
    )
}

/** Nothing for the next two days; then that the forecast shows 3-hour steps, and from day five only a trend. */
@Composable
private fun PhoneHikeForecastLeadNote(leadDays: Long) {
    val step = weatherDetailStepHours(leadDays)
    if (step == 1) return
    val days = leadDays.toInt()
    Text(
        if (step == 3) {
            pluralStringResource(R.plurals.hike_forecast_lead_coarse, days, days)
        } else {
            pluralStringResource(R.plurals.hike_forecast_lead_trend, days, days)
        },
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.fillMaxWidth().testTag("hike-forecast-lead"),
    )
}

/** How a warning line writes times, distances and its "when and where" phrase. */
private class AlertWording(
    val zone: ZoneId,
    val walk: PhoneHikeAlertWalk?,
    val distance: @Composable (Double) -> String,
)

/** The warning's "when and where", by the one rule in [phoneHikeAlertWhere]. */
@Composable
private fun AlertWording.where(range: PhoneHikeAlertRange): String {
    val where = phoneHikeAlertWhere(range, walk)
    val args =
        where.parts.map { part ->
            when (part) {
                is PhoneHikeAlertPart.Time -> part.at.atZone(zone).format(hikeClock)
                is PhoneHikeAlertPart.Distance -> distance(part.meters)
            }
        }
    // The phrases only take "%N$s" values; filling them in here avoids copying the values into a vararg array.
    return args.foldIndexed(stringResource(where.text)) { index, text, arg -> text.replace("%${index + 1}\$s", arg) }
}

@Composable
private fun AlertLine(
    alert: PhoneHikeWeatherAlert,
    wording: AlertWording,
) {
    val time = { instant: Instant -> instant.atZone(wording.zone).format(hikeClock) }
    val (icon, text) =
        when (alert) {
            is PhoneHikeWeatherAlert.Wet ->
                phoneHikeConditionIcon(alert.condition) to
                    stringResource(
                        if (alert.isLikely()) R.string.hike_alert_wet_where else R.string.hike_alert_wet_possible_where,
                        stringResource(conditionLabel(alert.condition)),
                        wording.where(
                            PhoneHikeAlertRange.Stretch(alert.start, alert.end, alert.startMeters, alert.endMeters),
                        ),
                    )
            is PhoneHikeWeatherAlert.Storms ->
                Icons.Default.Thunderstorm to
                    stringResource(
                        if (alert.likely) {
                            R.string.hike_alert_storms_likely_where
                        } else {
                            R.string.hike_alert_storms_possible_where
                        },
                        wording.where(PhoneHikeAlertRange.Window(alert.start, alert.end)),
                    )
            is PhoneHikeWeatherAlert.RidgeWind ->
                Icons.Default.Air to
                    stringResource(
                        R.string.hike_alert_ridge_wind_where,
                        weatherWind(alert.kilometersPerHour),
                        wording.where(PhoneHikeAlertRange.Moment(alert.at, alert.meters)),
                    )
            is PhoneHikeWeatherAlert.Gusts ->
                Icons.Default.Air to
                    stringResource(
                        R.string.hike_alert_gusts_where,
                        weatherWind(alert.kilometersPerHour),
                        wording.where(PhoneHikeAlertRange.Moment(alert.at, alert.meters)),
                    )
            is PhoneHikeWeatherAlert.Cold ->
                Icons.Default.AcUnit to
                    stringResource(
                        R.string.hike_alert_cold_where,
                        weatherTemperature(alert.feelsLikeCelsius, withUnit = true),
                        wording.where(PhoneHikeAlertRange.Moment(alert.at, alert.meters)),
                    )
            is PhoneHikeWeatherAlert.AfterSunset ->
                Icons.Default.WbTwilight to stringResource(alert.textRes, time(alert.sunset))
            is PhoneHikeWeatherAlert.LowDaylight ->
                Icons.Default.WbTwilight to
                    stringResource(alert.textRes, alert.minutesLeft.toInt(), time(alert.sunset))
        }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text(text, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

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

/** Rain the forecast gives no chance for, or at least [PHONE_HIKE_WET_LIKELY_PERCENT], reads "likely". */
internal fun PhoneHikeWeatherAlert.Wet.isLikely(): Boolean {
    val chance = chancePercent ?: return true
    return chance >= PHONE_HIKE_WET_LIKELY_PERCENT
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
