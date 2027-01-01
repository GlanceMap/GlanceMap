package com.glancemap.glancemapcompanionapp.weather

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.layout.clipSheetContentAboveNavigationBar
import com.glancemap.glancemapcompanionapp.map.settings.PhoneGeneralSettings
import com.glancemap.glancemapcompanionapp.map.settings.PhoneGeneralSettingsPreferences
import com.glancemap.glancemapcompanionapp.map.tools.MapToolsMapsToggle
import com.glancemap.glancemapcompanionapp.map.tools.PhoneWeatherModelSetting

/** The weather settings, shown in General settings > Weather and in the Weather page's settings sheet. */
@Composable
internal fun PhoneWeatherSettingsContent(
    settings: PhoneGeneralSettings,
    onSettingsChanged: (PhoneGeneralSettings) -> Unit,
) {
    Text(stringResource(R.string.weather_settings_intro), style = MaterialTheme.typography.bodySmall)
    PhoneWeatherModelSetting(settings, onSettingsChanged)
    val context = LocalContext.current
    val preferences = remember(context) { WeatherSourcePreferences(context) }
    var freezingLevel by remember(preferences) { mutableStateOf(preferences.freezingLevelOnGraphs) }
    MapToolsMapsToggle(stringResource(R.string.weather_settings_freezing_level), freezingLevel) { on ->
        preferences.freezingLevelOnGraphs = on
        freezingLevel = on
    }
}

/**
 * The Weather page's gear: the same settings as General settings > Weather, without leaving the forecast. It
 * saves only the forecast model over the stored settings, and [onModelChanged] reloads the shown forecast.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun WeatherSettingsSheet(
    onDismiss: () -> Unit,
    onModelChanged: () -> Unit,
) {
    val context = LocalContext.current
    val preferences = remember(context) { PhoneGeneralSettingsPreferences(context) }
    var settings by remember(preferences) { mutableStateOf(preferences.load()) }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .clipSheetContentAboveNavigationBar()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(R.string.weather_settings_title), style = MaterialTheme.typography.titleLarge)
            PhoneWeatherSettingsContent(settings) { changed ->
                val modelChanged = changed.weatherModel != settings.weatherModel
                settings = preferences.save(preferences.load().copy(weatherModel = changed.weatherModel))
                if (modelChanged) onModelChanged()
            }
        }
    }
}
