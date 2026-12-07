package com.glancemap.glancemapcompanionapp.routes

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.hike.hikeClockLabel
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** One line under the trip's title: "7 – 9 Dec · 3 days · 1 hiker". */
@Composable
internal fun MissionAdventure.adventureSchedule(dayCount: Int): String {
    val locale = LocalLocale.current.platformLocale
    return listOfNotNull(
        missionDateRange(startDate.toLocalDateOrNull(), endDate.toLocalDateOrNull(), locale),
        pluralStringResource(R.plurals.adventure_day_count, dayCount, dayCount),
        pluralStringResource(R.plurals.adventure_hiker_count, people, people),
    ).joinToString(" · ")
}

/**
 * The trip's dates as short as they read clearly: "7 – 9 Dec" within a month, "28 Nov – 2 Dec" within a year,
 * and with the years when the trip crosses one. Null without dates.
 */
internal fun missionDateRange(
    start: LocalDate?,
    end: LocalDate?,
    locale: Locale,
): String? {
    val dayMonth = DateTimeFormatter.ofPattern("d MMM", locale)
    val withYear = DateTimeFormatter.ofPattern("d MMM yyyy", locale)
    return when {
        start == null || end == null -> (start ?: end)?.format(dayMonth)
        start == end -> start.format(dayMonth)
        start.year != end.year -> "${start.format(withYear)} – ${end.format(withYear)}"
        start.month == end.month -> "${start.dayOfMonth} – ${end.format(dayMonth)}"
        else -> "${start.format(dayMonth)} – ${end.format(dayMonth)}"
    }
}

private fun String?.toLocalDateOrNull(): LocalDate? = this?.let { runCatching { LocalDate.parse(it) }.getOrNull() }

/**
 * The trip's Update weather, as the Activity header's weather icon: a cloud with a refresh arrow and when the
 * forecasts were fetched (red when an older saved one stands in), a spinner while any day loads. Same callback
 * and rule as the old button: it needs a day with a forecast date.
 */
@Composable
internal fun MissionTripWeatherButton(
    uiState: MissionPlanUiState,
    onUpdate: () -> Unit,
) {
    val weather = uiState.weatherByDayId.values
    val samples = weather.flatMap { it.samples }
    val savedAt = samples.mapNotNull { it.forecast?.fetchedAtEpochMillis }.maxOrNull()
    val canUpdate = uiState.planDays.any { it.hasForecastDate() }
    if (weather.any(MissionDayWeatherUiState::isLoading)) {
        Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
        }
        return
    }
    IconButton(onClick = onUpdate, enabled = canUpdate, modifier = Modifier.size(48.dp).testTag("trip-weather")) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(22.dp)) {
                Icon(Icons.Default.Cloud, stringResource(R.string.recap_update_weather), Modifier.size(22.dp))
                Icon(
                    Icons.Default.Refresh,
                    null,
                    Modifier
                        .size(11.dp)
                        .align(Alignment.BottomEnd)
                        .background(MaterialTheme.colorScheme.surface, CircleShape),
                )
            }
            savedAt?.let { TripWeatherFetched(it, samples.any(MissionDayWeatherSampleUi::isStale)) }
        }
    }
}

@Composable
private fun TripWeatherFetched(
    fetchedAtEpochMillis: Long,
    stale: Boolean,
) {
    val zone = ZoneId.systemDefault()
    val label = hikeClockLabel(Instant.ofEpochMilli(fetchedAtEpochMillis), zone, LocalDate.now(zone))
    val description =
        stringResource(if (stale) R.string.hike_forecast_stale else R.string.hike_forecast_updated, label)
    Text(
        label,
        style = MaterialTheme.typography.labelSmall,
        color = if (stale) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        modifier = Modifier.testTag("trip-weather-updated").semantics { contentDescription = description },
    )
}
