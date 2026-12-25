package com.glancemap.glancemapwearos.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** The online maps in the Maps list, by map id. */
interface OnlineMapSettings {
    /** The maps left out of the list. A map added later is listed until it is hidden. */
    val hiddenOnlineMaps: Flow<Set<String>>

    suspend fun setOnlineMapListed(
        mapId: String,
        listed: Boolean,
    )

    /** The online map used last, which the list's switch turns on again. */
    val lastOnlineMap: Flow<String?>

    suspend fun setLastOnlineMap(mapId: String)

    /** Show an online map while the user is outside the chosen map file. Off by default, since it uses data. */
    val onlineOutsideMap: Flow<Boolean>

    suspend fun setOnlineOutsideMap(enabled: Boolean)

    /** Fetch elevation for the area in view while an online map is shown. On by default: the map uses data already. */
    val onlineElevation: Flow<Boolean>

    suspend fun setOnlineElevation(enabled: Boolean)

    /** Let BRouter's server calculate routes. Off by default, as in the phone app: it sends the route's points. */
    val onlineRouting: Flow<Boolean>

    suspend fun setOnlineRouting(enabled: Boolean)

    /** The Theme page has explained once that themes are for map files only. */
    val themeInfoShown: Flow<Boolean>

    suspend fun setThemeInfoShown()
}

internal class OnlineMapSettingsStore(
    private val dataStore: DataStore<Preferences>,
) : OnlineMapSettings {
    override val hiddenOnlineMaps: Flow<Set<String>> = dataStore.data.map { it[HIDDEN_ONLINE_MAPS].orEmpty() }

    override suspend fun setOnlineMapListed(
        mapId: String,
        listed: Boolean,
    ) {
        dataStore.edit {
            val hidden = it[HIDDEN_ONLINE_MAPS].orEmpty()
            it[HIDDEN_ONLINE_MAPS] = if (listed) hidden - mapId else hidden + mapId
        }
    }

    override val lastOnlineMap: Flow<String?> = dataStore.data.map { it[LAST_ONLINE_MAP] }

    override suspend fun setLastOnlineMap(mapId: String) {
        dataStore.edit { it[LAST_ONLINE_MAP] = mapId }
    }

    override val onlineOutsideMap: Flow<Boolean> = dataStore.data.map { it[ONLINE_OUTSIDE_MAP] ?: false }

    override suspend fun setOnlineOutsideMap(enabled: Boolean) {
        dataStore.edit { it[ONLINE_OUTSIDE_MAP] = enabled }
    }

    override val onlineElevation: Flow<Boolean> = dataStore.data.map { it[ONLINE_ELEVATION] ?: true }

    override suspend fun setOnlineElevation(enabled: Boolean) {
        dataStore.edit { it[ONLINE_ELEVATION] = enabled }
    }

    override val onlineRouting: Flow<Boolean> = dataStore.data.map { it[ONLINE_ROUTING] ?: false }

    override suspend fun setOnlineRouting(enabled: Boolean) {
        dataStore.edit { it[ONLINE_ROUTING] = enabled }
    }

    override val themeInfoShown: Flow<Boolean> = dataStore.data.map { it[THEME_INFO_SHOWN] ?: false }

    override suspend fun setThemeInfoShown() {
        dataStore.edit { it[THEME_INFO_SHOWN] = true }
    }

    private companion object {
        val THEME_INFO_SHOWN = booleanPreferencesKey("theme_info_shown")
        val ONLINE_ELEVATION = booleanPreferencesKey("online_elevation")
        val ONLINE_ROUTING = booleanPreferencesKey("online_routing")
        val ONLINE_OUTSIDE_MAP = booleanPreferencesKey("online_outside_map")
        val LAST_ONLINE_MAP = stringPreferencesKey("last_online_map")
        val HIDDEN_ONLINE_MAPS = stringSetPreferencesKey("hidden_online_maps")
    }
}
