package com.glancemap.glancemapcompanionapp.hike

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.settings.PhoneClockFormat
import com.glancemap.glancemapcompanionapp.weather.weatherRain
import com.glancemap.glancemapcompanionapp.weather.weatherTemperature
import com.glancemap.glancemapcompanionapp.weather.weatherWind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val optionDay: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE d MMM")

/** Below this total the hike is called dry. */
private const val DRY_MILLIMETERS = 0.1

/**
 * Lists the best start of each coming day from the loaded forecasts; picking one moves the plan's start.
 * Preferences opens the Best start settings in place, and the list follows them when the dialog returns to it.
 */
@Composable
internal fun PhoneHikeBestStartDialog(
    inputs: PhoneHikeBestStartInputs,
    onPick: (Instant) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val preferences = remember(context) { PhoneHikeBestStartPreferences(context) }
    var settings by remember(preferences) { mutableStateOf(preferences.load()) }
    var editing by rememberSaveable { mutableStateOf(false) }
    val options = rememberPhoneHikeBestStarts(inputs, settings)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            val title = if (editing) R.string.hike_best_start_settings_title else R.string.hike_best_start_title
            Text(stringResource(title))
        },
        text = {
            Column(
                Modifier.testTag("hike-best-start").verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (editing) {
                    PhoneHikeBestStartOptions(settings) {
                        settings = it
                        preferences.save(it)
                    }
                } else {
                    BestStartList(options, settings, inputs.zone) { start ->
                        onPick(start)
                        onDismiss()
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { editing = !editing }) {
                val label = if (editing) R.string.common_action_done else R.string.hike_best_start_preferences
                Text(stringResource(label))
            }
        },
        dismissButton = {
            if (!editing) TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_action_cancel)) }
        },
    )
}

/**
 * The best starts for [inputs] and [settings], searched off the main thread; null until the first search ends.
 * The search runs again only when the inputs or settings change by value, not when the screen redraws, and the
 * previous options stay shown while it runs. The search time ("now") is read when a search starts and is not a
 * key, so a running clock never starts one.
 */
@Composable
internal fun rememberPhoneHikeBestStarts(
    inputs: PhoneHikeBestStartInputs,
    settings: PhoneHikeBestStartSettings,
    search: (PhoneHikeBestStartInputs, PhoneHikeBestStartSettings) -> List<PhoneHikeStartOption> = { i, s ->
        phoneHikeBestStarts(i, Instant.now(), s)
    },
): List<PhoneHikeStartOption>? {
    val options by produceState<List<PhoneHikeStartOption>?>(null, inputs, settings) {
        value = withContext(Dispatchers.Default) { search(inputs, settings) }
    }
    return options
}

@Composable
private fun BestStartList(
    options: List<PhoneHikeStartOption>?,
    settings: PhoneHikeBestStartSettings,
    zone: ZoneId,
    onPick: (Instant) -> Unit,
) {
    when {
        options == null -> CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
        options.isEmpty() -> Text(stringResource(R.string.hike_best_start_none))
        else -> {
            Text(stringResource(R.string.hike_best_start_intro), style = MaterialTheme.typography.bodySmall)
            options.forEach { option ->
                HorizontalDivider()
                OptionRow(option, settings.priority, zone) { onPick(option.start) }
            }
        }
    }
}

@Composable
private fun OptionRow(
    option: PhoneHikeStartOption,
    priority: PhoneHikeStartPriority,
    zone: ZoneId,
    onClick: () -> Unit,
) {
    val start = option.start.atZone(zone)
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 6.dp)) {
        Text(
            "${start.format(optionDay)} · ${start.format(PhoneClockFormat.time)}–" +
                option.finish.atZone(zone).format(PhoneClockFormat.time),
            style = MaterialTheme.typography.bodyLarge,
        )
        Text(
            optionDetails(option, priority).joinToString(" · "),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Why this start: rain, gusts, the feels-like temperature that matters most, then warnings and a dark finish. */
@Composable
private fun optionDetails(
    option: PhoneHikeStartOption,
    priority: PhoneHikeStartPriority,
): List<String> {
    val warnings = option.alerts.count { it !is PhoneHikeWeatherAlert.AfterSunset }
    val feels = if (priority == PhoneHikeStartPriority.AVOID_HEAT) option.maxFeelsCelsius else option.minFeelsCelsius
    val rain =
        if (option.rainMillimeters < DRY_MILLIMETERS) {
            stringResource(R.string.hike_best_start_dry)
        } else {
            stringResource(R.string.hike_best_start_rain, weatherRain(option.rainMillimeters, 1))
        }
    return listOfNotNull(
        rain,
        option.maxGustKilometersPerHour?.let { stringResource(R.string.hike_best_start_gusts, weatherWind(it)) },
        feels?.let { stringResource(R.string.hike_feels_like, weatherTemperature(it)) },
        warnings.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.hike_best_start_warnings, it, it) },
        stringResource(R.string.hike_best_start_dark).takeIf {
            option.alerts.any { it is PhoneHikeWeatherAlert.AfterSunset }
        },
    )
}
