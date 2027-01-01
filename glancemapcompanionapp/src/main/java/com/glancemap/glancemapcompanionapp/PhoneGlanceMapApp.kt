package com.glancemap.glancemapcompanionapp

import android.app.Application
import android.content.res.Configuration
import com.glancemap.glancemapcompanionapp.diagnostics.PhoneCrashStore
import com.glancemap.glancemapcompanionapp.health.HealthConnectAutoSend
import com.glancemap.glancemapcompanionapp.livetracking.LiveTrackingWithRecording
import com.glancemap.glancemapcompanionapp.localization.PhoneAppLanguageSettings
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxSettingsPreferences
import com.glancemap.glancemapcompanionapp.map.offline.PhoneCustomThemes
import com.glancemap.glancemapcompanionapp.map.recording.PhoneExternalHeartRate
import com.glancemap.glancemapcompanionapp.map.settings.PhoneGeneralSettingsPreferences
import com.glancemap.glancemapcompanionapp.routes.StoredRecordingUpdates

class PhoneGlanceMapApp : Application() {
    override fun onCreate() {
        super.onCreate()
        // First, so a crash in anything below is kept for the next diagnostics report.
        PhoneCrashStore.install(this)
        PhoneAppLanguageSettings.initialize(this)
        PhoneCustomThemes.initialize(this)
        // Publishes the stored elevation filter before guidance or a hike plan builds its first session.
        PhoneMapGpxSettingsPreferences(this).load()
        // Publishes the clock format, weather units and forecast model before any screen or forecast request.
        PhoneGeneralSettingsPreferences(this).load()
        // Follows the recording session so a linked heart-rate strap connects while REC runs.
        PhoneExternalHeartRate.initialize(this)
        // Follows it too, for "Start with REC".
        LiveTrackingWithRecording.initialize(this)
        // Here, so a recording that arrives from the watch while the app is closed is noticed too.
        StoredRecordingUpdates.setListener { routeId, fromWatch ->
            HealthConnectAutoSend.get(this).onRecordingStored(routeId, fromWatch)
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        PhoneAppLanguageSettings.applyLegacy(this, newConfig)
    }
}
