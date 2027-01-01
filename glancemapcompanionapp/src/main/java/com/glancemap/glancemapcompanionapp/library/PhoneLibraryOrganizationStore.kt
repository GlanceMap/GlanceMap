package com.glancemap.glancemapcompanionapp.library

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.gson.Gson
import com.google.gson.JsonParseException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.IOException

internal class PhoneLibraryOrganizationStore(
    private val preferences: SharedPreferences,
    /** A preset folder's name in the current language, from its string resource. */
    private val presetName: (Int) -> String,
) {
    constructor(context: Context) : this(
        context.getSharedPreferences("phone_library_organization", Context.MODE_PRIVATE),
        context.resources::getString,
    )

    private val gson = Gson()

    /** Preset folders get their name in the current language; their saved name is never shown. */
    private fun PhoneLibraryOrganization.localized(): PhoneLibraryOrganization {
        val names = { preset: PhoneLibraryPresetFolder -> presetName(preset.label) }
        return withPresetFolders(names)
    }

    fun load(): PhoneLibraryOrganization {
        val json = preferences.getString("organization", null) ?: return PhoneLibraryOrganization().localized()
        return try {
            validatePhoneLibraryOrganization(requireNotNull(gson.fromJson(json, PhoneLibraryOrganization::class.java)))
                .localized()
        } catch (failure: JsonParseException) {
            throw IOException("Could not read Library organization", failure)
        } catch (failure: IllegalArgumentException) {
            throw IOException("Invalid Library organization", failure)
        }
    }

    /** For readers that only follow it: the default one when the saved one cannot be read. */
    fun loadOrDefault(): PhoneLibraryOrganization =
        try {
            load()
        } catch (_: IOException) {
            PhoneLibraryOrganization().localized()
        }

    fun save(organization: PhoneLibraryOrganization) {
        val validated = validatePhoneLibraryOrganization(organization)
        if (!preferences.edit().putString("organization", gson.toJson(validated)).commit()) {
            throw IOException("Could not save Library organization")
        }
    }

    /**
     * Reads, changes and saves the organization as one step. The Library screen and trip sync both write it,
     * so each change starts from the saved state instead of a copy that another writer has since replaced.
     */
    suspend fun update(change: (PhoneLibraryOrganization) -> PhoneLibraryOrganization): PhoneLibraryOrganization =
        writeLock.withLock {
            val current = load()
            val next = change(current)
            if (next == current) return@withLock current
            save(next)
            load()
        }

    val changes =
        callbackFlow {
            val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> trySend(loadOrDefault()) }
            preferences.registerOnSharedPreferenceChangeListener(listener)
            trySend(loadOrDefault())
            awaitClose { preferences.unregisterOnSharedPreferenceChangeListener(listener) }
        }.distinctUntilChanged()

    /** One event each time a GPX's Hike | Bike changed, so its times must be worked out again. */
    val activityChanges: Flow<Unit> =
        changes
            .map { it.entries.mapNotNull { (key, entry) -> entry.activity?.let { choice -> key to choice } }.toSet() }
            .distinctUntilChanged()
            .drop(1)
            .map { }

    private companion object {
        val writeLock = Mutex()
    }
}

/** The saved organization, kept up to date with the Library's changes; the default one until it is read. */
@Composable
internal fun rememberPhoneLibraryOrganization(): PhoneLibraryOrganization {
    val context = LocalContext.current
    val store = remember(context) { PhoneLibraryOrganizationStore(context.applicationContext) }
    val organization by store.changes.collectAsStateWithLifecycle(PhoneLibraryOrganization())
    return organization
}
