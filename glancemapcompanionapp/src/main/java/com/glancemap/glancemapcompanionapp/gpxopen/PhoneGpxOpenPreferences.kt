package com.glancemap.glancemapcompanionapp.gpxopen

import android.content.Context
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPoiSettingsPreferences

/** Remembers the last destinations and Show on map. The folder and activity start afresh for each file. */
internal class PhoneGpxOpenPreferences(
    context: Context,
) {
    private val appContext = context.applicationContext
    private val preferences = appContext.getSharedPreferences("phone_gpx_open", Context.MODE_PRIVATE)

    fun load(): PhoneGpxOpenChoices =
        PhoneGpxOpenChoices(
            save = preferences.getBoolean(KEY_SAVE, true),
            send = preferences.getBoolean(KEY_SEND, false),
            showOnMap = preferences.getBoolean(KEY_SHOW_ON_MAP, true),
            savePois = PhoneMapPoiSettingsPreferences(appContext).load().linkGpxWaypointPoiFolders,
        )

    fun save(choices: PhoneGpxOpenChoices) {
        preferences
            .edit()
            .putBoolean(KEY_SAVE, choices.save)
            .putBoolean(KEY_SEND, choices.send)
            .putBoolean(KEY_SHOW_ON_MAP, choices.showOnMap)
            .apply()
    }

    private companion object {
        const val KEY_SAVE = "save"
        const val KEY_SEND = "send"
        const val KEY_SHOW_ON_MAP = "show_on_map"
    }
}
