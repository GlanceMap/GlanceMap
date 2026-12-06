package com.glancemap.glancemapcompanionapp.map.routetools

import android.content.Context
import android.content.SharedPreferences
import com.glancemap.glancemapcompanionapp.map.settings.PhoneActivityProfile
import com.glancemap.trailcore.routing.BRouterRoutePreset

internal val phoneHikeRoutePresets =
    listOf(
        BRouterRoutePreset.BALANCED_HIKE,
        BRouterRoutePreset.PREFER_TRAILS,
        BRouterRoutePreset.PREFER_EASIEST,
    )

internal val phoneBikeRoutePresets =
    listOf(
        BRouterRoutePreset.BIKE_TOURING,
        BRouterRoutePreset.BIKE_ROAD,
        BRouterRoutePreset.BIKE_QUIET_ROAD,
        BRouterRoutePreset.BIKE_GRAVEL,
        BRouterRoutePreset.BIKE_MTB,
    )

internal fun phoneRoutePresets(profile: PhoneActivityProfile): List<BRouterRoutePreset> =
    when (profile) {
        PhoneActivityProfile.BIKE -> phoneBikeRoutePresets
        else -> phoneHikeRoutePresets
    }

/** The route builder's last mode and routing choices. Hike and bike keep separate styles. */
internal class PhoneRouteToolsPreferences(
    private val preferences: SharedPreferences,
) {
    constructor(context: Context) : this(
        context.applicationContext.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE),
    )

    fun loadMode(): PhoneRouteCreationMode = rememberedRouteMode(preferences.getString(KEY_MODE, null))

    fun saveMode(mode: PhoneRouteCreationMode) {
        if (mode in rememberedRouteModes) preferences.edit().putString(KEY_MODE, mode.name).apply()
    }

    fun loadOptions(profile: PhoneActivityProfile): PhoneRouteOptions {
        val presets = phoneRoutePresets(profile)
        val saved = preferences.getString(presetKey(profile), null)
        return PhoneRouteOptions(
            preset = presets.firstOrNull { it.name == saved } ?: presets.first(),
            useElevation = preferences.getBoolean(KEY_USE_ELEVATION, true),
            allowFerries = preferences.getBoolean(KEY_ALLOW_FERRIES, false),
        )
    }

    fun saveOptions(
        profile: PhoneActivityProfile,
        options: PhoneRouteOptions,
    ) {
        preferences
            .edit()
            .putString(presetKey(profile), options.preset.name)
            .putBoolean(KEY_USE_ELEVATION, options.useElevation)
            .putBoolean(KEY_ALLOW_FERRIES, options.allowFerries)
            .apply()
    }

    private fun presetKey(profile: PhoneActivityProfile): String =
        when (profile) {
            PhoneActivityProfile.BIKE -> KEY_BIKE_PRESET
            else -> KEY_HIKE_PRESET
        }

    private companion object {
        const val PREFERENCES_NAME = "phone_route_tools"
        const val KEY_MODE = "mode"
        const val KEY_HIKE_PRESET = "hike_preset"
        const val KEY_BIKE_PRESET = "bike_preset"
        const val KEY_USE_ELEVATION = "use_elevation"
        const val KEY_ALLOW_FERRIES = "allow_ferries"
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
