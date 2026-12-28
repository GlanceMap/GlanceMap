package com.glancemap.glancemapcompanionapp.map.poi

import android.content.SharedPreferences
import java.io.File

/** The categories switched to show, or not to show, from far away against their default, by file. */
internal data class PhoneMapPoiFarChoices(
    val on: Map<String, Set<Int>> = emptyMap(),
    val off: Map<String, Set<Int>> = emptyMap(),
) {
    /** [source]'s categories shown from far away: these choices, otherwise the defaults by name. */
    fun farCategoryIds(source: PhoneMapPoiSource): Set<Int> =
        phoneMapPoiFarCategoryIds(
            source.categories,
            on[source.fileName].orEmpty(),
            off[source.fileName].orEmpty(),
        )
}

/**
 * Persists each category's "Show from far away" switch beside the category visibility, as `file#categoryId`
 * entries that follow renames and deletes the same way. Both answers are stored, so a category keeps the
 * user's choice whichever default its name gives.
 */
internal class PhoneMapPoiFarCategoryPreferences(
    private val preferences: SharedPreferences,
) {
    fun choices(): PhoneMapPoiFarChoices = PhoneMapPoiFarChoices(categoryIds(KEY_FAR_ON), categoryIds(KEY_FAR_OFF))

    fun setFar(
        fileName: String,
        categoryIds: Set<Int>,
        far: Boolean,
    ) {
        val safeFileName = File(fileName).name
        val entries = categoryIds.map { categoryEntry(safeFileName, it) }.toSet()
        val on = preferences.getStringSet(KEY_FAR_ON, emptySet()).orEmpty()
        val off = preferences.getStringSet(KEY_FAR_OFF, emptySet()).orEmpty()
        preferences
            .edit()
            .putStringSet(KEY_FAR_ON, if (far) on + entries else on - entries)
            .putStringSet(KEY_FAR_OFF, if (far) off - entries else off + entries)
            .apply()
    }

    /** Drops the saved answers for [categoryIds], so they follow their defaults again. */
    fun forget(
        fileName: String,
        categoryIds: Set<Int>,
    ) {
        val entries = categoryIds.map { categoryEntry(File(fileName).name, it) }.toSet()
        val editor = preferences.edit()
        listOf(KEY_FAR_ON, KEY_FAR_OFF).forEach { key ->
            editor.putStringSet(key, preferences.getStringSet(key, emptySet()).orEmpty() - entries)
        }
        editor.apply()
    }

    fun rename(
        oldFileName: String,
        newFileName: String,
    ) {
        val oldSafeName = File(oldFileName).name
        val newSafeName = File(newFileName).name
        updateEntries { file -> if (file == oldSafeName) newSafeName else file }
    }

    fun remove(fileName: String) {
        val safeName = File(fileName).name
        updateEntries { file -> file.takeIf { it != safeName } }
    }

    /** Back to the defaults by name, as Settings' Reset to defaults clears the other category choices. */
    fun clear() {
        preferences
            .edit()
            .remove(KEY_FAR_ON)
            .remove(KEY_FAR_OFF)
            .apply()
    }

    /** Rewrites both sets with each entry's file renamed by [file], or dropped where it gives `null`. */
    private fun updateEntries(file: (String) -> String?) {
        val editor = preferences.edit()
        listOf(KEY_FAR_ON, KEY_FAR_OFF).forEach { key ->
            val entries =
                categoryIds(key).flatMap { (name, ids) ->
                    file(name)?.let { renamed -> ids.map { categoryEntry(renamed, it) } }.orEmpty()
                }
            editor.putStringSet(key, entries.toSet())
        }
        editor.apply()
    }

    private fun categoryIds(key: String): Map<String, Set<Int>> =
        preferences
            .getStringSet(key, emptySet())
            .orEmpty()
            .mapNotNull(::parseCategoryEntry)
            .groupBy({ it.first }, { it.second })
            .mapValues { (_, ids) -> ids.toSet() }

    private companion object {
        const val KEY_FAR_ON = "far_categories_on"
        const val KEY_FAR_OFF = "far_categories_off"
    }
}

/**
 * The Library's "Show from far away" switch. It saves the choice, then [onChanged] lets
 * [PhoneMapPoiViewModel] re-apply the saved choices to its sources and re-query the map.
 */
internal class PhoneMapPoiFarCategoryControl(
    private val preferences: PhoneMapPoiFarCategoryPreferences,
    private val onChanged: () -> Unit,
) {
    fun setCategoriesFar(
        fileName: String,
        categoryIds: Set<Int>,
        far: Boolean,
    ) {
        if (categoryIds.isEmpty()) return
        preferences.setFar(fileName, categoryIds, far)
        onChanged()
    }
}
