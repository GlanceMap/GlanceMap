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
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Terrain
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.settings.PhoneClockFormat

@Composable
internal fun RouteWeatherScreen(
    state: RouteWeatherScreenState,
    onBack: () -> Unit,
    sourceControls: WeatherSourceControls,
    onLoadWeather: (Boolean) -> Unit,
    historyActions: WeatherHistoryActions = WeatherHistoryActions(),
) {
    var settingsOpen by rememberSaveable { mutableStateOf(false) }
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
            IconButton(onClick = { settingsOpen = true }) {
                Icon(Icons.Default.Settings, stringResource(R.string.weather_settings_title))
            }
            if (state.savedForecasts.isNotEmpty()) {
                WeatherHistoryButton(state.savedForecasts, historyActions)
            }
            IconButton(
                onClick = { onLoadWeather(true) },
                enabled = state.placeLabel != null && !state.weather.isLoading,
            ) {
                Icon(Icons.Default.Refresh, stringResource(R.string.briefing_refresh_weather))
            }
        }
        WeatherSourceRow(state.source, sourceControls.onChoose)
        sourceControls.searchContent()
        WeatherPlaceAndStatus(state)
        Column(
            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            WeatherLoadStatus(state, onLoadWeather)
            state.weather.forecast?.let { forecast ->
                RouteWeatherForecastContent(forecast, state.isSavedSnapshot)
            }
            WeatherAttribution(state.weather.forecast?.model)
        }
    }
    if (settingsOpen) {
        // A new model reloads the shown place; a saved snapshot or an empty page stays as it is.
        WeatherSettingsSheet(onDismiss = { settingsOpen = false }) {
            if (state.placeLabel != null && !state.isSavedSnapshot) onLoadWeather(true)
        }
    }
}

/** Route weather lives in the Activity, which times each point to the planned arrival. */
internal enum class WeatherSource { HERE, MAP, SEARCH }

/** What the source chips do, and what Search shows under them while it is open. */
internal data class WeatherSourceControls(
    val onChoose: (WeatherSource) -> Unit,
    val searchContent: @Composable () -> Unit = {},
)

@Composable
private fun WeatherSourceRow(
    selected: WeatherSource?,
    onChooseSource: (WeatherSource) -> Unit,
) {
    Row(
        modifier = Modifier.padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        WeatherSourceChip(
            selected == WeatherSource.HERE,
            R.string.weather_source_here,
            Icons.Default.MyLocation,
            { onChooseSource(WeatherSource.HERE) },
        )
        WeatherSourceChip(
            selected == WeatherSource.MAP,
            R.string.weather_source_map,
            Icons.Default.Place,
            { onChooseSource(WeatherSource.MAP) },
        )
        WeatherSourceChip(
            selected == WeatherSource.SEARCH,
            R.string.weather_source_search,
            Icons.Default.Search,
            { onChooseSource(WeatherSource.SEARCH) },
        )
    }
}

@Composable
private fun WeatherSourceChip(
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

/** Where the forecast is for and at what height, then one muted line with the update date and time and cache state. */
@Composable
private fun WeatherPlaceAndStatus(state: RouteWeatherScreenState) {
    val forecast = state.weather.forecast
    if (forecast == null && state.placeLabel == null) return
    Column(Modifier.padding(horizontal = 4.dp).padding(bottom = 12.dp)) {
        WeatherPlaceLine(state, forecast)
        if (forecast != null) WeatherStatusLine(forecast, state.weather.isCached, state.isSavedSnapshot)
        if (state.weather.isStale) {
            Text(
                stringResource(R.string.briefing_showing_a_cached_forecast_unable_to_update),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
    }
}

/** The height follows the app's elevation icon, so the number explains itself; TalkBack reads the word instead. */
@Composable
private fun WeatherPlaceLine(
    state: RouteWeatherScreenState,
    forecast: WeatherForecast?,
) {
    val place = forecast?.let { weatherPlaceName(state.isSavedSnapshot, it) } ?: state.placeLabel.orEmpty()
    val height = forecast?.placeElevationMeters()?.let { weatherHeight(it) }
    val placeBeforeHeight = stringResource(R.string.route_weather_location, place, "")
    val elevationWord = stringResource(R.string.map_popup_stat_elevation)
    Text(
        text =
            buildAnnotatedString {
                if (height == null) {
                    append(place)
                } else {
                    append(placeBeforeHeight)
                    appendInlineContent(ELEVATION_ICON_ID, elevationWord)
                    // No line break between the icon and its number.
                    append("\u00A0$height")
                }
            },
        style = MaterialTheme.typography.bodyMedium,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        inlineContent =
            mapOf(
                ELEVATION_ICON_ID to
                    InlineTextContent(ELEVATION_ICON_SIZE) {
                        Icon(
                            Icons.Default.Terrain,
                            contentDescription = null,
                            modifier = Modifier.fillMaxSize(),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    },
            ),
    )
}

@Composable
private fun weatherPlaceName(
    isSavedSnapshot: Boolean,
    forecast: WeatherForecast,
): String {
    val location = forecast.location
    // Town or area first for generic points ("Here", a bare map point), next to the coordinates.
    val coordinates = weatherCoordinates(location)
    val title = weatherPlaceTitle(location)
    val area = location.placeName?.takeIf { it != title }
    val showCoordinates = title != coordinates && (isSavedSnapshot || title == location.placeName)
    return listOfNotNull(title, area, coordinates.takeIf { showCoordinates })
        .reduce { joined, part -> stringResource(R.string.route_weather_location, joined, part) }
}

@Composable
private fun WeatherStatusLine(
    forecast: WeatherForecast,
    isCached: Boolean,
    isSavedSnapshot: Boolean,
) {
    val updated = forecast.localWeatherTime(forecast.fetchedAtEpochMillis)
    val updatedText = updated.format(PhoneClockFormat.withDate(UPDATED_DATE_PREFIX))
    val parts =
        listOfNotNull(
            stringResource(R.string.trip_plan_updated_value, updatedText),
            when {
                isSavedSnapshot -> stringResource(R.string.trip_saved_forecast)
                isCached -> stringResource(R.string.route_weather_cached)
                else -> null
            },
        )
    Text(
        parts.joinToString(" · "),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun WeatherLoadStatus(
    state: RouteWeatherScreenState,
    onLoad: (Boolean) -> Unit,
) {
    when {
        state.isLocating || state.weather.isLoading -> {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                Text(
                    stringResource(
                        if (state.isLocating) R.string.weather_finding_location else R.string.weather_loading,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
        state.weather.forecast == null -> {
            Text(
                stringResource(
                    if (state.placeLabel == null) R.string.weather_choose_source else R.string.weather_ready_to_load,
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (state.placeLabel != null) {
                Button(onClick = { onLoad(false) }) { Text(stringResource(R.string.weather_load)) }
            }
        }
    }
    state.weather.message?.let { Text(it, color = MaterialTheme.colorScheme.error) }
}

@Composable
private fun WeatherAttribution(model: String?) {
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
        Text(weatherDataCredit(model))
    }
}

/** "Fri 27 Nov, " before the clock time, so the update always says which day it was. */
private const val UPDATED_DATE_PREFIX = "EEE d MMM, "

private const val ELEVATION_ICON_ID = "elevation"

/** A little larger than the text, and growing with it. */
private val ELEVATION_ICON_SIZE = Placeholder(1.2.em, 1.2.em, PlaceholderVerticalAlign.TextCenter)
