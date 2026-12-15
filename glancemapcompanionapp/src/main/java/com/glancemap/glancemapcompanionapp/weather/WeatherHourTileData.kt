package com.glancemap.glancemapcompanionapp.weather

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R

/** One hour as the weather screen's hourly row shows it, also used by a trip day's hourly row. */
internal data class WeatherHourTileData(
    val label: String,
    val code: Int?,
    val temperature: Double?,
    val rainChance: Double?,
    val wind: Double?,
    val windDirection: Double?,
    val isNow: Boolean = false,
)

internal fun WeatherHourlyOutlook.toHourTile(): WeatherHourTileData =
    WeatherHourTileData(
        label = weatherClock(timeIso8601),
        code = weatherCode,
        temperature = temperatureCelsius,
        rainChance = precipitationProbabilityPercent,
        wind = windSpeedKilometersPerHour,
        windDirection = windDirectionDegrees,
    )

/** Time, sky, temperature, wind and a notable rain chance. Without [onClick] the tile is not selectable. */
@Composable
internal fun WeatherHourTile(
    tile: WeatherHourTileData,
    isSelected: Boolean,
    tag: String,
    onClick: (() -> Unit)?,
) {
    val content: @Composable () -> Unit = { WeatherHourTileContent(tile) }
    if (onClick == null) {
        Surface(color = Color.Transparent, modifier = Modifier.testTag(tag)) { content() }
    } else {
        Surface(
            onClick = onClick,
            shape = MaterialTheme.shapes.medium,
            color = if (isSelected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
            modifier =
                Modifier.testTag(tag).semantics {
                    selected = isSelected
                    role = Role.Tab
                },
            content = content,
        )
    }
}

@Composable
private fun WeatherHourTileContent(tile: WeatherHourTileData) {
    Column(
        modifier = Modifier.widthIn(min = 56.dp).padding(horizontal = 6.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            tile.label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (tile.isNow) FontWeight.Medium else null,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        WeatherConditionIcon(tile.code, Modifier.size(22.dp))
        Text(weatherTemperature(tile.temperature), style = MaterialTheme.typography.titleSmall)
        WeatherHourWind(tile.wind, tile.windDirection)
        WeatherNotableRain(tile.rainChance)
    }
}

/** Wind speed with an arrow pointing where the wind blows to, so it reads like a map. */
@Composable
private fun WeatherHourWind(
    speed: Double?,
    directionDegrees: Double?,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.semantics(mergeDescendants = true) {},
    ) {
        directionDegrees?.takeIf(Double::isFinite)?.let { from ->
            Icon(
                Icons.Default.ArrowUpward,
                weatherCompassLabel(from)?.let { stringResource(R.string.route_weather_wind_from_direction, it) },
                Modifier.size(12.dp).rotate((from + 180.0).toFloat()),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(
            weatherWind(speed, withUnit = false),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
