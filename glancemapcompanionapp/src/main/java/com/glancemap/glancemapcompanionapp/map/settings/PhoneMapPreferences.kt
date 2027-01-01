package com.glancemap.glancemapcompanionapp.map.settings

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.glancemap.glancemapcompanionapp.map.compass.PhoneCompassSettingsPreferences
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineThemePreferences
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPoiSettingsPreferences
import com.glancemap.glancemapcompanionapp.map.recording.PhoneRecordingSettingsPreferences

internal data class PhoneMapPreferences(
    val compass: PhoneCompassSettingsPreferences,
    val general: PhoneGeneralSettingsPreferences,
    val recording: PhoneRecordingSettingsPreferences,
    val offlineTheme: PhoneOfflineThemePreferences,
    val map: PhoneMapSettingsPreferences,
    val source: PhoneMapSourcePreferences,
    val poi: PhoneMapPoiSettingsPreferences,
)

@Composable
internal fun rememberPhoneMapPreferences(context: Context): PhoneMapPreferences {
    val compass = remember(context) { PhoneCompassSettingsPreferences(context.applicationContext) }
    val general = remember(context) { PhoneGeneralSettingsPreferences(context.applicationContext) }
    val recording = remember(context) { PhoneRecordingSettingsPreferences(context.applicationContext) }
    val offlineTheme = remember(context) { PhoneOfflineThemePreferences(context.applicationContext) }
    val map =
        remember(context) {
            PhoneMapSettingsPreferences(context.applicationContext).also {
                addCountryMapsOnce(context.applicationContext, it)
            }
        }
    val source = remember(context) { PhoneMapSourcePreferences(context.applicationContext) }
    val poi = remember(context) { PhoneMapPoiSettingsPreferences(context.applicationContext) }
    return PhoneMapPreferences(compass, general, recording, offlineTheme, map, source, poi)
}
