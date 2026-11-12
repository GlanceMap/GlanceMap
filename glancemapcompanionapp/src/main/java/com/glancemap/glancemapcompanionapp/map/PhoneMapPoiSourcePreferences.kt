@file:Suppress("MatchingDeclarationName") // The filename names the user-facing POI source preference feature.

package com.glancemap.glancemapcompanionapp.map

import android.content.Context
import java.io.File

/** Persists the POI folders a user has hidden while new folders remain visible by default. */
internal class PhoneMapPoiSourceVisibilityPreferences(
    context: Context,
) {
    private val preferences =
        context.applicationContext.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    fun disabledFileNames(): Set<String> = preferences.getStringSet(KEY_DISABLED_FILE_NAMES, emptySet()).orEmpty()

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

    /** POIs hidden one by one, by file; stored as `file#poiId` entries. */
    fun hiddenPoiIds(): Map<String, Set<Long>> =
        preferences
            .getStringSet(KEY_HIDDEN_POIS, emptySet())
            .orEmpty()
            .mapNotNull(::parsePoiEntry)
            .groupBy({ it.first }, { it.second })
            .mapValues { (_, ids) -> ids.toSet() }

    fun setPoisEnabled(
        fileName: String,
        poiIds: Set<Long>,
        enabled: Boolean,
    ) {
        val safeFileName = File(fileName).name
        val entries = poiIds.map { poiEntry(safeFileName, it) }.toSet()
        val stored = preferences.getStringSet(KEY_HIDDEN_POIS, emptySet()).orEmpty()
        val updated = if (enabled) stored - entries else stored + entries
        preferences.edit().putStringSet(KEY_HIDDEN_POIS, updated).apply()
    }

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
        val pois =
            hiddenPoiIds().flatMap { (file, ids) ->
                ids.map { poiEntry(if (file == oldSafeName) newSafeName else file, it) }
            }
        preferences
            .edit()
            .putStringSet(KEY_DISABLED_FILE_NAMES, disabled)
            .putStringSet(KEY_DISABLED_CATEGORIES, categories.toSet())
            .putStringSet(KEY_HIDDEN_POIS, pois.toSet())
            .apply()
    }

    fun remove(fileName: String) {
        val safeName = File(fileName).name
        val disabled = disabledFileNames() - safeName
        val categories =
            disabledCategoryIds()
                .filterKeys { it != safeName }
                .flatMap { (file, ids) -> ids.map { categoryEntry(file, it) } }
        val pois =
            hiddenPoiIds()
                .filterKeys { it != safeName }
                .flatMap { (file, ids) -> ids.map { poiEntry(file, it) } }
        preferences
            .edit()
            .putStringSet(KEY_DISABLED_FILE_NAMES, disabled)
            .putStringSet(KEY_DISABLED_CATEGORIES, categories.toSet())
            .putStringSet(KEY_HIDDEN_POIS, pois.toSet())
            .apply()
    }

    private companion object {
        const val PREFERENCES_NAME = "phone_map_poi_source_visibility"
        const val KEY_DISABLED_FILE_NAMES = "disabled_file_names"
        const val KEY_DISABLED_CATEGORIES = "disabled_categories"
        const val KEY_HIDDEN_POIS = "hidden_pois"
    }
}

private fun categoryEntry(
    fileName: String,
    categoryId: Int,
): String = "$fileName#$categoryId"

private fun parseCategoryEntry(entry: String): Pair<String, Int>? {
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
