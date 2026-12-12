package com.glancemap.glancemapcompanionapp.weather

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Place
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.glancemapcompanionapp.map.search.PhoneMapSearchController
import com.glancemap.glancemapcompanionapp.map.search.PhoneMapSearchResult

/** At most this many places are listed under the Weather search field. */
private const val WEATHER_SEARCH_RESULTS = 6

/**
 * Types a town and picks one of the map search's places; [bias] ranks places near the last weather point first.
 * Local POI files are left out: Weather searches places, through the same online search as the map.
 */
@Composable
internal fun WeatherPlaceSearch(
    search: PhoneMapSearchController,
    online: Boolean,
    bias: PhoneMapCoordinate,
    onPlace: (WeatherForecastLocation) -> Unit,
) {
    val state by search.state.collectAsStateWithLifecycle()
    val focus = remember { FocusRequester() }
    LaunchedEffect(online) { search.setContext(online, emptySet()) }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp)) {
        if (!online) {
            Text(stringResource(R.string.weather_search_online_off), color = MaterialTheme.colorScheme.error)
            return@Column
        }
        OutlinedTextField(
            value = state.query,
            onValueChange = { search.edit(it, bias) },
            placeholder = { Text(stringResource(R.string.weather_search_hint)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { search.submit(bias) }),
            trailingIcon = {
                if (state.loading) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
            },
            modifier = Modifier.fillMaxWidth().focusRequester(focus).testTag("weather-search-field"),
        )
        val results = state.reply.results.take(WEATHER_SEARCH_RESULTS)
        results.forEach { result ->
            ListItem(
                headlineContent = { Text(result.label) },
                supportingContent = result.detail.takeIf(String::isNotBlank)?.let { { Text(it) } },
                leadingContent = { Icon(Icons.Default.Place, contentDescription = null) },
                modifier =
                    Modifier
                        .clickable { onPlace(result.weatherLocation()) }
                        .testTag("weather-search-result-${result.id}"),
            )
        }
        when {
            state.searched && !state.loading && results.isEmpty() && state.reply.onlineFailed ->
                Text(stringResource(R.string.map_search_online_failed), style = MaterialTheme.typography.bodySmall)
            state.searched && !state.loading && results.isEmpty() ->
                Text(stringResource(R.string.map_search_empty), style = MaterialTheme.typography.bodySmall)
            results.isNotEmpty() ->
                Text(
                    stringResource(
                        if (results.any { it.id.startsWith("ban:") }) {
                            R.string.map_search_ban_attribution
                        } else {
                            R.string.map_search_attribution
                        },
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
        }
    }
}

internal fun PhoneMapSearchResult.weatherLocation(): WeatherForecastLocation {
    val name = label.take(WEATHER_PLACE_LABEL_LIMIT)
    return WeatherForecastLocation(point.latitude, point.longitude, null, name)
}

/** Search ranks around the shown or remembered place; with neither, no region is favoured. */
internal fun weatherSearchBias(vararg places: WeatherForecastLocation?): PhoneMapCoordinate =
    places.firstNotNullOfOrNull { it }?.let { PhoneMapCoordinate(it.latitude, it.longitude) }
        ?: PhoneMapCoordinate(0.0, 0.0)

private const val WEATHER_PLACE_LABEL_LIMIT = 200
