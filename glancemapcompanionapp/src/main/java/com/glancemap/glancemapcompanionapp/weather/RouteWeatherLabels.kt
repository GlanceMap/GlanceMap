package com.glancemap.glancemapcompanionapp.weather

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.AcUnit
import androidx.compose.material.icons.filled.BlurOn
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Grain
import androidx.compose.material.icons.filled.Thunderstorm
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material.icons.filled.WbCloudy
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.settings.PhoneClockFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
internal fun weatherConditionLabel(code: Int?): String = weatherConditionText(LocalResources.current, code)

@Composable
internal fun WeatherConditionIcon(
    code: Int?,
    modifier: Modifier = Modifier,
    contentDescription: String? = weatherConditionLabel(code),
) {
    val icon =
        when (code) {
            0, 1 -> Icons.Default.WbSunny
            2 -> Icons.Default.WbCloudy
            3 -> Icons.Default.Cloud
            45, 48 -> Icons.Default.BlurOn
            51, 53, 55, 56, 57 -> Icons.Default.Grain
            61, 63, 65, 66, 67, 80, 81, 82 -> Icons.Default.WaterDrop
            71, 73, 75, 77, 85, 86 -> Icons.Default.AcUnit
            95, 96, 99 -> Icons.Default.Thunderstorm
            else -> Icons.AutoMirrored.Filled.HelpOutline
        }
    Icon(icon, contentDescription, modifier, tint = MaterialTheme.colorScheme.primary)
}

internal fun weatherNumber(
    value: Double?,
    suffix: String,
    decimals: Int = 0,
): String {
    val finite = value?.takeIf(Double::isFinite) ?: return "—"
    return String.format(Locale.getDefault(), "%.${decimals}f", finite) + suffix
}

internal fun weatherClock(value: String?): String {
    val time = weatherTime(value)?.toLocalTime() ?: return "—"
    return time.format(PhoneClockFormat.time)
}

@Composable
internal fun weatherDayLabel(
    date: LocalDate?,
    today: LocalDate?,
): String =
    when {
        date == null -> "—"
        date == today -> stringResource(R.string.route_weather_today)
        date == today?.plusDays(1) -> stringResource(R.string.route_weather_tomorrow)
        else -> date.format(DateTimeFormatter.ofPattern("EEE d MMM", LocalConfiguration.current.locales[0]))
    }

@Composable
internal fun weatherPointLabel(location: WeatherForecastLocation): String =
    when (location.label) {
        "Route start" -> stringResource(R.string.weather_location_route_start)
        "Planned day start" -> stringResource(R.string.weather_location_planned_day_start)
        "Current route position" -> stringResource(R.string.weather_location_current_route_position)
        stringResource(R.string.weather_current_location),
        stringResource(R.string.weather_selected_location),
        -> weatherCoordinates(location)
        else -> location.label
    }

/** The point's own name, else the town or area around a generic point, else its coordinates. */
@Composable
internal fun weatherPlaceTitle(location: WeatherForecastLocation): String {
    val pointLabel = weatherPointLabel(location)
    return if (pointLabel == weatherCoordinates(location)) location.placeName ?: pointLabel else pointLabel
}

@Composable
internal fun weatherCoordinates(location: WeatherForecastLocation): String {
    val locale = LocalConfiguration.current.locales[0]
    return String.format(locale, "%.4f, %.4f", location.latitude, location.longitude)
}
