package com.glancemap.glancemapwearos.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** How the map zooms from the crown or rotating bezel and from a pinch. */
interface MapZoomGestureSettings {
    val crownZoomEnabled: Flow<Boolean>

    suspend fun setCrownZoomEnabled(enabled: Boolean)

    val mapPinchZoomEnabled: Flow<Boolean>

    suspend fun setMapPinchZoomEnabled(enabled: Boolean)

    val crownZoomInverted: Flow<Boolean>

    suspend fun setCrownZoomInverted(inverted: Boolean)

    /** Short buzz on each crown or bezel zoom step on the 2D map. On by default. */
    val crownZoomHapticsEnabled: Flow<Boolean>

    suspend fun setCrownZoomHapticsEnabled(enabled: Boolean)
}

/** Stores [MapZoomGestureSettings] in the app's settings DataStore, under their original keys. */
internal class MapZoomGestureSettingsStore(
    private val dataStore: DataStore<Preferences>,
) : MapZoomGestureSettings {
    override val crownZoomEnabled: Flow<Boolean> = dataStore.data.map { it[CROWN_ZOOM_ENABLED] ?: true }

    override suspend fun setCrownZoomEnabled(enabled: Boolean) {
        dataStore.edit { it[CROWN_ZOOM_ENABLED] = enabled }
    }

    override val mapPinchZoomEnabled: Flow<Boolean> =
        dataStore.data.map {
            it[MAP_PINCH_ZOOM_ENABLED] ?: SettingsRepository.DEFAULT_MAP_PINCH_ZOOM_ENABLED
        }

    override suspend fun setMapPinchZoomEnabled(enabled: Boolean) {
        dataStore.edit { it[MAP_PINCH_ZOOM_ENABLED] = enabled }
    }

    override val crownZoomInverted: Flow<Boolean> = dataStore.data.map { it[CROWN_ZOOM_INVERTED] ?: true }

    override suspend fun setCrownZoomInverted(inverted: Boolean) {
        dataStore.edit { it[CROWN_ZOOM_INVERTED] = inverted }
    }

    override val crownZoomHapticsEnabled: Flow<Boolean> =
        dataStore.data.map { it[CROWN_ZOOM_HAPTICS_ENABLED] ?: true }

    override suspend fun setCrownZoomHapticsEnabled(enabled: Boolean) {
        dataStore.edit { it[CROWN_ZOOM_HAPTICS_ENABLED] = enabled }
    }

    private companion object {
        val CROWN_ZOOM_ENABLED = booleanPreferencesKey("crown_zoom_enabled")
        val MAP_PINCH_ZOOM_ENABLED = booleanPreferencesKey("map_pinch_zoom_enabled")
        val CROWN_ZOOM_INVERTED = booleanPreferencesKey("crown_zoom_inverted")
        val CROWN_ZOOM_HAPTICS_ENABLED = booleanPreferencesKey("crown_zoom_haptics_enabled")
    }
}
