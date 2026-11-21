package com.glancemap.glancemapcompanionapp.weather

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Route
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@Composable
internal fun routeWeatherScreen(
    state: RouteWeatherScreenState,
    onBack: () -> Unit,
    onChooseRoute: () -> Unit,
    onLoadWeather: (Boolean) -> Unit,
    onCurrentLocation: () -> Unit = {},
    onChooseLocation: () -> Unit = {},
) {
    Column(modifier = Modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    stringResource(R.string.common_back_to_home_content_description),
                )
            }
            Text(
                stringResource(R.string.menu_route_weather),
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.titleLarge,
            )
            IconButton(
                onClick = { onLoadWeather(true) },
                enabled = state.routeName != null && !state.isPreparingRoute && !state.weather.isLoading,
            ) {
                Icon(Icons.Default.Refresh, stringResource(R.string.briefing_refresh_weather))
            }
        }
        weatherSourceRow(
            selected = weatherSource(state),
            onHere = onCurrentLocation,
            onMap = onChooseLocation,
            onRoute = onChooseRoute,
        )
        weatherPlaceAndStatus(state)
        Column(
            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            weatherLoadStatus(state, onLoadWeather)
            state.weather.forecast?.let { forecast -> routeWeatherForecastContent(forecast) }
            weatherAttribution()
        }
    }
}

private enum class WeatherSource { HERE, MAP, ROUTE }

@Composable
private fun weatherSource(state: RouteWeatherScreenState): WeatherSource? =
    when {
        state.isRoute -> WeatherSource.ROUTE.takeIf { state.routeName != null }
        state.routeName == null -> null
        state.routeName == stringResource(R.string.weather_current_location) -> WeatherSource.HERE
        else -> WeatherSource.MAP
    }

@Composable
private fun weatherSourceRow(
    selected: WeatherSource?,
    onHere: () -> Unit,
    onMap: () -> Unit,
    onRoute: () -> Unit,
) {
    Row(
        modifier = Modifier.padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        weatherSourceChip(
            selected == WeatherSource.HERE,
            R.string.weather_source_here,
            Icons.Default.MyLocation,
            onHere,
        )
        weatherSourceChip(
            selected == WeatherSource.MAP,
            R.string.weather_source_map,
            Icons.Default.Place,
            onMap,
        )
        weatherSourceChip(
            selected == WeatherSource.ROUTE,
            R.string.weather_source_route,
            Icons.Default.Route,
            onRoute,
        )
    }
}

@Composable
private fun weatherSourceChip(
    selected: Boolean,
    label: Int,
    icon: ImageVector,
    onClick: () -> Unit,
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(stringResource(label)) },
        leadingIcon = { Icon(icon, null, Modifier.size(FilterChipDefaults.IconSize)) },
    )
}

/** Where the forecast is for, then one muted line with update time, sunset and cache state. */
@Composable
private fun weatherPlaceAndStatus(state: RouteWeatherScreenState) {
    val forecast = state.weather.forecast
    if (forecast == null && state.routeName == null) return
    Column(Modifier.padding(horizontal = 4.dp).padding(bottom = 12.dp)) {
        Text(
            weatherPlace(state, forecast),
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (forecast != null) weatherStatusLine(forecast, state.weather.isCached)
        if (state.weather.isStale) {
            Text(
                stringResource(R.string.briefing_showing_a_cached_forecast_unable_to_update),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
    }
}

@Composable
private fun weatherPlace(
    state: RouteWeatherScreenState,
    forecast: WeatherForecast?,
): String {
    val locale = LocalConfiguration.current.locales[0]
    val generic =
        setOf(
            stringResource(R.string.weather_current_location),
            stringResource(R.string.weather_selected_location),
        )
    val pointLabel =
        when (forecast?.location?.label) {
            "Route start" -> stringResource(R.string.weather_location_route_start)
            "Planned day start" -> stringResource(R.string.weather_location_planned_day_start)
            "Current route position" -> stringResource(R.string.weather_location_current_route_position)
            else -> forecast?.location?.label
        }
    return when {
        forecast == null -> state.routeName.orEmpty()
        state.isRoute && state.routeName != null ->
            stringResource(R.string.route_weather_location, state.routeName, pointLabel.orEmpty())
        pointLabel == null || pointLabel in generic ->
            String.format(locale, "%.4f, %.4f", forecast.location.latitude, forecast.location.longitude)
        else -> pointLabel
    }
}

@Composable
private fun weatherStatusLine(
    forecast: WeatherForecast,
    isCached: Boolean,
) {
    val updated = forecast.localWeatherTime(forecast.fetchedAtEpochMillis)
    val now = forecast.localWeatherTime(System.currentTimeMillis())
    val updatedText =
        updated.format(
            if (updated.toLocalDate() == now.toLocalDate()) {
                DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)
            } else {
                DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT)
            },
        )
    val sunset =
        forecast.daily
            .firstOrNull { weatherDate(it.date) == now.toLocalDate() }
            ?.sunsetIso8601
            ?.takeIf { weatherTime(it) != null }
    val parts =
        listOfNotNull(
            stringResource(R.string.mission_plan_updated_value, updatedText),
            sunset?.let { stringResource(R.string.route_weather_sunset_at, weatherClock(it)) },
            stringResource(R.string.route_weather_cached).takeIf { isCached },
        )
    Text(
        parts.joinToString(" · "),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun weatherLoadStatus(
    state: RouteWeatherScreenState,
    onLoad: (Boolean) -> Unit,
) {
    when {
        state.isPreparingRoute || state.isLocating || state.weather.isLoading -> {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                Text(
                    stringResource(
                        if (state.isLocating) {
                            R.string.weather_finding_location
                        } else if (state.isPreparingRoute) {
                            R.string.briefing_preparing_gpx_forecast_location
                        } else {
                            if (state.isRoute) R.string.briefing_loading_route_forecast else R.string.weather_loading
                        },
                    ),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
        state.weather.forecast == null -> {
            Text(
                stringResource(
                    if (state.routeName == null) {
                        R.string.weather_choose_source
                    } else {
                        if (state.isRoute) R.string.route_weather_ready_to_load else R.string.weather_ready_to_load
                    },
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (state.routeName != null) {
                Button(onClick = { onLoad(false) }) {
                    val label =
                        if (state.isRoute) R.string.briefing_load_route_weather else R.string.weather_load
                    Text(stringResource(label))
                }
            }
        }
    }
    state.weather.message?.let { Text(it, color = MaterialTheme.colorScheme.error) }
}

@Composable
private fun weatherAttribution() {
    val uriHandler = LocalUriHandler.current
    val context = LocalContext.current
    TextButton(
        onClick = {
            runCatching { uriHandler.openUri("https://open-meteo.com/") }.onFailure {
                Toast.makeText(context, R.string.briefing_unable_to_open_link, Toast.LENGTH_SHORT).show()
            }
        },
        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
    ) {
        Text(stringResource(R.string.briefing_weather_data_by_open_meteo_com))
    }
}
