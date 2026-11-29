package com.glancemap.glancemapcompanionapp.library

/** The items one Library tab lists for the current folder, search and filter chips. */
internal fun browsePhoneLibraryItems(
    items: List<PhoneLibraryItem>,
    category: PhoneLibraryFilter,
    browse: PhoneLibraryBrowseState,
    organization: PhoneLibraryOrganization,
    onMapKeys: Set<String> = emptySet(),
): List<PhoneLibraryItem> {
    val onMapOnly = browse.onMapOnly && category == PhoneLibraryFilter.GPX
    return filterPhoneLibraryItems(items, category, browse.query).filter { item ->
        val entry = organization.entry(item)
        organization.inBrowseFolder(entry, category, browse, includeSubfolders = onMapOnly) &&
            item.matchesSectionFilters(category, browse) &&
            entry.matchesActivity(category, browse) &&
            (!onMapOnly || item.key in onMapKeys)
    }
}

/** The open folder only; a search or the on-map filter also reaches into its subfolders. */
private fun PhoneLibraryOrganization.inBrowseFolder(
    entry: PhoneLibraryEntryOrganization,
    category: PhoneLibraryFilter,
    browse: PhoneLibraryBrowseState,
    includeSubfolders: Boolean,
): Boolean =
    when {
        !category.hasFolders -> true
        browse.query.isBlank() && !includeSubfolders -> entry.folderId == browse.folderId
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
