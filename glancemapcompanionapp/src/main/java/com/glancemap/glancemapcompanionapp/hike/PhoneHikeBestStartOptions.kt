package com.glancemap.glancemapcompanionapp.hike

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.tools.MapToolsMapSettingPicker
import java.time.LocalTime
import java.time.format.DateTimeFormatter

private val startHour: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

/** The Best start page of the Activity settings, saved as soon as a choice changes. */
@Composable
internal fun PhoneHikeBestStartSettingsPage() {
    val context = LocalContext.current
    val preferences = remember(context) { PhoneHikeBestStartPreferences(context) }
    var settings by remember(preferences) { mutableStateOf(preferences.load()) }
    Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(stringResource(R.string.hike_best_start_settings_intro), style = MaterialTheme.typography.bodySmall)
        PhoneHikeBestStartOptions(settings) {
            settings = it
            preferences.save(it)
        }
    }
}

/** The start window, daylight rule, priority and days that Find best start follows. */
@Composable
internal fun PhoneHikeBestStartOptions(
    settings: PhoneHikeBestStartSettings,
    onChange: (PhoneHikeBestStartSettings) -> Unit,
) {
    val sunrise = stringResource(R.string.hike_best_start_sunrise)
    MapToolsMapSettingPicker(
        label = stringResource(R.string.hike_best_start_earliest),
        selectedLabel = settings.earliestHour?.let(::hourLabel) ?: sunrise,
        options =
            listOf<Pair<Int?, String>>(null to sunrise) + PHONE_HIKE_EARLIEST_START_HOURS.map { it to hourLabel(it) },
        onSelect = { onChange(settings.copy(earliestHour = it)) },
    )
    MapToolsMapSettingPicker(
        label = stringResource(R.string.hike_best_start_latest),
        selectedLabel = hourLabel(settings.latestHour),
        options = PHONE_HIKE_LATEST_START_HOURS.map { it to hourLabel(it) },
        onSelect = { onChange(settings.copy(latestHour = it)) },
    )
    MapToolsMapSettingPicker(
        label = stringResource(R.string.hike_best_start_daylight),
        selectedLabel = stringResource(settings.daylight.labelResource()),
        options = PhoneHikeDaylightRule.entries.map { it to stringResource(it.labelResource()) },
        onSelect = { onChange(settings.copy(daylight = it)) },
    )
    MapToolsMapSettingPicker(
        label = stringResource(R.string.hike_best_start_priority),
        selectedLabel = stringResource(settings.priority.labelResource()),
        options = PhoneHikeStartPriority.entries.map { it to stringResource(it.labelResource()) },
        onSelect = { onChange(settings.copy(priority = it)) },
    )
    MapToolsMapSettingPicker(
        label = stringResource(R.string.hike_best_start_days_label),
        selectedLabel = pluralStringResource(R.plurals.hike_best_start_days, settings.days, settings.days),
        options =
            PHONE_HIKE_BEST_START_DAYS.map { it to pluralStringResource(R.plurals.hike_best_start_days, it, it) },
        onSelect = { onChange(settings.copy(days = it)) },
    )
}

/** The Best start row's summary in the Activity settings, such as "From sunrise · Balanced · 3 days". */
@Composable
internal fun phoneHikeBestStartSummary(settings: PhoneHikeBestStartSettings): String {
    val from = settings.earliestHour?.let(::hourLabel) ?: stringResource(R.string.hike_best_start_sunrise)
    return listOf(
        stringResource(R.string.hike_best_start_from, from),
        stringResource(settings.priority.labelResource()),
        pluralStringResource(R.plurals.hike_best_start_days, settings.days, settings.days),
    ).joinToString(" · ")
}

private fun hourLabel(hour: Int): String = LocalTime.of(hour, 0).format(startHour)

@StringRes
private fun PhoneHikeDaylightRule.labelResource(): Int =
    when (this) {
        PhoneHikeDaylightRule.DAYLIGHT_ONLY -> R.string.hike_best_start_daylight_only
        PhoneHikeDaylightRule.DARK_START -> R.string.hike_best_start_dark_start
        PhoneHikeDaylightRule.IGNORE -> R.string.hike_best_start_daylight_ignore
    }

@StringRes
private fun PhoneHikeStartPriority.labelResource(): Int =
    when (this) {
        PhoneHikeStartPriority.BALANCED -> R.string.hike_best_start_balanced
        PhoneHikeStartPriority.STAY_DRY -> R.string.hike_best_start_stay_dry
        PhoneHikeStartPriority.AVOID_WIND -> R.string.hike_best_start_avoid_wind
        PhoneHikeStartPriority.AVOID_COLD -> R.string.hike_best_start_avoid_cold
        PhoneHikeStartPriority.AVOID_HEAT -> R.string.hike_best_start_avoid_heat
    }
