package com.glancemap.glancemapcompanionapp.hike

import android.content.Context
import android.content.Intent
import android.content.res.Resources
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.PhoneClockFormat
import com.glancemap.glancemapcompanionapp.weather.weatherConditionText
import com.glancemap.glancemapcompanionapp.weather.weatherRain
import com.glancemap.glancemapcompanionapp.weather.weatherTemperature
import com.glancemap.glancemapcompanionapp.weather.weatherWind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val optionDay: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE d MMM")
private val shareDay: DateTimeFormatter get() = PhoneClockFormat.withDate("EEE d MMM, ")

/** Lists the best start of each coming day from the loaded forecasts; picking one moves the plan's start. */
@Suppress("FunctionNaming")
@Composable
internal fun PhoneHikeBestStartDialog(
    timeline: PhoneHikeTimeline,
    lookup: PhoneHikeForecastLookup,
    zone: ZoneId,
    onPick: (Instant) -> Unit,
    onDismiss: () -> Unit,
) {
    val options by produceState<List<PhoneHikeStartOption>?>(null, timeline, lookup, zone) {
        value = withContext(Dispatchers.Default) { phoneHikeBestStarts(timeline, lookup, zone, Instant.now()) }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.hike_best_start_title)) },
        text = {
            Column(Modifier.testTag("hike-best-start"), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                val found = options
                when {
                    found == null -> CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                    found.isEmpty() -> Text(stringResource(R.string.hike_best_start_none))
                    else -> {
                        Text(stringResource(R.string.hike_best_start_intro), style = MaterialTheme.typography.bodySmall)
                        found.forEach { option ->
                            HorizontalDivider()
                            OptionRow(option, zone) {
                                onPick(option.start)
                                onDismiss()
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_action_cancel)) } },
    )
}

@Suppress("FunctionNaming")
@Composable
private fun OptionRow(
    option: PhoneHikeStartOption,
    zone: ZoneId,
    onClick: () -> Unit,
) {
    val start = option.start.atZone(zone)
    val warnings = option.alerts.count { it !is PhoneHikeWeatherAlert.AfterSunset }
    val details =
        listOfNotNull(
            if (option.rainMillimeters < DRY_MILLIMETERS) {
                stringResource(R.string.hike_best_start_dry)
            } else {
                stringResource(R.string.hike_best_start_rain, weatherRain(option.rainMillimeters, 1))
            },
            option.maxGustKilometersPerHour?.let { stringResource(R.string.hike_best_start_gusts, weatherWind(it)) },
            warnings.takeIf { it > 0 }?.let { stringResource(R.string.hike_best_start_warnings, it) },
            stringResource(R.string.hike_best_start_dark).takeIf {
                option.alerts.any { it is PhoneHikeWeatherAlert.AfterSunset }
            },
        )
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 6.dp)) {
        Text(
            "${start.format(optionDay)} · ${start.format(PhoneClockFormat.time)}–" +
                option.finish.atZone(zone).format(PhoneClockFormat.time),
            style = MaterialTheme.typography.bodyLarge,
        )
        Text(
            details.joinToString(" · "),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Below this total the hike is called dry. */
private const val DRY_MILLIMETERS = 0.1

internal class PhoneHikeSharePlan(
    /** Route title, then distance and duration, already formatted; one line each. */
    val heading: List<String>,
    val departure: Instant?,
    val finish: Instant?,
    val sunset: Instant?,
    val stops: List<PhoneHikeRouteWeatherStop>,
    val zone: ZoneId,
)

/** The plan as plain text for a message: route, times, each stop with its arrival and forecast, and sunset. */
internal fun phoneHikeShareText(
    resources: Resources,
    plan: PhoneHikeSharePlan,
): String {
    val time = { instant: Instant -> instant.atZone(plan.zone).format(PhoneClockFormat.time) }
    val stops =
        plan.stops.filter { it.kind == PhoneHikeStopKind.CHECKPOINT }.map { stop ->
            val name =
                listOfNotNull(
                    stop.name,
                    stop.checkpoint?.stopMinutes?.takeIf { it > 0 }?.let {
                        resources.getString(R.string.hike_stop_minutes, it)
                    },
                    stop.outlook?.let { outlook ->
                        listOfNotNull(
                            weatherConditionText(resources, outlook.weatherCode),
                            outlook.temperatureCelsius?.let { weatherTemperature(it, withUnit = true) },
                        ).joinToString(" ")
                    },
                ).joinToString(" · ")
            resources.getString(R.string.hike_share_stop, stop.arrival?.let(time) ?: "–", name)
        }
    val times =
        if (plan.departure != null && plan.finish != null) {
            val start = plan.departure.atZone(plan.zone).format(shareDay)
            resources.getString(R.string.hike_share_times, start, time(plan.finish))
        } else {
            null
        }
    val sunset = plan.sunset?.let { resources.getString(R.string.hike_share_sunset, time(it)) }
    return (plan.heading + listOfNotNull(times) + stops + listOfNotNull(sunset)).joinToString("\n")
}

internal fun sharePhoneHikePlan(
    context: Context,
    text: String,
) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    runCatching { context.startActivity(Intent.createChooser(send, context.getString(R.string.hike_share_plan))) }
}
