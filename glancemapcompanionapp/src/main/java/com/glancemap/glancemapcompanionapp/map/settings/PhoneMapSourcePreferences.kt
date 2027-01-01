package com.glancemap.glancemapcompanionapp.map.settings

import android.content.Context
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapSource
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMap
import com.glancemap.glancemapcompanionapp.map.render.PhoneOnlineMapSource

internal enum class PhoneMapSourcePreferenceMode {
    ONLINE,
    OFFLINE,

    /** A plain black map with only the user's own tracks, POIs and position. */
    NO_MAP,
}

internal data class PhoneMapSourcePreference(
    val mode: PhoneMapSourcePreferenceMode = PhoneMapSourcePreferenceMode.ONLINE,
    val offlineMapName: String? = null,
    val onlineSource: PhoneOnlineMapSource = PhoneOnlineMapSource.OPEN_TOPO,
)

internal fun PhoneMapSourcePreference.restoredOnline(): PhoneMapSourcePreference =
    copy(
        mode = PhoneMapSourcePreferenceMode.ONLINE,
    )

/** The base map shown before offline maps are discovered: No map needs no discovery, the rest start online. */
internal fun PhoneMapSourcePreference.startupSource(): PhoneMapSource =
    when (mode) {
        PhoneMapSourcePreferenceMode.NO_MAP -> PhoneMapSource.NoMap
        else -> PhoneMapSource.Online
    }

/** The values as SharedPreferences holds them; [legacyOffline] is all that versions before No map wrote. */
internal data class PhoneMapSourceStoredValues(
    val mode: String?,
    val legacyOffline: Boolean,
    val offlineMapName: String?,
    val onlineSource: String?,
)

internal fun phoneMapSourcePreferenceFrom(values: PhoneMapSourceStoredValues): PhoneMapSourcePreference {
    val legacyMode =
        if (values.legacyOffline) PhoneMapSourcePreferenceMode.OFFLINE else PhoneMapSourcePreferenceMode.ONLINE
    return PhoneMapSourcePreference(
        mode = PhoneMapSourcePreferenceMode.entries.firstOrNull { it.name == values.mode } ?: legacyMode,
        offlineMapName = values.offlineMapName,
        onlineSource = PhoneOnlineMapSource.fromStorageValue(values.onlineSource),
    )
}

/** Keeps the legacy flag in step, so an older version reading these values falls back to the online map. */
internal fun PhoneMapSourcePreference.toStoredValues(): PhoneMapSourceStoredValues =
    PhoneMapSourceStoredValues(
        mode = mode.name,
        legacyOffline = mode == PhoneMapSourcePreferenceMode.OFFLINE,
        offlineMapName = offlineMapName,
        onlineSource = onlineSource.name,
    )

internal data class PhoneMapOfflineStartupSelection(
    val map: PhoneOfflineMap? = null,
    val missingMap: Boolean = false,
)

internal fun resolvePhoneMapOfflineStartupSelection(
    preference: PhoneMapSourcePreference,
    restoredSource: PhoneMapSource,
    discoveredMaps: List<PhoneOfflineMap>,
): PhoneMapOfflineStartupSelection {
    val restoredMap = (restoredSource as? PhoneMapSource.Offline)?.map
    val requestedOffline = preference.mode == PhoneMapSourcePreferenceMode.OFFLINE
    val selected =
        if (requestedOffline) {
            discoveredMaps.firstOrNull { it.displayName == preference.offlineMapName }
        } else {
            discoveredMaps.firstOrNull { it.selectionIdentity == restoredMap?.selectionIdentity }
        }
    return PhoneMapOfflineStartupSelection(selected, (requestedOffline || restoredMap != null) && selected == null)
}

/** A deleted offline map leaves the online map in its place; No map stays chosen. */
internal fun PhoneMapSourcePreference.forgettingOfflineMap(): PhoneMapSourcePreference =
    copy(
        mode = if (mode == PhoneMapSourcePreferenceMode.OFFLINE) PhoneMapSourcePreferenceMode.ONLINE else mode,
        offlineMapName = null,
    )

/** Remembers the map source toggle plus the last selected map for each renderer. */
internal class PhoneMapSourcePreferences(
    context: Context,
) {
    private val preferences =
        context.applicationContext.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    fun load(): PhoneMapSourcePreference =
        phoneMapSourcePreferenceFrom(
            PhoneMapSourceStoredValues(
                mode = preferences.getString(KEY_MODE, null),
                legacyOffline = preferences.getBoolean(KEY_OFFLINE, false),
                offlineMapName = preferences.getString(KEY_OFFLINE_MAP_NAME, null),
                onlineSource = preferences.getString(KEY_ONLINE_SOURCE, null),
            ),
        )

    fun saveOnline(
        source: PhoneOnlineMapSource = load().onlineSource,
    ): PhoneMapSourcePreference =
        load()
            .restoredOnline()
            .copy(onlineSource = source)
            .also(::save)

    fun restoreOnline(): PhoneMapSourcePreference = load().restoredOnline().also(::save)

    fun saveOffline(map: PhoneOfflineMap): PhoneMapSourcePreference =
        load()
            .copy(
                mode = PhoneMapSourcePreferenceMode.OFFLINE,
                offlineMapName = map.displayName,
            ).also(::save)

    /** Keeps the last offline map's name, so switching back to it stays one tap. */
    fun saveNoMap(): PhoneMapSourcePreference = load().copy(mode = PhoneMapSourcePreferenceMode.NO_MAP).also(::save)

    fun replaceOfflineMapName(
        oldName: String,
        newName: String,
    ): PhoneMapSourcePreference {
        val selection = load()
        return selection
            .takeIf { it.offlineMapName == oldName }
            ?.copy(offlineMapName = newName)
            ?.also(::save)
            ?: selection
    }

    fun forgetOfflineMapName(name: String): PhoneMapSourcePreference {
        val selection = load()
        return selection
            .takeIf { it.offlineMapName == name }
            ?.forgettingOfflineMap()
            ?.also(::save)
            ?: selection
    }

    private fun save(selection: PhoneMapSourcePreference) {
        val values = selection.toStoredValues()
        preferences
            .edit()
            .putString(KEY_MODE, values.mode)
            .putBoolean(KEY_OFFLINE, values.legacyOffline)
            .putString(KEY_OFFLINE_MAP_NAME, values.offlineMapName)
            .putString(KEY_ONLINE_SOURCE, values.onlineSource)
            .apply()
    }

    private companion object {
        const val PREFERENCES_NAME = "phone_map_source"
        const val KEY_MODE = "mode"
        const val KEY_OFFLINE = "offline"
        const val KEY_OFFLINE_MAP_NAME = "offline_map_name"
        const val KEY_ONLINE_SOURCE = "online_source"
    }
}
