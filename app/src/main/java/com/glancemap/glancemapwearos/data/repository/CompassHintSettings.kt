package com.glancemap.glancemapwearos.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

data class CompassHintPreferences(
    val enabled: Boolean,
    /** Wall-clock time of the last hint; null when it has never been shown. */
    val lastShownAtMs: Long?,
)

/** The hint that asks for a wrist movement when the magnetic sensor is uncalibrated. On by default. */
interface CompassHintSettings {
    val preferences: Flow<CompassHintPreferences>

    suspend fun setEnabled(enabled: Boolean)

    suspend fun setShown(atMs: Long)
}

internal class CompassHintSettingsStore(
    private val dataStore: DataStore<Preferences>,
) : CompassHintSettings {
    override val preferences: Flow<CompassHintPreferences> =
        dataStore.data.map { CompassHintPreferences(it[ENABLED] ?: true, it[LAST_SHOWN_AT]) }

    override suspend fun setEnabled(enabled: Boolean) {
        dataStore.edit { it[ENABLED] = enabled }
    }

    override suspend fun setShown(atMs: Long) {
        dataStore.edit { it[LAST_SHOWN_AT] = atMs }
    }

    private companion object {
        val ENABLED = booleanPreferencesKey("compass_calibration_hint_enabled")
        val LAST_SHOWN_AT = longPreferencesKey("compass_calibration_hint_last_shown_at")
    }
}
