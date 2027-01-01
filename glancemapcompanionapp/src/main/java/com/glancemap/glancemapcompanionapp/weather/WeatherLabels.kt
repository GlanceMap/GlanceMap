package com.glancemap.glancemapcompanionapp.weather

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.glancemap.glancemapcompanionapp.R

/** Shared text for the Weather page's condition values. */

@Composable
internal fun weatherLevelLabel(level: WeatherLevel): String =
    stringResource(
        when (level) {
            WeatherLevel.LOW -> R.string.route_weather_level_low
            WeatherLevel.MEDIUM -> R.string.route_weather_level_medium
            WeatherLevel.HIGH -> R.string.route_weather_level_high
        },
    )

@Composable
internal fun weatherCompassLabel(degrees: Double?): String? =
    weatherCompassPoint(degrees)?.let { point ->
        stringResource(
            when (point) {
                WeatherCompassPoint.N -> R.string.route_weather_compass_n
                WeatherCompassPoint.NE -> R.string.route_weather_compass_ne
                WeatherCompassPoint.E -> R.string.route_weather_compass_e
                WeatherCompassPoint.SE -> R.string.route_weather_compass_se
                WeatherCompassPoint.S -> R.string.route_weather_compass_s
                WeatherCompassPoint.SW -> R.string.route_weather_compass_sw
                WeatherCompassPoint.W -> R.string.route_weather_compass_w
                WeatherCompassPoint.NW -> R.string.route_weather_compass_nw
            },
        )
    }

/** "Weather data by Open-Meteo.com", naming the chosen model when it is not Automatic. */
@Composable
internal fun weatherDataCredit(model: String?): String {
    val chosen = WeatherForecastModel.fromApiModel(model)
    return if (chosen == WeatherForecastModel.AUTOMATIC) {
        stringResource(R.string.briefing_weather_data_by_open_meteo_com)
    } else {
        stringResource(R.string.weather_data_by_open_meteo_model, stringResource(chosen.nameRes))
    }
}

/** "13 km/h SE" (or mph), or just the speed when the direction is unknown. */
@Composable
internal fun weatherWindLabel(
    speed: Double?,
    directionDegrees: Double?,
): String {
    val value = weatherWind(speed)
    return weatherCompassLabel(directionDegrees)?.let { stringResource(R.string.route_weather_wind_from, value, it) }
        ?: value
}

@Composable
internal fun weatherUvLabel(index: Double): String? {
    val value = weatherNumber(index, "")
    return weatherUvLevel(index)?.let { level ->
        stringResource(
            when (level) {
                WeatherUvLevel.LOW -> R.string.route_weather_uv_low
                WeatherUvLevel.MODERATE -> R.string.route_weather_uv_moderate
                WeatherUvLevel.HIGH -> R.string.route_weather_uv_high
                WeatherUvLevel.VERY_HIGH -> R.string.route_weather_uv_very_high
                WeatherUvLevel.EXTREME -> R.string.route_weather_uv_extreme
            },
            value,
        )
    }
}

@Composable
internal fun weatherVisibilityLabel(meters: Double): String? {
    val value = weatherDistance(meters)
    return weatherVisibilityLevel(meters)?.let { level ->
        stringResource(
            when (level) {
                WeatherVisibilityLevel.GOOD -> R.string.route_weather_visibility_good
                WeatherVisibilityLevel.MODERATE -> R.string.route_weather_visibility_moderate
                WeatherVisibilityLevel.POOR -> R.string.route_weather_visibility_poor
            },
            value,
        )
    }
}
