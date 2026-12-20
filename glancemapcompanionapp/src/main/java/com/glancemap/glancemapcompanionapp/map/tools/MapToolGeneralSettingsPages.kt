package com.glancemap.glancemapcompanionapp.map.tools

import android.text.format.DateFormat
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.health.HealthConnectSettingsPage
import com.glancemap.glancemapcompanionapp.hike.PhoneHikeBestStartSettingsPage
import com.glancemap.glancemapcompanionapp.map.compass.PhoneSensorCapabilities
import com.glancemap.glancemapcompanionapp.map.guidance.PhoneHikeSettingsPanel
import com.glancemap.glancemapcompanionapp.map.recording.PhoneRecordingAdvancedSettings
import com.glancemap.glancemapcompanionapp.map.recording.PhoneRecordingDashboardSettings
import com.glancemap.glancemapcompanionapp.map.recording.PhoneRecordingGeneralSettings
import com.glancemap.glancemapcompanionapp.map.recording.PhoneRecordingSourceSettings
import com.glancemap.glancemapcompanionapp.map.settings.MAX_PHONE_RESTING_KCAL
import com.glancemap.glancemapcompanionapp.map.settings.MIN_PHONE_RESTING_KCAL
import com.glancemap.glancemapcompanionapp.map.settings.PhoneGeneralSettings
import com.glancemap.glancemapcompanionapp.map.settings.PhoneTimeFormat
import com.glancemap.glancemapcompanionapp.map.settings.estimatedRestingKcal
import com.glancemap.glancemapcompanionapp.map.storage.PhoneOfflineStorageLocation
import com.glancemap.glancemapcompanionapp.weather.PhoneWeatherSettingsContent
import com.glancemap.glancemapcompanionapp.weather.WeatherForecastModel
import kotlin.math.roundToInt

/** REC, guidance, Weather and Health Connect pages of General settings, with their folders. */
@Composable
internal fun MapToolsActivitySettingsPages(
    section: MapToolFeatureSettingsSection,
    state: MapToolsGeneralState,
    onOpenSettingsSection: (MapToolFeatureSettingsSection) -> Unit,
    onSettingsChanged: (PhoneGeneralSettings) -> Unit,
) {
    when (section) {
        MapToolFeatureSettingsSection.GENERAL_RECORDING -> PhoneRecordingGeneralSettings(state, onOpenSettingsSection)
        MapToolFeatureSettingsSection.GENERAL_RECORDING_DASHBOARD -> PhoneRecordingDashboardSettings(state)
        MapToolFeatureSettingsSection.GENERAL_RECORDING_SOURCE -> PhoneRecordingSourceSettings(state)
        MapToolFeatureSettingsSection.GENERAL_RECORDING_ADVANCED -> PhoneRecordingAdvancedSettings(state)
        MapToolFeatureSettingsSection.GENERAL_TURN_BY_TURN ->
            PhoneHikeSettingsPanel(
                onOpenBestStart = { onOpenSettingsSection(MapToolFeatureSettingsSection.HIKE_BEST_START) },
            ) {
                onOpenSettingsSection(MapToolFeatureSettingsSection.GUIDANCE_ADVANCED)
            }
        MapToolFeatureSettingsSection.GUIDANCE_ADVANCED -> PhoneHikeSettingsPanel(advanced = true)
        MapToolFeatureSettingsSection.HIKE_BEST_START -> PhoneHikeBestStartSettingsPage()
        MapToolFeatureSettingsSection.GENERAL_WEATHER ->
            MapToolPanelColumn { PhoneWeatherSettingsContent(state.settings, onSettingsChanged) }
        MapToolFeatureSettingsSection.GENERAL_HEALTH_CONNECT ->
            MapToolPanelColumn(verticalSpacing = 4.dp) { HealthConnectSettingsPage() }
        else -> Unit
    }
}

internal fun PhoneGeneralSettings.unitsLabelResource(): Int =
    if (isMetric) {
        R.string.map_tools_settings_units_metric
    } else {
        R.string.map_tools_settings_units_imperial
    }

@Composable
internal fun MapToolsGeneralDataSettings(
    state: MapToolsGeneralState,
    onStorageChangeRequested: (PhoneOfflineStorageLocation) -> Unit,
    onStorageMigrationCancelled: () -> Unit,
) {
    MapToolPanelColumn(verticalSpacing = 8.dp) {
        Text(stringResource(R.string.map_tools_settings_storage_heading))
        MapToolsStorageSetting(
            state = state,
            onStorageChangeRequested = onStorageChangeRequested,
            onStorageMigrationCancelled = onStorageMigrationCancelled,
        )
    }
}

/** Sensor availability list at the end of REC settings > Source, collapsed behind one row. */
@Composable
internal fun MapToolsSensorCapabilities(capabilities: PhoneSensorCapabilities) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val sensors =
        listOf(
            stringResource(R.string.phone_rec_sensor_gps) to capabilities.gpsAvailable,
            stringResource(R.string.phone_sensor_compass) to capabilities.compassAvailable,
            stringResource(R.string.phone_sensor_heading) to capabilities.headingSensorAvailable,
            stringResource(R.string.phone_sensor_rotation) to capabilities.rotationVectorAvailable,
            stringResource(R.string.phone_sensor_accelerometer) to capabilities.accelerometerAvailable,
            stringResource(R.string.phone_sensor_magnetometer) to capabilities.magnetometerAvailable,
            stringResource(R.string.phone_sensor_gyroscope) to capabilities.gyroscopeAvailable,
            stringResource(R.string.phone_rec_sensor_barometer) to capabilities.barometerAvailable,
            stringResource(R.string.phone_sensor_step_detector) to capabilities.stepDetectorAvailable,
            stringResource(R.string.phone_rec_sensor_step_counter) to capabilities.stepCounterAvailable,
        )
    // Collapsed by default: the list is reference information, not a setting.
    ListItem(
        headlineContent = { Text(stringResource(R.string.map_tools_settings_sensors_heading)) },
        supportingContent = {
            Text(
                stringResource(
                    R.string.phone_sensor_capabilities_summary,
                    sensors.count { it.second },
                    sensors.size,
                ),
            )
        },
        trailingContent = {
            Icon(
                imageVector = if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                contentDescription = null,
            )
        },
        modifier = Modifier.fillMaxWidth().clickable { expanded = !expanded },
    )
    if (!expanded) return
    sensors.forEach { (label, available) ->
        ListItem(
            headlineContent = { Text(label) },
            supportingContent = {
                Text(
                    stringResource(
                        if (available) {
                            R.string.map_tools_settings_sensor_available
                        } else {
                            R.string.map_tools_settings_sensor_unavailable
                        },
                    ),
                )
            },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** The Open-Meteo forecast model, each named with what it is best at. */
@Composable
internal fun PhoneWeatherModelSetting(
    settings: PhoneGeneralSettings,
    onSettingsChanged: (PhoneGeneralSettings) -> Unit,
) {
    val options =
        WeatherForecastModel.entries.map { model ->
            val name = stringResource(model.nameRes)
            model to stringResource(R.string.weather_model_option, name, stringResource(model.hintRes))
        }
    MapToolsMapSettingPicker(
        label = stringResource(R.string.weather_model_setting),
        selectedLabel = options.first { it.first == settings.weatherModel }.second,
        options = options,
        onSelect = { model -> onSettingsChanged(settings.copy(weatherModel = model)) },
    )
}

/** System, 24-hour or 12-hour; System names the clock style the phone currently uses. */
@Composable
internal fun PhoneTimeFormatSetting(
    settings: PhoneGeneralSettings,
    onSettingsChanged: (PhoneGeneralSettings) -> Unit,
) {
    val context = LocalContext.current
    val systemIs24Hour = DateFormat.is24HourFormat(context)
    val h24 = stringResource(R.string.map_tools_settings_time_format_24)
    val h12 = stringResource(R.string.map_tools_settings_time_format_12)
    val options =
        listOf(
            PhoneTimeFormat.SYSTEM to
                stringResource(R.string.map_tools_settings_time_format_system, if (systemIs24Hour) h24 else h12),
            PhoneTimeFormat.H24 to h24,
            PhoneTimeFormat.H12 to h12,
        )
    MapToolsMapSettingPicker(
        label = stringResource(R.string.map_tools_settings_time_format),
        selectedLabel = options.first { it.first == settings.timeFormat }.second,
        options = options,
        onSelect = { format -> onSettingsChanged(settings.copy(timeFormat = format)) },
    )
}

/**
 * Resting energy for a whole day, used with the walk's active energy for each Trip Plan day's food need.
 * Until the hiker sets their own value it follows body weight; Use estimate goes back to that.
 */
@Composable
internal fun PhoneRestingEnergySetting(
    settings: PhoneGeneralSettings,
    onSettingsChanged: (PhoneGeneralSettings) -> Unit,
) {
    val estimate = settings.estimatedRestingKcal().roundToInt()
    val own = settings.restingKcalPerDay
    PhoneNumberSetting(
        label = stringResource(R.string.map_tools_settings_resting_kcal),
        value = (own ?: estimate).toFloat(),
        spec =
            PhoneNumberSpec(
                unit = stringResource(R.string.map_tools_settings_resting_kcal_unit),
                step = RESTING_KCAL_STEP,
                range = MIN_PHONE_RESTING_KCAL.toFloat()..MAX_PHONE_RESTING_KCAL.toFloat(),
                hint = if (own == null) stringResource(R.string.map_tools_settings_resting_kcal_auto) else null,
            ),
        onChange = { kcal -> onSettingsChanged(settings.copy(restingKcalPerDay = kcal.roundToInt())) },
        modifier = Modifier.testTag("settings-resting-kcal"),
    )
    if (own != null) {
        TextButton(onClick = { onSettingsChanged(settings.copy(restingKcalPerDay = null)) }) {
            Text(stringResource(R.string.map_tools_settings_resting_kcal_reset))
        }
    }
}

private const val RESTING_KCAL_STEP = 50f

/** The last rows of the General root's first group: Compass, then Weather. */
@Composable
internal fun MapToolsCompassAndWeatherRows(onOpenSettingsSection: (MapToolFeatureSettingsSection) -> Unit) {
    MapToolsSettingsSection(
        title = stringResource(R.string.map_tools_maps_compass_heading),
        summary = stringResource(R.string.map_tools_maps_compass_summary),
        onClick = { onOpenSettingsSection(MapToolFeatureSettingsSection.GENERAL_COMPASS) },
    )
    MapToolsSettingsSection(
        title = stringResource(R.string.menu_route_weather),
        summary = stringResource(R.string.weather_settings_summary),
        onClick = { onOpenSettingsSection(MapToolFeatureSettingsSection.GENERAL_WEATHER) },
    )
}
