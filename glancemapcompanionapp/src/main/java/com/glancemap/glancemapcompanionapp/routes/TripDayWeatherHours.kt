package com.glancemap.glancemapcompanionapp.routes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.weather.WeatherForecast
import com.glancemap.glancemapcompanionapp.weather.WeatherHourTile
import com.glancemap.glancemapcompanionapp.weather.WeatherHourlyOutlook
import com.glancemap.glancemapcompanionapp.weather.toHourTile
import com.glancemap.glancemapcompanionapp.weather.weatherDetailStepHours
import com.glancemap.glancemapcompanionapp.weather.withRainAmountsIfAny
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import kotlin.math.abs

/**
 * One outlook per hour from the day's planned start hour to one hour past its planned arrival, each taken from the
 * point the hiker is planned to be nearest to then. Empty without planned times, such as on a day off or a day
 * without a start.
 */
internal fun tripDayWeatherHours(weather: TripDayWeatherUiState?): List<WeatherHourlyOutlook> {
    val samples =
        weather?.samples.orEmpty().mapNotNull { sample ->
            val time = sample.scheduledTimeIso8601?.let { runCatching { LocalDateTime.parse(it) }.getOrNull() }
            val forecast = sample.forecast
            if (time == null || forecast == null) null else time to forecast
        }
    if (samples.isEmpty()) return emptyList()
    val first = samples.minOf { it.first }.truncatedTo(ChronoUnit.HOURS)
    val last = samples.maxOf { it.first }.plusHours(1)
    return generateSequence(first) { it.plusHours(1) }
        .takeWhile { !it.isAfter(last) }
        .take(MAX_HOURS)
        .mapNotNull { hour ->
            val forecast = samples.minBy { (time, _) -> abs(Duration.between(time, hour).toMinutes()) }.second
            forecast.outlookAt(hour)
        }.toList()
}

private fun WeatherForecast.outlookAt(hour: LocalDateTime): WeatherHourlyOutlook? =
    hourly.firstOrNull { outlook ->
        outlook.timeIso8601
            ?.let { runCatching { LocalDateTime.parse(it) }.getOrNull() }
            ?.truncatedTo(ChronoUnit.HOURS) == hour
    }

/**
 * Every hour for the next two days, then only every third, and beyond five days every sixth
 * ([weatherDetailStepHours]), so a day far ahead does not look more certain than it is. A day with no such hour
 * keeps its first.
 */
internal fun List<WeatherHourlyOutlook>.coarserFurtherAhead(
    today: LocalDate = LocalDate.now(),
): List<WeatherHourlyOutlook> {
    val kept =
        filter { outlook ->
            val time =
                outlook.timeIso8601?.let { runCatching { LocalDateTime.parse(it) }.getOrNull() } ?: return@filter true
            time.hour % weatherDetailStepHours(ChronoUnit.DAYS.between(today, time.toLocalDate())) == 0
        }
    return kept.ifEmpty { take(1) }
}

/**
 * The day's hours on one row that scrolls sideways, as on the weather screen: time, sky, temperature, wind
 * and a notable rain chance. While the day loads or reloads, the last hours stay or, for a day with none yet, the
 * row's last height ([TripDayWeatherHoursToggle.rowHeightPx]) is kept empty, so the sheet does not jump.
 */
@Composable
internal fun TripDayWeatherHours(
    dayId: String,
    weather: TripDayWeatherUiState?,
    toggle: TripDayWeatherHoursToggle,
) {
    val hours = remember(weather) { tripDayWeatherHours(weather).coarserFurtherAhead() }
    var last by remember(dayId) { mutableStateOf(emptyList<WeatherHourlyOutlook>()) }
    LaunchedEffect(hours) { if (hours.isNotEmpty()) last = hours }
    val waiting = weather == null || weather.isLoading
    val shown = hours.ifEmpty { last.takeIf { waiting }.orEmpty() }
    if (shown.isEmpty()) {
        if (waiting && toggle.rowHeightPx > 0) {
            Spacer(Modifier.height(with(LocalDensity.current) { toggle.rowHeightPx.toDp() }))
        }
        return
    }
    val tiles = remember(shown) { shown.map { it.toHourTile() }.withRainAmountsIfAny() }
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        modifier =
            Modifier
                .onSizeChanged { toggle.rowHeightPx = it.height }
                .testTag("day-sheet-weather-hours"),
    ) {
        itemsIndexed(shown, key = { _, outlook -> outlook.timeIso8601.orEmpty() }) { index, _ ->
            WeatherHourTile(tiles[index], isSelected = false, "day-sheet-weather-hour", onClick = null)
        }
    }
}

/** A day is at most this long; it also bounds a bad planned time. */
private const val MAX_HOURS = 24
