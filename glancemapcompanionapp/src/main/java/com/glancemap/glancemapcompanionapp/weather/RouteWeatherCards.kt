package com.glancemap.glancemapcompanionapp.weather

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import java.time.LocalDate

/** A day row; tapping it opens the morning / afternoon / evening / night split. */
@Composable
internal fun WeatherDayRow(
    forecast: WeatherForecast,
    day: WeatherDailyOutlook,
    today: LocalDate?,
    expanded: Boolean,
    onToggle: () -> Unit,
) {
    val expansion = stringResource(if (expanded) R.string.route_weather_expanded else R.string.route_weather_collapsed)
    val date = weatherDate(day.date)
    Column(
        Modifier
            .fillMaxWidth()
            .testTag("weather-day-${day.date}")
            .clickable(role = Role.Button, onClick = onToggle)
            .semantics { stateDescription = expansion }
            .padding(vertical = 10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(weatherDayLabel(date, today), Modifier.width(84.dp), style = MaterialTheme.typography.bodyMedium)
            WeatherNotableRain(day.precipitationProbabilityPercent, Modifier.width(40.dp), TextAlign.End)
            WeatherConditionIcon(day.weatherCode, Modifier.padding(horizontal = 10.dp).size(22.dp))
            Text(
                weatherDayNoteText(forecast.dayNote(day)),
                Modifier.weight(1f),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                weatherTemperature(day.minimumTemperatureCelsius),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                weatherTemperature(day.maximumTemperatureCelsius),
                Modifier.padding(start = 6.dp),
                style = MaterialTheme.typography.bodyMedium,
            )
            Icon(
                if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                null,
                Modifier.padding(start = 6.dp).size(20.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (expanded && date != null) {
            WeatherDayParts(forecast.weatherDayParts(date))
        }
    }
    HorizontalDivider()
}

/** "Storm risk", "8 cm snow", "5 mm" or "Dry", then gusts when they are strong. */
@Composable
private fun weatherDayNoteText(note: WeatherDayNote): String {
    val wet =
        when {
            note.storm -> stringResource(R.string.route_weather_day_storm)
            note.snowCentimeters != null ->
                stringResource(R.string.route_weather_day_snow, weatherSnow(note.snowCentimeters))
            note.rainMillimeters != null -> weatherRain(note.rainMillimeters)
            else -> stringResource(R.string.route_weather_day_dry)
        }
    val gusts =
        note.gustKilometersPerHour?.let {
            stringResource(R.string.route_weather_day_gusts, weatherWind(it, withUnit = false))
        }
    return listOfNotNull(wet, gusts).joinToString(" · ")
}

@Composable
private fun WeatherDayParts(parts: List<WeatherDayPart>) {
    if (parts.isEmpty()) {
        Text(
            stringResource(R.string.route_weather_no_hours),
            Modifier.padding(top = 8.dp),
            style = MaterialTheme.typography.bodySmall,
        )
        return
    }
    Row(Modifier.fillMaxWidth().padding(top = 8.dp)) {
        parts.forEach { part ->
            Column(
                modifier =
                    Modifier
                        .weight(1f)
                        .testTag("weather-day-part-${part.kind.name.lowercase()}")
                        .semantics(mergeDescendants = true) {},
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    stringResource(part.kind.labelRes()),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                WeatherConditionIcon(part.weatherCode, Modifier.size(20.dp), contentDescription = null)
                WeatherPartCondition(part.weatherCode)
                Text(weatherTemperatureRange(part), style = MaterialTheme.typography.bodyMedium)
                WeatherNotableRain(part.rainChancePercent)
            }
        }
    }
}

/**
 * The period's condition in one short word under its icon, so drizzle dots are not read as snow. The visible word
 * comes from a short set that fits a quarter-width column on one line; screen readers get the full condition name.
 */
@Composable
internal fun WeatherPartCondition(code: Int?) {
    val fullName = weatherConditionLabel(code)
    Text(
        code?.let(::weatherPartConditionRes)?.let { stringResource(it) } ?: "—",
        Modifier.fillMaxWidth().padding(horizontal = 2.dp).semantics { contentDescription = fullName },
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

/** Short names grouped like [WeatherConditionIcon]'s icons; rain showers keep their own word. */
internal fun weatherPartConditionRes(code: Int): Int? =
    when (code) {
        0, 1 -> R.string.route_weather_part_clear
        2 -> R.string.route_weather_part_some_cloud
        3 -> R.string.route_weather_part_cloudy
        45, 48 -> R.string.route_weather_part_fog
        51, 53, 55, 56, 57 -> R.string.route_weather_part_drizzle
        61, 63, 65, 66, 67 -> R.string.route_weather_part_rain
        80, 81, 82 -> R.string.route_weather_part_showers
        71, 73, 75, 77, 85, 86 -> R.string.route_weather_part_snow
        95, 96, 99 -> R.string.route_weather_part_storm
        else -> null
    }

/** Rain chance in the accent colour, or an empty line of the same height when it is not notable. */
@Composable
internal fun WeatherNotableRain(
    percent: Double?,
    modifier: Modifier = Modifier,
    textAlign: TextAlign? = null,
) {
    Text(
        if (isNotableRainChance(percent)) weatherNumber(percent, "%") else "",
        modifier,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.primary,
        textAlign = textAlign,
        minLines = 1,
    )
}

@Composable
private fun weatherRange(
    low: String,
    high: String,
): String = stringResource(R.string.route_weather_range, low, high)

@Composable
private fun weatherTemperatureRange(part: WeatherDayPart): String {
    val low = weatherTemperatureNumber(part.minimumTemperatureCelsius)
    val high = weatherTemperatureNumber(part.maximumTemperatureCelsius)
    return if (low == high) "$high°" else weatherRange(low, "$high°")
}

private fun WeatherDayPartKind.labelRes(): Int =
    when (this) {
        WeatherDayPartKind.MORNING -> R.string.route_weather_morning
        WeatherDayPartKind.AFTERNOON -> R.string.route_weather_afternoon
        WeatherDayPartKind.EVENING -> R.string.route_weather_evening
        WeatherDayPartKind.NIGHT -> R.string.route_weather_night
    }
