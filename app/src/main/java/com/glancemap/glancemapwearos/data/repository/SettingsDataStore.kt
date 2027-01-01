package com.glancemap.glancemapwearos.data.repository

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStore

/** The watch settings file and the one-time migrations that run before its first read. */
internal val Context.dataStore: DataStore<Preferences> by preferencesDataStore(
    name = "settings",
    produceMigrations = { listOf(GpsUsageProfileDataMigration) },
)
