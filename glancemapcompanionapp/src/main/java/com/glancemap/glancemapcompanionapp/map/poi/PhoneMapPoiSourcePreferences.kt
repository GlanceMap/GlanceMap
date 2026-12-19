@file:Suppress("MatchingDeclarationName") // The filename names the user-facing POI source preference feature.

package com.glancemap.glancemapcompanionapp.map.poi

import android.content.Context
import android.content.SharedPreferences
import java.io.File

/** Persists the POI folders a user has hidden while new folders remain visible by default. */
@Suppress("TooManyFunctions") // Source, category and point visibility share one preference store.
internal class PhoneMapPoiSourceVisibilityPreferences(
    private val preferences: SharedPreferences,
) {
    constructor(context: Context) : this(
        context.applicationContext.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE),
    )

    /** Each category's "Show from far away" switch, kept in the same store. */
    val farCategories = PhoneMapPoiFarCategoryPreferences(preferences)

    fun disabledFileNames(): Set<String> = preferences.getStringSet(KEY_DISABLED_FILE_NAMES, emptySet()).orEmpty()

    fun resetVisibility(fileNames: Set<String>) {
        preferences
            .edit()
            .putStringSet(KEY_DISABLED_FILE_NAMES, fileNames.map { File(it).name }.toSet())
            .remove(KEY_DISABLED_CATEGORIES)
            .remove(KEY_HIDDEN_POIS)
            .remove(KEY_SHOWN_POIS)
            .apply()
        farCategories.clear()
    }

    fun setEnabled(
        fileName: String,
        enabled: Boolean,
    ) {
        val disabled = disabledFileNames().toMutableSet()
        val safeFileName = File(fileName).name
        if (enabled) {
            disabled.remove(safeFileName)
        } else {
            disabled.add(safeFileName)
        }
        preferences.edit().putStringSet(KEY_DISABLED_FILE_NAMES, disabled).apply()
    }

    /** Hidden categories by file; stored as `file#categoryId` entries. */
    fun disabledCategoryIds(): Map<String, Set<Int>> =
        preferences
            .getStringSet(KEY_DISABLED_CATEGORIES, emptySet())
            .orEmpty()
            .mapNotNull(::parseCategoryEntry)
            .groupBy({ it.first }, { it.second })
            .mapValues { (_, ids) -> ids.toSet() }

    fun setCategoriesEnabled(
        fileName: String,
        categoryIds: Set<Int>,
        enabled: Boolean,
    ) {
        val safeFileName = File(fileName).name
        val entries = categoryIds.map { categoryEntry(safeFileName, it) }.toSet()
        val stored = preferences.getStringSet(KEY_DISABLED_CATEGORIES, emptySet()).orEmpty()
        val updated = if (enabled) stored - entries else stored + entries
        preferences.edit().putStringSet(KEY_DISABLED_CATEGORIES, updated).apply()
    }

    /** POIs hidden one by one inside shown categories, by file; stored as `file#poiId` entries. */
    fun hiddenPoiIds(): Map<String, Set<Long>> = preferences.poiIds(KEY_HIDDEN_POIS)

    fun setPoisEnabled(
        fileName: String,
        poiIds: Set<Long>,
        enabled: Boolean,
    ) = preferences.updatePoiIds(KEY_HIDDEN_POIS, fileName, poiIds, add = !enabled)

    /** POIs shown one by one inside hidden categories, by file; stored as `file#poiId` entries. */
    fun shownPoiIds(): Map<String, Set<Long>> = preferences.poiIds(KEY_SHOWN_POIS)

    fun setPoisShown(
        fileName: String,
        poiIds: Set<Long>,
        shown: Boolean,
    ) = preferences.updatePoiIds(KEY_SHOWN_POIS, fileName, poiIds, add = shown)

    fun rename(
        oldFileName: String,
        newFileName: String,
    ) {
        val disabled = disabledFileNames().toMutableSet()
        val oldSafeName = File(oldFileName).name
        val newSafeName = File(newFileName).name
        if (disabled.remove(oldSafeName)) disabled += newSafeName
        val categories =
            disabledCategoryIds().flatMap { (file, ids) ->
                ids.map { categoryEntry(if (file == oldSafeName) newSafeName else file, it) }
            }
        preferences
            .edit()
            .putStringSet(KEY_DISABLED_FILE_NAMES, disabled)
            .putStringSet(KEY_DISABLED_CATEGORIES, categories.toSet())
            .putStringSet(KEY_HIDDEN_POIS, preferences.renamedPoiEntries(KEY_HIDDEN_POIS, oldSafeName, newSafeName))
            .putStringSet(KEY_SHOWN_POIS, preferences.renamedPoiEntries(KEY_SHOWN_POIS, oldSafeName, newSafeName))
            .apply()
        farCategories.rename(oldSafeName, newSafeName)
    }

    fun remove(fileName: String) {
        val safeName = File(fileName).name
        val disabled = disabledFileNames() - safeName
        val categories =
            disabledCategoryIds()
                .filterKeys { it != safeName }
                .flatMap { (file, ids) -> ids.map { categoryEntry(file, it) } }
        preferences
            .edit()
            .putStringSet(KEY_DISABLED_FILE_NAMES, disabled)
            .putStringSet(KEY_DISABLED_CATEGORIES, categories.toSet())
            .putStringSet(KEY_HIDDEN_POIS, preferences.remainingPoiEntries(KEY_HIDDEN_POIS, safeName))
            .putStringSet(KEY_SHOWN_POIS, preferences.remainingPoiEntries(KEY_SHOWN_POIS, safeName))
            .apply()
        farCategories.remove(safeName)
    }

    private companion object {
        const val PREFERENCES_NAME = "phone_map_poi_source_visibility"
        const val KEY_DISABLED_FILE_NAMES = "disabled_file_names"
        const val KEY_DISABLED_CATEGORIES = "disabled_categories"
        const val KEY_HIDDEN_POIS = "hidden_pois"
        const val KEY_SHOWN_POIS = "shown_pois"
    }
}

internal fun categoryEntry(
    fileName: String,
    categoryId: Int,
): String = "$fileName#$categoryId"

internal fun parseCategoryEntry(entry: String): Pair<String, Int>? {
    val separator = entry.lastIndexOf('#')
    val id = entry.substring(separator + 1).toIntOrNull()
    return if (separator > 0 && id != null) entry.substring(0, separator) to id else null
}

private fun poiEntry(
    fileName: String,
    poiId: Long,
): String = "$fileName#$poiId"

private fun parsePoiEntry(entry: String): Pair<String, Long>? {
    val separator = entry.lastIndexOf('#')
    val id = entry.substring(separator + 1).toLongOrNull()
    return if (separator > 0 && id != null) entry.substring(0, separator) to id else null
}

private fun SharedPreferences.poiIds(key: String): Map<String, Set<Long>> =
    getStringSet(key, emptySet())
        .orEmpty()
        .mapNotNull(::parsePoiEntry)
        .groupBy({ it.first }, { it.second })
        .mapValues { (_, ids) -> ids.toSet() }

private fun SharedPreferences.updatePoiIds(
    key: String,
    fileName: String,
    poiIds: Set<Long>,
    add: Boolean,
) {
    val safeFileName = File(fileName).name
    val entries = poiIds.map { poiEntry(safeFileName, it) }.toSet()
    val stored = getStringSet(key, emptySet()).orEmpty()
    val updated = if (add) stored + entries else stored - entries
    edit().putStringSet(key, updated).apply()
}

private fun SharedPreferences.renamedPoiEntries(
    key: String,
    oldSafeName: String,
    newSafeName: String,
): Set<String> =
    poiIds(key)
        .flatMap { (file, ids) -> ids.map { poiEntry(if (file == oldSafeName) newSafeName else file, it) } }
        .toSet()

private fun SharedPreferences.remainingPoiEntries(
    key: String,
    safeName: String,
): Set<String> =
    poiIds(key)
        .filterKeys { it != safeName }
        .flatMap { (file, ids) -> ids.map { poiEntry(file, it) } }
        .toSet()
