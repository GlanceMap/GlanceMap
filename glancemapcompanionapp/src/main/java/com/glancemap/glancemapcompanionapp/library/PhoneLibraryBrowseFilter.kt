package com.glancemap.glancemapcompanionapp.library

/** The items one Library tab lists for the current folder, search and filter chips. */
internal fun browsePhoneLibraryItems(
    items: List<PhoneLibraryItem>,
    category: PhoneLibraryFilter,
    browse: PhoneLibraryBrowseState,
    organization: PhoneLibraryOrganization,
    chipKeys: PhoneLibraryChipKeys = PhoneLibraryChipKeys(),
): List<PhoneLibraryItem> =
    filterPhoneLibraryItems(items, category, browse.query).filter { item ->
        val entry = organization.entry(item)
        organization.inBrowseFolder(entry, category, browse) &&
            item.matchesSectionFilters(category, browse) &&
            entry.matchesActivity(category, browse) &&
            item.matchesChipKeys(category, browse, chipKeys)
    }

private fun PhoneLibraryItem.matchesChipKeys(
    category: PhoneLibraryFilter,
    browse: PhoneLibraryBrowseState,
    chipKeys: PhoneLibraryChipKeys,
): Boolean {
    if (category != PhoneLibraryFilter.GPX) return true
    return (!browse.onMapOnly || key in chipKeys.onMap) && (!browse.onWatchOnly || key in chipKeys.onWatch)
}

/** A Routes filter chip is on: the list shows every matching route directly, whatever folder holds it. */
internal fun PhoneLibraryBrowseState.filtersRoutes(category: PhoneLibraryFilter): Boolean {
    if (category != PhoneLibraryFilter.GPX) return false
    return onMapOnly || onWatchOnly || kind != null || activity != null
}

/** The open folder only; a search also reaches into its subfolders, and a Routes filter into every folder. */
private fun PhoneLibraryOrganization.inBrowseFolder(
    entry: PhoneLibraryEntryOrganization,
    category: PhoneLibraryFilter,
    browse: PhoneLibraryBrowseState,
): Boolean =
    when {
        !category.hasFolders || browse.filtersRoutes(category) -> true
        browse.query.isBlank() -> entry.folderId == browse.folderId
        else -> containsFolder(browse.folderId, entry.folderId)
    }

private fun PhoneLibraryItem.matchesSectionFilters(
    category: PhoneLibraryFilter,
    browse: PhoneLibraryBrowseState,
): Boolean =
    when (category) {
        PhoneLibraryFilter.BUNDLES -> offlineSection() == browse.offlineSection
        PhoneLibraryFilter.GPX -> browse.kind == null || gpxKind() == browse.kind
        PhoneLibraryFilter.POIS ->
            browse.poiSection == null || (this as? PhoneLibraryItem.Pois)?.source?.section() == browse.poiSection
        else -> true
    }

private fun PhoneLibraryEntryOrganization.matchesActivity(
    category: PhoneLibraryFilter,
    browse: PhoneLibraryBrowseState,
): Boolean = category != PhoneLibraryFilter.GPX || browse.activity == null || activity == browse.activity
