package com.glancemap.glancemapcompanionapp.weather

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AcUnit
import androidx.compose.material.icons.filled.Air
import androidx.compose.material.icons.filled.Landscape
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material.icons.filled.Thunderstorm
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import java.time.LocalDate
import kotlin.math.roundToInt

private data class WeatherDetailTile(
    val icon: ImageVector,
    val label: String,
    val value: String,
    val supporting: String?,
)

/**
 * Two-column tiles for the selected hour (or now). Rain and wind are always shown; every other
 * tile appears only when the forecast has its data and, for the higher level, when it is above the point.
 */
@Composable
internal fun weatherDetailsGrid(
    forecast: WeatherForecast,
    selection: RouteWeatherSelection,
    title: String,
) {
    val tiles =
        listOfNotNull(
            rainTile(selection),
            windTile(selection),
            zeroLevelTile(selection, forecast.placeElevationMeters()),
            higherUpTile(selection.hour?.upperAboveOrNull(forecast.placeElevationMeters())),
            stormTile(selection),
            visibilityTile(selection),
            snowTile(selection.hour),
            uvTile(forecast, selection.hour),
        )
    Column(
        Modifier.fillMaxWidth().testTag("weather-selected-details"),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(title, style = MaterialTheme.typography.titleSmall)
        // Tiles in a row share the taller one's height; an odd last tile spans the row.
        tiles.chunked(2).forEach { row ->
            Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { tile -> weatherDetailTile(tile, Modifier.weight(1f).fillMaxHeight()) }
            }
        }
    }
}

@Composable
private fun weatherDetailTile(
    tile: WeatherDetailTile,
    modifier: Modifier,
) {
    Surface(
        modifier = modifier.semantics(mergeDescendants = true) {},
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Column(Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Icon(tile.icon, null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    tile.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(tile.value, style = MaterialTheme.typography.titleSmall)
            tile.supporting?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun rainTile(selection: RouteWeatherSelection): WeatherDetailTile {
    val chance = weatherNumber(selection.rainChance, "%")
    val amount = selection.hour?.precipitationMillimeters
    return WeatherDetailTile(
        Icons.Default.WaterDrop,
        stringResource(R.string.route_weather_rain),
        amount?.let { stringResource(R.string.route_weather_value_pair, chance, weatherNumber(it, " mm", 1)) }
            ?: chance,
        selection.feelsLike?.let { stringResource(R.string.route_weather_feels_like, weatherNumber(it, "°")) },
    )
}

@Composable
private fun windTile(selection: RouteWeatherSelection) =
    WeatherDetailTile(
        Icons.Default.Air,
        stringResource(R.string.route_weather_wind),
        weatherWindLabel(selection.wind, selection.windDirection),
        selection.gusts?.let { stringResource(R.string.route_weather_gusts, weatherNumber(it, " km/h")) },
    )

@Composable
private fun zeroLevelTile(
    selection: RouteWeatherSelection,
    placeElevation: Double?,
): WeatherDetailTile? {
    val level = selection.freezingLevel?.takeIf(Double::isFinite) ?: return null
    val relation =
        placeElevation?.let {
            stringResource(
                if (level >= it) R.string.route_weather_zero_level_above else R.string.route_weather_zero_level_below,
            )
        }
    return WeatherDetailTile(
        Icons.Default.Thermostat,
        stringResource(R.string.route_weather_zero_level),
        weatherNumber(level, " m"),
        relation,
    )
}

@Composable
private fun higherUpTile(upper: WeatherUpperAirOutlook?): WeatherDetailTile? {
    val level = upper ?: return null
    val height = weatherNumber(level.heightMeters?.let { (it / 100.0).roundToInt() * 100.0 }, " m")
    return WeatherDetailTile(
        Icons.Default.Landscape,
        stringResource(R.string.route_weather_higher_up, height),
        stringResource(
            R.string.route_weather_value_pair,
            weatherNumber(level.temperatureCelsius, "°"),
            weatherNumber(level.windSpeedKilometersPerHour, " km/h"),
        ),
        weatherCompassLabel(level.windDirectionDegrees)?.let {
            stringResource(R.string.route_weather_wind_from_direction, it)
        },
    )
}

@Composable
private fun stormTile(selection: RouteWeatherSelection): WeatherDetailTile? =
    weatherStormRisk(selection.hour?.capeJoulesPerKilogram, selection.code)?.let { level ->
        WeatherDetailTile(
            Icons.Default.Thunderstorm,
            stringResource(R.string.route_weather_storm_risk),
            weatherLevelLabel(level),
            null,
        )
    }

@Composable
private fun visibilityTile(selection: RouteWeatherSelection): WeatherDetailTile? {
    val value = selection.visibility?.let { weatherVisibilityLabel(it) } ?: return null
    return WeatherDetailTile(
        Icons.Default.Visibility,
        stringResource(R.string.route_weather_visibility),
        value,
        selection.hour?.lowCloudCoverPercent?.let {
            stringResource(R.string.route_weather_low_cloud, weatherNumber(it, "%"))
        },
    )
}

/** Only when there is snow on the ground or falling this hour. */
@Composable
private fun snowTile(hour: WeatherHourlyOutlook?): WeatherDetailTile? {
    val depth = hour?.snowDepthMeters?.takeIf { it.isFinite() && it > 0.0 }
    val falling = hour?.snowfallCentimeters?.takeIf { it.isFinite() && it >= SNOWFALL_SHOWN_CENTIMETERS }
    if (depth == null && falling == null) return null
    val fallingText = falling?.let { stringResource(R.string.route_weather_snowfall_hour, weatherNumber(it, " cm", 1)) }
    return WeatherDetailTile(
        Icons.Default.AcUnit,
        stringResource(R.string.route_weather_snow),
        depth?.let { stringResource(R.string.route_weather_snow_on_ground, weatherSnowDepth(it)) }
            ?: checkNotNull(fallingText),
        fallingText.takeIf { depth != null },
    )
}

@Composable
private fun uvTile(
    forecast: WeatherForecast,
    hour: WeatherHourlyOutlook?,
): WeatherDetailTile? {
    val index = hour?.uvIndex?.takeIf(Double::isFinite) ?: return null
    val date = weatherTime(hour.timeIso8601)?.toLocalDate() ?: LocalDate.MIN
    val peak = forecast.uvPeak(date)?.takeIf { it.index > index }
    return WeatherDetailTile(
        Icons.Default.WbSunny,
        stringResource(R.string.route_weather_uv),
        weatherUvLabel(index) ?: weatherNumber(index, ""),
        peak?.let {
            stringResource(R.string.route_weather_uv_peak, weatherNumber(it.index, ""), weatherClock(it.timeIso8601))
        },
    )
}

private const val SNOWFALL_SHOWN_CENTIMETERS = 0.1
