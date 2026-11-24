package com.glancemap.glancemapcompanionapp.weather

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AcUnit
import androidx.compose.material.icons.filled.Air
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import java.time.LocalDate

/** One line for the selected hour (or now): rain, wind with gusts, freezing level, low visibility. */
@Composable
internal fun weatherSelectedDetails(selection: RouteWeatherSelection) {
    HorizontalDivider()
    FlowRow(
        modifier = Modifier.fillMaxWidth().testTag("weather-selected-details").padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        weatherDetail(
            Icons.Default.WaterDrop,
            stringResource(R.string.route_weather_rain),
            weatherNumber(selection.rainChance, "%"),
        )
        weatherDetail(
            Icons.Default.Air,
            stringResource(R.string.route_weather_wind),
            weatherRange(weatherNumber(selection.wind, ""), weatherNumber(selection.gusts, " km/h")),
        )
        weatherDetail(
            Icons.Default.AcUnit,
            stringResource(R.string.route_weather_freezing),
            weatherNumber(selection.freezingLevel, " m"),
        )
        if (isLowWeatherVisibility(selection.visibility)) {
            weatherDetail(
                Icons.Default.VisibilityOff,
                stringResource(R.string.route_weather_visibility),
                weatherNumber(selection.visibility?.div(METERS_PER_KILOMETER), " km", 1),
                MaterialTheme.colorScheme.error,
            )
        }
    }
    HorizontalDivider()
}

@Composable
private fun weatherDetail(
    icon: ImageVector,
    label: String,
    value: String,
    color: Color = Color.Unspecified,
) {
    Row(
        modifier = Modifier.semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(
            icon,
            label,
            Modifier.size(16.dp),
            tint = if (color == Color.Unspecified) MaterialTheme.colorScheme.onSurfaceVariant else color,
        )
        Text(value, style = MaterialTheme.typography.bodyMedium, color = color)
    }
}

/** A day row; tapping it opens the morning / afternoon / evening / night split. */
@Composable
internal fun weatherDayRow(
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
            Text(weatherDayLabel(date, today), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            weatherNotableRain(day.precipitationProbabilityPercent, Modifier.width(40.dp), TextAlign.End)
            weatherConditionIcon(day.weatherCode, Modifier.padding(horizontal = 10.dp).size(22.dp))
            Text(
                weatherNumber(day.minimumTemperatureCelsius, "°"),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                weatherNumber(day.maximumTemperatureCelsius, "°"),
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
            weatherDayParts(forecast.weatherDayParts(date))
        }
    }
    HorizontalDivider()
}

@Composable
private fun weatherDayParts(parts: List<WeatherDayPart>) {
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
                weatherConditionIcon(part.weatherCode, Modifier.size(20.dp))
                Text(weatherTemperatureRange(part), style = MaterialTheme.typography.bodyMedium)
                weatherNotableRain(part.rainChancePercent)
            }
        }
    }
}

/** Rain chance in the accent colour, or an empty line of the same height when it is not notable. */
@Composable
internal fun weatherNotableRain(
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
    val low = weatherNumber(part.minimumTemperatureCelsius, "")
    val high = weatherNumber(part.maximumTemperatureCelsius, "")
    return if (low == high) "$high°" else weatherRange(low, "$high°")
}

private fun WeatherDayPartKind.labelRes(): Int =
    when (this) {
        WeatherDayPartKind.MORNING -> R.string.route_weather_morning
        WeatherDayPartKind.AFTERNOON -> R.string.route_weather_afternoon
        WeatherDayPartKind.EVENING -> R.string.route_weather_evening
        WeatherDayPartKind.NIGHT -> R.string.route_weather_night
    }

private const val METERS_PER_KILOMETER = 1000.0
