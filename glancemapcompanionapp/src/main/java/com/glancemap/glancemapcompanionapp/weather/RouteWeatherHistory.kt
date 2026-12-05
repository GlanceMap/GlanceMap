package com.glancemap.glancemapcompanionapp.weather

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.settings.PhoneClockFormat

@Composable
internal fun WeatherHistoryButton(
    forecasts: List<WeatherForecast>,
    actions: WeatherHistoryActions,
) {
    var open by rememberSaveable { mutableStateOf(false) }
    var confirmClear by rememberSaveable { mutableStateOf(false) }
    TextButton(onClick = { open = true }) {
        Text(stringResource(R.string.route_weather_history))
    }
    if (open) {
        AlertDialog(
            onDismissRequest = { open = false },
            title = { Text(stringResource(R.string.route_weather_history)) },
            text = {
                LazyColumn(Modifier.heightIn(max = 360.dp)) {
                    items(forecasts) { forecast ->
                        val label = weatherPlaceTitle(forecast.location)
                        val coordinates = weatherCoordinates(forecast.location)
                        val localFetchTime = forecast.localWeatherTime(forecast.fetchedAtEpochMillis)
                        val fetched = PhoneClockFormat.shortDateTime(localFetchTime)
                        val details = if (label == coordinates) fetched else "$fetched · $coordinates"
                        ListItem(
                            headlineContent = { Text(label) },
                            supportingContent = { Text(details) },
                            modifier =
                                Modifier.clickable(role = Role.Button) {
                                    open = false
                                    actions.onOpen(forecast)
                                },
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { open = false }) {
                    Text(stringResource(R.string.common_action_close))
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    open = false
                    confirmClear = true
                }) {
                    Text(stringResource(R.string.route_weather_clear_history))
                }
            },
        )
    }
    if (confirmClear) {
        WeatherClearHistoryDialog(
            onConfirm = {
                confirmClear = false
                actions.onClear()
            },
            onDismiss = { confirmClear = false },
        )
    }
}

/** Clearing deletes every saved forecast, so it always asks first. */
@Composable
private fun WeatherClearHistoryDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.route_weather_clear_history_title)) },
        text = { Text(stringResource(R.string.route_weather_clear_history_message)) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(stringResource(R.string.common_action_clear), color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.common_action_cancel))
            }
        },
    )
}
