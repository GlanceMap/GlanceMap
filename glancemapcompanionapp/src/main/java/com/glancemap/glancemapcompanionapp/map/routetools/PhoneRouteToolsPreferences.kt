package com.glancemap.glancemapcompanionapp.map.routetools

import android.content.Context
import android.content.SharedPreferences
import com.glancemap.glancemapcompanionapp.map.gpx.PHONE_ROUTE_TOOLS_PREFERENCES_NAME
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneGpxToolPreferences
import com.glancemap.glancemapcompanionapp.map.gpx.phoneNewRouteActivity
import com.glancemap.glancemapcompanionapp.map.settings.PhoneActivityProfile
import com.glancemap.glancemapcompanionapp.map.settings.PhoneGeneralSettingsPreferences

/**
 * The route builder's last mode and Hike | Bike, and the routing choices it reads: the ones
 * [PhoneGpxToolPreferences] keeps for Settings > GPX creation in the same `phone_route_tools` store. Only Settings
 * changes those, so the builder can never save a style over the one chosen there.
 */
internal class PhoneRouteToolsPreferences(
    private val preferences: SharedPreferences,
) {
    constructor(context: Context) : this(
        context.applicationContext.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE),
    )

    private val gpxTools = PhoneGpxToolPreferences(preferences)

    fun loadMode(): PhoneRouteCreationMode = rememberedRouteMode(preferences.getString(KEY_MODE, null))

    fun saveMode(mode: PhoneRouteCreationMode) {
        if (mode in rememberedRouteModes) preferences.edit().putString(KEY_MODE, mode.name).apply()
    }

    /** The Hike | Bike a new route starts on; see [phoneNewRouteActivity]. */
    fun loadActivity(general: PhoneGeneralSettingsPreferences) = phoneNewRouteActivity(gpxTools, general)

    fun saveActivity(activity: PhoneActivityProfile) = gpxTools.saveLastRouteActivity(activity)

    /** The saved Settings > GPX creation choices, hike tuning included. */
    fun loadOptions(profile: PhoneActivityProfile): PhoneRouteOptions {
        val saved = gpxTools.load(profile)
        return PhoneRouteOptions(saved.preset, saved.useElevation, saved.allowFerries, saved.hike)
    }

    /** Calls [onChange] whenever a saved choice changes, such as in Settings > GPX creation; returns the stop. */
    fun observeChanges(onChange: () -> Unit): () -> Unit {
        // Held here: SharedPreferences keeps only a weak reference to its listeners.
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> onChange() }
        preferences.registerOnSharedPreferenceChangeListener(listener)
        return { preferences.unregisterOnSharedPreferenceChangeListener(listener) }
    }

    private companion object {
        const val PREFERENCES_NAME = PHONE_ROUTE_TOOLS_PREFERENCES_NAME
        const val KEY_MODE = "mode"
    }
}

/** Modes that start straight on the map, without choosing a route or typing first. */
private val rememberedRouteModes =
    setOf(
        PhoneRouteCreationMode.MULTI_POINT_CHAIN,
        PhoneRouteCreationMode.CURRENT_TO_DESTINATION,
        PhoneRouteCreationMode.POINT_A_TO_B,
    )

internal fun rememberedRouteMode(saved: String?): PhoneRouteCreationMode {
    val mode = rememberedRouteModes.firstOrNull { it.name == saved }
    return mode ?: PhoneRouteCreationMode.MULTI_POINT_CHAIN
}
