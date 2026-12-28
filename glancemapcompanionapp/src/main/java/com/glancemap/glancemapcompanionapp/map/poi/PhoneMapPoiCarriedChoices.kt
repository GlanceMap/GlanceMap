package com.glancemap.glancemapcompanionapp.map.poi

import java.io.File

/**
 * Carries the choices made for an OpenAndroMaps file's own categories over to the shared folders that replace
 * them, once per file. The file's own ids are positive and the shared ones negative, so choices still waiting are
 * easy to tell. A shared folder starts switched on when any folder it replaces was, and shows from far away when
 * any of them did.
 *
 * The new entries are saved before the old ones go, so an app stopped in between carries them over again.
 */
internal fun PhoneMapPoiSourceVisibilityPreferences.carryOverToSharedFolders(sources: List<PhoneMapPoiSource>) {
    val hidden = disabledCategoryIds()
    val far = farCategories.choices()
    sources.filter(PhoneMapPoiSource::usesSharedFolders).forEach { source ->
        val fileName = source.fileName
        val oldHidden = hidden[fileName].orEmpty().filterTo(mutableSetOf(), ::isFileCategoryId)
        if (oldHidden.isNotEmpty()) {
            setCategoriesEnabled(fileName, source.sharedFoldersWhere { ids -> oldHidden.containsAll(ids) }, false)
            setCategoriesEnabled(fileName, oldHidden, true)
        }
        val oldOn = far.on[fileName].orEmpty().filterTo(mutableSetOf(), ::isFileCategoryId)
        val oldOff = far.off[fileName].orEmpty().filterTo(mutableSetOf(), ::isFileCategoryId)
        if (oldOn.isNotEmpty() || oldOff.isNotEmpty()) {
            val chosen = source.sharedFoldersWhere { ids -> ids.any { it in oldOn || it in oldOff } }
            val farByDefault = phoneMapPoiFarCategoryIds(source.categories, emptySet(), emptySet())
            val stillFar =
                chosen.filterTo(mutableSetOf()) { id ->
                    source.fileCategoryIds(setOf(id)).any { it in oldOn || (id in farByDefault && it !in oldOff) }
                }
            farCategories.setFar(fileName, stillFar, true)
            farCategories.setFar(fileName, chosen - stillFar, false)
            farCategories.forget(fileName, oldOn + oldOff)
        }
    }
}

/**
 * A file imported again starts shown, without the choices whose ids may now mean something else: the file's own
 * categories and its POIs. The shared folders mean the same in every file, so their switches stay.
 */
internal fun PhoneMapPoiSourceVisibilityPreferences.fileImportedAgain(fileName: String) {
    val safeName = File(fileName).name

    fun Map<String, Set<Int>>.kept(): Set<Int> {
        val saved = this[safeName].orEmpty()
        return saved.filterNotTo(mutableSetOf(), ::isFileCategoryId)
    }

    val hidden = disabledCategoryIds().kept()
    val far = farCategories.choices()
    val farOn = far.on.kept()
    val farOff = far.off.kept()
    remove(safeName)
    if (hidden.isNotEmpty()) setCategoriesEnabled(safeName, hidden, false)
    if (farOn.isNotEmpty()) farCategories.setFar(safeName, farOn, true)
    if (farOff.isNotEmpty()) farCategories.setFar(safeName, farOff, false)
}

/** A newer version of a file numbers its POIs anew, so the ones switched one by one would be other places. */
internal fun PhoneMapPoiSourceVisibilityPreferences.forgetPoisSwitchedOneByOne(fileName: String) {
    val safeName = File(fileName).name
    setPoisEnabled(safeName, hiddenPoiIds()[safeName].orEmpty(), true)
    setPoisShown(safeName, shownPoiIds()[safeName].orEmpty(), false)
}

private fun isFileCategoryId(id: Int): Boolean = id >= 0

private fun PhoneMapPoiSource.sharedFoldersWhere(matches: (Set<Int>) -> Boolean): Set<Int> =
    categories
        .filter { it.fileCategoryIds.isNotEmpty() && matches(it.fileCategoryIds) }
        .mapTo(mutableSetOf()) { it.id }
