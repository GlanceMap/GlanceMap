package com.glancemap.glancemapcompanionapp.weather

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glancemap.glancemapcompanionapp.R

/** One hour as the weather screen's hourly row shows it, also used by a trip day's hourly row. */
internal data class WeatherHourTileData(
    val label: String,
    val code: Int?,
    val temperature: Double?,
    val rainChance: Double?,
    val wind: Double?,
    val windDirection: Double?,
    /** The hour's rain or melted snow; null leaves its line out. */
    val rainMillimeters: Double? = null,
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
        rainMillimeters = precipitationMillimeters,
    )

/** Keeps the rain amounts of a row only when some hour has one, so a dry row does not end in an empty line. */
internal fun List<WeatherHourTileData>.withRainAmountsIfAny(): List<WeatherHourTileData> =
    if (any { it.hasRainAmount }) {
        map { it.copy(rainMillimeters = it.rainMillimeters ?: 0.0) }
    } else {
        map { it.copy(rainMillimeters = null) }
    }

private val WeatherHourTileData.hasRainAmount: Boolean
    get() = (rainMillimeters ?: 0.0) >= SHOWN_RAIN_MILLIMETERS

private const val SHOWN_RAIN_MILLIMETERS = 0.1

/**
 * Time, sky in an icon and a word, temperature, wind, a notable rain chance and the rain amount. Without
 * [onClick] the tile is not selectable.
 */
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
        // Wide enough for the condition word; it grows with the text size, and every hour is as wide.
        modifier = Modifier.width(with(LocalDensity.current) { 68.sp.toDp() }).padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            tile.label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (tile.isNow) FontWeight.Medium else null,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        WeatherConditionIcon(tile.code, Modifier.size(22.dp), contentDescription = null)
        WeatherPartCondition(tile.code)
        Text(weatherTemperature(tile.temperature), style = MaterialTheme.typography.titleSmall)
        WeatherHourWind(tile.wind, tile.windDirection)
        WeatherNotableRain(tile.rainChance)
        tile.rainMillimeters?.let { amount ->
            Text(
                if (tile.hasRainAmount) weatherRain(amount, decimals = 1) else "",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
            )
        }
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
