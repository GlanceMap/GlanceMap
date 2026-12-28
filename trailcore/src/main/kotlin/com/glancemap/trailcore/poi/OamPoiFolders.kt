package com.glancemap.trailcore.poi

import java.util.Locale

/** One row of a `.poi` file's `poi_categories` table. */
data class PoiFileCategory(
    val id: Int,
    val name: String,
    val parentId: Int?,
)

/**
 * An OpenAndroMaps file sorted into the shared folders.
 *
 * [members] are the file's own categories behind each sub-folder, only those that hold places, so a
 * sub-folder that is not listed has nothing to show. A category belongs to one sub-folder or to [leftOut].
 */
data class OamPoiFolders(
    val members: Map<PoiSubfolder, Set<Int>>,
    val leftOut: Set<Int>,
    /** Names the list does not know yet, with the file's folder they were sorted by; for the logs. */
    val unknownNames: List<String>,
) {
    val subfolderOfCategory: Map<Int, PoiSubfolder> by lazy {
        buildMap { members.forEach { (subfolder, ids) -> ids.forEach { put(it, subfolder) } } }
    }

    /**
     * The sub-folders that stay ticked when choices made for the file's own categories are carried over:
     * those with at least one category that was ticked.
     */
    fun carriedOver(wasTicked: (Int) -> Boolean): Set<Int> {
        val ticked = members.filterValues { ids -> ids.any(wasTicked) }
        return ticked.keys.mapTo(mutableSetOf(), PoiSubfolder::id)
    }
}

private val whitespace = Regex("""\s+""")
private val numberedFolder = Regex("""^(\d{3}):\s""")

/**
 * Names neither app shows, counts or finds, as nobody would look for them: notes for map editors ("this road
 * really ends here") and the exits of motorways. To show one again, move it from here to a [PoiSubfolder].
 */
private val LEFT_OUT_NAMES = setOf("noexit yes", "motorway junctions")

private val subfolderByName: Map<String, PoiSubfolder> =
    buildMap {
        PoiSubfolder.entries.forEach { subfolder ->
            subfolder.fileNames.forEach { put(oamPoiNameKey(it), subfolder) }
        }
    }

/** Whether a category name of an OpenAndroMaps file is one of those left out of the shared folders. */
fun isLeftOutOamPoiName(categoryName: String): Boolean = oamPoiNameKey(categoryName) in LEFT_OUT_NAMES

/** Where a kind of place goes when its name is not in the list, by the number of its folder in the file. */
private val subfolderByFileFolder: Map<Int, PoiSubfolder> =
    mapOf(
        10 to PoiSubfolder.BIKES,
        20 to PoiSubfolder.VIEWPOINTS,
        30 to PoiSubfolder.BIKES,
        35 to PoiSubfolder.BOATING_AND_WATER_SPORTS,
        40 to PoiSubfolder.CAMPSITES,
        50 to PoiSubfolder.HOTELS_AND_RENTALS,
        60 to PoiSubfolder.RESTAURANTS,
        70 to PoiSubfolder.DOCTORS_AND_HOSPITALS,
        80 to PoiSubfolder.EMERGENCY,
        90 to PoiSubfolder.BANKS_AND_ATMS,
        100 to PoiSubfolder.POST_AND_PHONES,
        110 to PoiSubfolder.CAR_SERVICES_AND_TAXIS,
        120 to PoiSubfolder.PUBLIC_TRANSPORT,
        130 to PoiSubfolder.OTHER_SHOPS,
        140 to PoiSubfolder.OTHER_SHOPS,
        150 to PoiSubfolder.ATTRACTIONS,
        160 to PoiSubfolder.GOING_OUT,
        165 to PoiSubfolder.PARKS_AND_PLAYGROUNDS,
        170 to PoiSubfolder.ATTRACTIONS,
        180 to PoiSubfolder.WATERFALLS_AND_RAPIDS,
        190 to PoiSubfolder.MONUMENTS_AND_MEMORIALS,
        200 to PoiSubfolder.VIEWPOINTS,
        210 to PoiSubfolder.SPORTS_GROUNDS,
        220 to PoiSubfolder.SCHOOLS_AND_OFFICES,
        230 to PoiSubfolder.SCHOOLS_AND_OFFICES,
        240 to PoiSubfolder.FUEL_AND_REST_AREAS,
        250 to PoiSubfolder.MILITARY_AREAS,
        260 to PoiSubfolder.TOWNS_AND_VILLAGES,
    )

/**
 * Differs whenever the list or its rules change, so that sorted files an app saved before are sorted again.
 * Built from texts and numbers only, whose hash codes are the same in every run.
 */
val oamPoiListFingerprint: Int =
    listOf(
        PoiSubfolder.entries.map { it.id to it.fileNames.toList() },
        LEFT_OUT_NAMES,
        subfolderByFileFolder.mapValues { (_, subfolder) -> subfolder.id },
    ).hashCode()

/**
 * Sorts [categories] into the shared folders, or returns null when this is not an OpenAndroMaps file.
 *
 * Recognised by its numbered folders ("010: Cycling / Radfahren") with at least one name of the list inside.
 * [categoriesWithPlaces] are the categories places are filed under directly; every one of them ends up in
 * a sub-folder or in [OamPoiFolders.leftOut], also when its name is new.
 */
fun oamPoiFolders(
    categories: List<PoiFileCategory>,
    categoriesWithPlaces: Set<Int>,
): OamPoiFolders? {
    if (!isOamPoiFile(categories)) return null
    val byId = categories.associateBy(PoiFileCategory::id)
    val members = mutableMapOf<PoiSubfolder, MutableSet<Int>>()
    val leftOut = mutableSetOf<Int>()
    // The same new name can come under several of the file's folders; the first one decides for all.
    val sortedUnknown = linkedMapOf<String, Pair<PoiSubfolder, String>>()
    categoriesWithPlaces.sorted().forEach { id ->
        val category = byId[id]
        val key = category?.let { oamPoiNameKey(it.name) }.orEmpty()
        val known = subfolderByName[key]
        when {
            category != null && isLeftOutOamPoiName(category.name) -> leftOut += id
            known != null -> members.getOrPut(known, ::mutableSetOf) += id
            else -> {
                val (subfolder, _) =
                    sortedUnknown.getOrPut(key) {
                        val parents = category?.parentsIn(byId).orEmpty()
                        subfolderFrom(listOfNotNull(category) + parents) to
                            "${category?.name ?: "#$id"} < ${parents.firstOrNull()?.name ?: "-"}"
                    }
                members.getOrPut(subfolder, ::mutableSetOf) += id
            }
        }
    }
    return OamPoiFolders(
        members = members.toSortedMap(),
        leftOut = leftOut,
        unknownNames = sortedUnknown.values.map { (subfolder, name) -> "$name -> ${subfolder.title}" },
    )
}

private fun isOamPoiFile(categories: List<PoiFileCategory>): Boolean {
    val ids = categories.mapTo(mutableSetOf(), PoiFileCategory::id)
    val children = categories.groupBy { category -> category.parentId?.takeIf { it in ids && it != category.id } }
    val top = children[null].orEmpty()
    val folders = top.singleOrNull()?.takeIf { !it.isNumberedFolder() }?.let { children[it.id] } ?: top
    val numbered = folders.filter(PoiFileCategory::isNumberedFolder)
    return numbered.size * 2 > folders.size &&
        numbered.any { folder -> children[folder.id].orEmpty().any { oamPoiNameKey(it.name) in subfolderByName } }
}

/** The first of [nearestFirst] whose name or folder number the list knows. */
private fun subfolderFrom(nearestFirst: List<PoiFileCategory>): PoiSubfolder =
    nearestFirst.firstNotNullOfOrNull { category ->
        subfolderByName[oamPoiNameKey(category.name)]
            ?: numberedFolder
                .find(category.name)
                ?.groupValues
                ?.get(1)
                ?.toInt()
                ?.let(subfolderByFileFolder::get)
    } ?: PoiSubfolder.OTHER_PLACES

private fun PoiFileCategory.isNumberedFolder(): Boolean = numberedFolder.containsMatchIn(name)

/** Nearest first. A file whose parents form a loop still ends. */
private fun PoiFileCategory.parentsIn(byId: Map<Int, PoiFileCategory>): List<PoiFileCategory> {
    val seen = mutableSetOf(id)
    val lineage = generateSequence(this) { child -> child.parentId?.let(byId::get)?.takeIf { seen.add(it.id) } }
    return lineage.drop(1).toList()
}

/** The English part of a name such as "Springs / Quellen", without differences in case or spacing. */
private fun oamPoiNameKey(name: String): String =
    name
        .replace('\u00A0', ' ')
        .substringBefore(" / ")
        .trim()
        .replace(whitespace, " ")
        .lowercase(Locale.ROOT)
