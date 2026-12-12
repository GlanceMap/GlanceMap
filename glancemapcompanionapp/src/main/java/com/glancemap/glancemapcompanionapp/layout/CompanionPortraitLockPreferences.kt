package com.glancemap.glancemapcompanionapp.layout

import android.content.Context
import android.content.SharedPreferences

/**
 * General settings > Advanced > Lock to portrait, off until the user turns it on. Kept in General settings' own
 * file, so a reset to defaults clears it with the rest.
 */
internal class CompanionPortraitLockPreferences(
    private val preferences: SharedPreferences,
) {
    constructor(context: Context) : this(
        context.applicationContext.getSharedPreferences(GENERAL_SETTINGS_PREFERENCES_NAME, Context.MODE_PRIVATE),
    )

    fun isLocked(): Boolean = preferences.getBoolean(KEY_PORTRAIT_LOCKED, false)

    fun setLocked(locked: Boolean) {
        preferences.edit().putBoolean(KEY_PORTRAIT_LOCKED, locked).apply()
    }

    /** Calls [onChange] when the lock changes, or after a reset to defaults; returns the stop. */
    fun observe(onChange: () -> Unit): () -> Unit {
        // Held here: SharedPreferences keeps only a weak reference to its listeners. A reset reports no key.
        val listener =
            SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
                if (key == null || key == KEY_PORTRAIT_LOCKED) onChange()
            }
        preferences.registerOnSharedPreferenceChangeListener(listener)
        return { preferences.unregisterOnSharedPreferenceChangeListener(listener) }
    }

    private companion object {
        // PhoneGeneralSettingsPreferences' file, which reset to defaults clears.
        const val GENERAL_SETTINGS_PREFERENCES_NAME = "phone_general_settings"
        const val KEY_PORTRAIT_LOCKED = "portrait_locked"
    }
}
