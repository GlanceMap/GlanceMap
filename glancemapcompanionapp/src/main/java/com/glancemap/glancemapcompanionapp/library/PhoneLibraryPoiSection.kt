package com.glancemap.glancemapcompanionapp.library

import androidx.annotation.StringRes
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPoiSource
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapUserPoiStore
import com.glancemap.glancemapcompanionapp.map.poi.usesSharedFolders
import com.glancemap.glancemapcompanionapp.refuges.PoiSqliteCategory

/** The watch's POI sections: places made by the user, waypoints linked from GPX, then imported files. */
internal enum class PhoneLibraryPoiSection(
    @StringRes val label: Int,
) {
    MY_CREATION(R.string.library_poi_section_my_creation),
    GPX_WAYPOINTS(R.string.library_poi_section_waypoints),
    FILES(R.string.library_poi_section_files),
}

internal fun PhoneMapPoiSource.section(): PhoneLibraryPoiSection =
    when {
        fileName.equals(PhoneMapUserPoiStore.USER_POI_FILE_NAME, ignoreCase = true) ->
            PhoneLibraryPoiSection.MY_CREATION

        fileName.endsWith(GPX_WAYPOINT_POI_SUFFIX, ignoreCase = true) -> PhoneLibraryPoiSection.GPX_WAYPOINTS
        else -> PhoneLibraryPoiSection.FILES
    }

private const val GPX_WAYPOINT_POI_SUFFIX = "__waypoints.poi"

/**
 * The POIs tab's sections in order. "My creation" is always listed at the top level, empty until the
 * user saves a place, unless a search, a folder or another section chip narrows the list.
 */
internal fun phoneLibraryPoiSections(
    items: List<PhoneLibraryItem>,
    browse: PhoneLibraryBrowseState,
): Map<PhoneLibraryPoiSection, List<PhoneLibraryItem>> {
    val sections =
        items
            .groupBy { (it as? PhoneLibraryItem.Pois)?.source?.section() ?: PhoneLibraryPoiSection.FILES }
            .toSortedMap(compareBy(PhoneLibraryPoiSection::ordinal))
    val showsMyCreation =
        browse.query.isBlank() &&
            browse.folderId == null &&
            (browse.poiSection == null || browse.poiSection == PhoneLibraryPoiSection.MY_CREATION)
    if (showsMyCreation) sections.putIfAbsent(PhoneLibraryPoiSection.MY_CREATION, emptyList())
    return sections
}

internal val PhoneMapPoiSource.isUserPlaces: Boolean
    get() = section() == PhoneLibraryPoiSection.MY_CREATION

/** The shared folders keep the order of their list; a file's own categories go by name. */
internal fun PhoneMapPoiSource.childCategories(parentId: Int?): List<PoiSqliteCategory> {
    val children = categories.filter { it.parentId == parentId }
    return if (usesSharedFolders) children else children.sortedBy { it.name.lowercase() }
}

/** A category and every category below it. */
internal fun PhoneMapPoiSource.categoryTree(id: Int): Set<Int> {
    val tree = linkedSetOf(id)
    var added = true
    while (added) {
        added = tree.addAll(categories.filter { it.parentId in tree }.map(PoiSqliteCategory::id))
    }
    return tree
}

internal fun PhoneLibraryBrowseState.poiParent(source: PhoneMapPoiSource?): PhoneLibraryBrowseState {
    val categoryId = poiCategoryId ?: return copy(poiFile = null, poiCategoryId = null)
    val parent = source?.categories?.firstOrNull { it.id == categoryId }?.parentId
    return copy(poiCategoryId = parent)
}

/** A scope with no sub-categories lists its POIs; a file with one category goes straight to them. */
internal fun PhoneMapPoiSource.listsPois(categoryId: Int?): Boolean {
    val children = childCategories(categoryId)
    return children.isEmpty() || (categoryId == null && children.size == 1 && childCategories(children[0].id).isEmpty())
}
