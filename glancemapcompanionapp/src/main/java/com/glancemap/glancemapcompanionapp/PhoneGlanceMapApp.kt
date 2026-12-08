package com.glancemap.glancemapcompanionapp

import android.app.Application
import android.content.res.Configuration
import com.glancemap.glancemapcompanionapp.localization.PhoneAppLanguageSettings
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxSettingsPreferences
import com.glancemap.glancemapcompanionapp.map.offline.PhoneCustomThemes
import com.glancemap.glancemapcompanionapp.map.recording.PhoneExternalHeartRate
import com.glancemap.glancemapcompanionapp.map.settings.PhoneGeneralSettingsPreferences

class PhoneGlanceMapApp : Application() {
    override fun onCreate() {
        super.onCreate()
        PhoneAppLanguageSettings.initialize(this)
        PhoneCustomThemes.initialize(this)
        // Publishes the stored elevation filter before guidance or a hike plan builds its first session.
        PhoneMapGpxSettingsPreferences(this).load()
        // Publishes the clock format, weather units and forecast model before any screen or forecast request.
        PhoneGeneralSettingsPreferences(this).load()
        // Follows the recording session so a linked heart-rate strap connects while REC runs.
        PhoneExternalHeartRate.initialize(this)
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        PhoneAppLanguageSettings.applyLegacy(this, newConfig)
    }
}
