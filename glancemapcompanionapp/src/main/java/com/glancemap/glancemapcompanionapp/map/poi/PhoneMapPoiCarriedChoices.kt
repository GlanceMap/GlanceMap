package com.glancemap.glancemapcompanionapp.map.poi

import java.io.File

/**
 * Carries the choices made for an OpenAndroMaps file's own categories over to the shared folders that replace
 * them, once per file. The file's own ids are positive and the shared ones negative, so choices still waiting are
 * easy to tell. A shared folder starts switched on when any folder it replaces was.
 *
 * The new entries are saved before the old ones go, so an app stopped in between carries them over again.
 */
internal fun PhoneMapPoiSourceVisibilityPreferences.carryOverToSharedFolders(sources: List<PhoneMapPoiSource>) {
    val hidden = disabledCategoryIds()
    sources.filter(PhoneMapPoiSource::usesSharedFolders).forEach { source ->
        val fileName = source.fileName
        val oldHidden = hidden[fileName].orEmpty().filterTo(mutableSetOf(), ::isFileCategoryId)
        if (oldHidden.isNotEmpty()) {
            setCategoriesEnabled(fileName, source.sharedFoldersWhere { ids -> oldHidden.containsAll(ids) }, false)
            setCategoriesEnabled(fileName, oldHidden, true)
        }
    }
}

/**
 * A file imported again starts shown, without the choices whose ids may now mean something else: the file's own
 * categories and its POIs. The shared folders mean the same in every file, so their switches stay.
 */
internal fun PhoneMapPoiSourceVisibilityPreferences.fileImportedAgain(fileName: String) {
    val safeName = File(fileName).name
    val hidden = disabledCategoryIds()[safeName].orEmpty().filterNotTo(mutableSetOf(), ::isFileCategoryId)
    remove(safeName)
    if (hidden.isNotEmpty()) setCategoriesEnabled(safeName, hidden, false)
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
