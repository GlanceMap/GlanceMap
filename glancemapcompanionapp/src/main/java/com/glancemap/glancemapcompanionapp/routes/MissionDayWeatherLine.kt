package com.glancemap.glancemapcompanionapp.routes

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.hike.PhoneHikeCondition
import com.glancemap.glancemapcompanionapp.hike.hikeClockLabel
import com.glancemap.glancemapcompanionapp.hike.phoneHikeConditionIcon
import com.glancemap.glancemapcompanionapp.map.settings.PhoneClockFormat
import com.glancemap.glancemapcompanionapp.weather.OpenMeteoWeatherForecastProvider
import com.glancemap.glancemapcompanionapp.weather.weatherTemperature
import com.glancemap.glancemapcompanionapp.weather.weatherTemperatureRange
import com.glancemap.glancemapcompanionapp.weather.weatherWind
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToInt

/**
 * The day's forecast on one line of fixed height, so loading, refreshing or editing the day never moves the sheet:
 * condition, temperature range, then rain and gusts or the one warning, then when it was fetched and refresh.
 * A refresh keeps the values with a spinner; while the day reloads after an edit, the last values stay, greyed.
 * Tapping the line opens the day in the Activity ([onOpen]) or, with nothing to show yet, loads it.
 */
@Composable
internal fun MissionDayWeatherLine(
    day: MissionPlanDay,
    weather: MissionDayWeatherUiState?,
    /** Loads the forecast, true asking the network; null when the day has no date or is beyond the forecast. */
    onLoad: ((Boolean) -> Unit)?,
    onOpen: (() -> Unit)?,
) {
    val summary = remember(weather) { missionDayWeatherSummary(weather) }
    var last by remember(day.id) { mutableStateOf<MissionDayWeatherSummary?>(null) }
    LaunchedEffect(summary) { if (summary != null) last = summary }
    val loading = weather?.isLoading == true
    val shown = summary ?: last?.takeIf { weather == null || loading }
    // Greyed while the day reloads after an edit; muted too when there is nothing to show.
    val faded = summary == null
    val onLine = if (shown != null) onOpen else onLoad?.let { load -> { load(false) } }
    Row(
        Modifier
            .fillMaxWidth()
            .height(LINE_HEIGHT)
            .clip(MaterialTheme.shapes.small)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable(enabled = onLine != null) { onLine?.invoke() }
            .padding(start = 10.dp)
            .testTag("day-sheet-weather"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LineIcon(shown, canLoad = onLoad != null, faded = faded)
        Spacer(Modifier.width(8.dp))
        Text(
            shown?.let { weatherLineText(it) } ?: emptyText(day, weather),
            style = MaterialTheme.typography.bodySmall,
            color = if (faded) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        shown?.let { FetchedLabel(it) }
        onLoad?.let { load -> RefreshSlot(loading) { load(true) } } ?: Spacer(Modifier.width(10.dp))
    }
}

/** The day's worst sky once known, else a cloud, or a calendar when the forecast waits on the date. */
@Composable
private fun LineIcon(
    shown: MissionDayWeatherSummary?,
    canLoad: Boolean,
    faded: Boolean,
) {
    val icon =
        when {
            shown != null -> shown.condition?.let(::phoneHikeConditionIcon) ?: Icons.Default.Cloud
            canLoad -> Icons.Default.Cloud
            else -> Icons.Default.CalendarMonth
        }
    val tint = if (faded) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.primary
    Icon(icon, null, Modifier.size(18.dp), tint = tint)
}

/** When the forecast was fetched, with the weekday when not today; in the error colour for an older saved one. */
@Composable
private fun FetchedLabel(summary: MissionDayWeatherSummary) {
    val zone = ZoneId.systemDefault()
    Text(
        hikeClockLabel(Instant.ofEpochMilli(summary.fetchedAtEpochMillis), zone, LocalDate.now(zone)),
        style = MaterialTheme.typography.labelSmall,
        color = if (summary.stale) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        modifier = Modifier.padding(start = 8.dp),
    )
}

/** The refresh button, or a spinner in its place, so the line keeps its width while loading. */
@Composable
private fun RefreshSlot(
    loading: Boolean,
    onRefresh: () -> Unit,
) {
    if (loading) {
        Box(Modifier.size(LINE_HEIGHT), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
        }
    } else {
        IconButton(onClick = onRefresh, modifier = Modifier.size(LINE_HEIGHT).testTag("day-sheet-weather-refresh")) {
            Icon(Icons.Default.Refresh, stringResource(R.string.hike_refresh_weather), Modifier.size(18.dp))
        }
    }
}

@Composable
private fun weatherLineText(summary: MissionDayWeatherSummary): String {
    val low = summary.minimumCelsius
    val high = summary.maximumCelsius
    val temperatures =
        when {
            low == null || high == null -> null
            low.roundToInt() == high.roundToInt() -> weatherTemperature(high, withUnit = true)
            else -> weatherTemperatureRange(low, high)
        }
    val tail =
        when (val warning = summary.warning) {
            is MissionDayWeatherWarning.Wet ->
                listOf(
                    stringResource(
                        R.string.day_weather_wet_from,
                        stringResource(wetLabel(warning.condition)),
                        warning.from.format(PhoneClockFormat.time),
                    ),
                )
            is MissionDayWeatherWarning.Gusts ->
                listOf(stringResource(R.string.hike_weather_gust_only, weatherWind(warning.kilometersPerHour)))
            is MissionDayWeatherWarning.Cold ->
                listOf(stringResource(R.string.hike_feels_like, weatherTemperature(warning.feelsLikeCelsius)))
            null ->
                listOfNotNull(
                    summary.rainPercent?.let { stringResource(R.string.hike_bubble_rain, it.roundToInt()) },
                    summary.gustKilometersPerHour?.let {
                        stringResource(R.string.hike_weather_gust_only, weatherWind(it))
                    },
                )
        }
    return (listOfNotNull(temperatures) + tail).joinToString(" · ")
}

@Composable
private fun emptyText(
    day: MissionPlanDay,
    weather: MissionDayWeatherUiState?,
): String {
    val date = day.plannedDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
    return when {
        date == null -> stringResource(R.string.day_weather_add_date)
        day.forecastTooFarAhead() ->
            stringResource(
                R.string.day_weather_from,
                date
                    .minusDays((OpenMeteoWeatherForecastProvider.FORECAST_DAYS - 1).toLong())
                    .toString()
                    .missionPlanDateLabel()
                    .orEmpty(),
            )
        else -> weather?.message ?: stringResource(R.string.day_weather_tap_to_load)
    }
}

private fun wetLabel(condition: PhoneHikeCondition): Int =
    when (condition) {
        PhoneHikeCondition.SNOW -> R.string.hike_event_snow
        PhoneHikeCondition.STORM -> R.string.hike_event_storm
        else -> R.string.hike_event_rain
    }

private val LINE_HEIGHT = 36.dp
