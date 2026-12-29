package com.glancemap.glancemapcompanionapp.map.poi

import com.glancemap.glancemapcompanionapp.diagnostics.PhoneDebugCapture
import com.glancemap.glancemapcompanionapp.refuges.PoiSqliteCategory
import com.glancemap.glancemapcompanionapp.refuges.PoiSqliteFiling
import com.glancemap.glancemapcompanionapp.refuges.withoutSyntheticRoot
import com.glancemap.trailcore.poi.OamPoiFolders
import com.glancemap.trailcore.poi.PoiPlaceCounts
import com.glancemap.trailcore.poi.PoiSubfolder
import com.glancemap.trailcore.poi.oamPoiFolders

/** The folders the Library lists: the shared ones for an OpenAndroMaps file, otherwise the file's own. */
internal fun PoiSqliteFiling.toFileContents(poiCount: Int?): PhoneMapPoiFileContents =
    oamPoiFolders(categories, places.categoryIds)?.let { toSharedFolders(it, poiCount) }
        ?: PhoneMapPoiFileContents(
            isReadable = true,
            poiCount = poiCount,
            categories =
                withoutSyntheticRoot(
                    categories.map { category ->
                        PoiSqliteCategory(
                            id = category.id,
                            name = category.name,
                            parentId = category.parentId,
                            directCount = places.placesIn(setOf(category.id)),
                        )
                    },
                ),
            places = places,
            filedIds = filedIds,
        )

private fun PoiSqliteFiling.toSharedFolders(
    folders: OamPoiFolders,
    poiCount: Int?,
): PhoneMapPoiFileContents {
    val listed = places.regrouped { folders.subfolderOfCategory[it]?.id }
    val leftOutPlaces = places.byCategories.values.sum() - listed.byCategories.values.sum()
    return PhoneMapPoiFileContents(
        isReadable = true,
        poiCount = poiCount?.let { it - leftOutPlaces },
        categories =
            folders.members.entries
                .groupBy { (subfolder, _) -> subfolder.folder }
                .flatMap { (folder, subfolders) ->
                    listOf(PoiSqliteCategory(folder.id, folder.title, null, 0, emptySet())) +
                        subfolders.map { (subfolder, fileCategoryIds) ->
                            PoiSqliteCategory(
                                id = subfolder.id,
                                name = subfolder.title,
                                parentId = folder.id,
                                directCount = listed.placesIn(setOf(subfolder.id)),
                                fileCategoryIds = fileCategoryIds,
                            )
                        }
                },
        places = listed,
        leftOutCategoryIds = folders.leftOut,
        unknownCategoryNames = folders.unknownNames,
        filedIds = filedIds,
    )
}

/** Names new kinds of places, so they can be given their own place in the shared list. */
internal fun PhoneMapPoiFileContents.logUnknownCategories() {
    if (unknownCategoryNames.isEmpty()) return
    PhoneDebugCapture.log(
        "PhoneMapPoi",
        "event=unknown_poi_kinds count=${unknownCategoryNames.size} " +
            "names=${unknownCategoryNames.take(MAXIMUM_LOGGED_NAMES).joinToString("; ")}",
    )
}

/** For folders read without their combinations: right as long as no POI is in two of them. */
internal fun List<PoiSqliteCategory>.directPlaces(): PoiPlaceCounts {
    val holdingPlaces = filter { it.directCount > 0 }
    return PoiPlaceCounts(holdingPlaces.associate { setOf(it.id) to it.directCount })
}

/** The listed folders that hold any of the file's own [fileCategoryIds]. */
internal fun List<PoiSqliteCategory>.listedIdsOf(fileCategoryIds: Set<Int>): Set<Int> {
    val holding = filter { it.fileCategoryIds.any(fileCategoryIds::contains) }
    return holding.mapTo(mutableSetOf(), PoiSqliteCategory::id)
}

/** The file's own categories behind the listed folders [ids], as a query of the file needs them. */
internal fun PhoneMapPoiSource.fileCategoryIds(ids: Set<Int>): Set<Int> {
    val listed = categories.filter { it.id in ids }
    return listed.flatMapTo(mutableSetOf(), PoiSqliteCategory::fileCategoryIds)
}

/** The file's own categories the map leaves out: those switched off and those that never show. */
internal val PhoneMapPoiSource.hiddenFileCategoryIds: Set<Int>
    get() = fileCategoryIds(disabledCategoryIds) + leftOutCategoryIds

/** Sorted into the shared folders, whose ids mean the same in every file. */
internal val PhoneMapPoiSource.usesSharedFolders: Boolean
    get() = categories.any { PoiSubfolder.ofId(it.id) != null }

/**
 * Every folder that holds POIs is switched off and no POI is on by itself, so the file has nothing left to show. POIs
 * filed under no listed folder always show, so a file that has any is never empty this way.
 */
internal val PhoneMapPoiSource.hasEveryFolderOff: Boolean
    get() {
        val holdingPlaces = categories.filter { it.directCount > 0 }.map(PoiSqliteCategory::id)
        return holdingPlaces.isNotEmpty() &&
            shownPois.isEmpty() &&
            disabledCategoryIds.containsAll(holdingPlaces) &&
            places.placesIn(holdingPlaces.toSet()) >= (poiCount ?: 0)
    }

/** The file's switch as the user sees it: a file with every folder off is off, and the map does not read it. */
internal val PhoneMapPoiSource.isOnMap: Boolean
    get() = isEnabled && !hasEveryFolderOff

/** A POI filed under [categoryIds] is on the map through its folders: one that is switched on is enough. */
internal fun PhoneMapPoiSource.showsAnyOf(categoryIds: Set<Int>): Boolean {
    if (categoryIds.isEmpty()) return true
    return categoryIds.any { it !in disabledCategoryIds }
}

/**
 * Switches folders on or off. The POIs switched one by one inside them go back to following their folders, but one
 * hidden on its own stays hidden while another of its folders still shows, or hiding a folder would bring it back.
 */
internal fun PhoneMapPoiSource.withCategoriesVisible(
    categoryIds: Set<Int>,
    visible: Boolean,
): PhoneMapPoiSource {
    val changed =
        copy(
            disabledCategoryIds = if (visible) disabledCategoryIds - categoryIds else disabledCategoryIds + categoryIds,
        )
    return changed.copy(
        hiddenPois =
            hiddenPois.filterValues { filed ->
                filed.none(categoryIds::contains) || (!visible && changed.showsAnyOf(filed))
            },
        shownPois = shownPois.filterValues { filed -> filed.none(categoryIds::contains) },
    )
}

private const val MAXIMUM_LOGGED_NAMES = 40
