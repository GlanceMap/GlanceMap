package com.glancemap.glancemapwearos.data.repository

import android.database.sqlite.SQLiteDatabase
import com.glancemap.glancemapwearos.core.service.diagnostics.DebugTelemetry
import com.glancemap.trailcore.poi.OamPoiFolders
import com.glancemap.trailcore.poi.PoiFileCategory
import com.glancemap.trailcore.poi.PoiFolder
import com.glancemap.trailcore.poi.PoiPlaceCounts
import com.glancemap.trailcore.poi.PoiSubfolder
import com.glancemap.trailcore.poi.oamPoiFolders
import java.io.File

private const val MAX_LOGGED_NAMES = 40

/** What the POI screen lists for one file. Its ids are those of [categories] unless said otherwise. */
internal data class PoiCategoryMetadata(
    val categories: List<PoiCategory>,
    /** The file's own categories behind each listed one, for its queries. Empty for a folder the app added. */
    val aliases: Map<Int, Set<Int>>,
    /** How many places are filed under each combination of listed categories. */
    val places: PoiPlaceCounts = PoiPlaceCounts(),
    /** Names of an OpenAndroMaps file that the shared folder list does not know yet. */
    val unknownNames: List<String> = emptyList(),
) {
    val tree: PoiCategoryTree by lazy { PoiCategoryTree(categories.associate { it.id to it.parentId }) }

    /** An OpenAndroMaps file, listed in the folders both apps share. */
    val usesSharedFolders: Boolean get() = categories.any { isSharedPoiFolderId(it.id) }

    /** The file's own categories behind the listed [categoryIds]. */
    fun fileCategoryIds(categoryIds: Set<Int>): Set<Int> {
        val behindEach = categoryIds.mapNotNull(aliases::get)
        return behindEach.flatMapTo(mutableSetOf()) { it }
    }

    /**
     * The listed categories for ticks saved earlier. Those saved before the file had its present folders name the
     * file's own categories: a folder that stands for one of them is ticked. The app's own old groups are not in
     * any file and are left out; what was ticked inside them was saved too.
     */
    fun listedCategoryIds(saved: Set<Int>): Set<Int> {
        val listed = aliases.filterValues { ids -> ids.any(saved::contains) }.keys
        return listed + saved.filter(aliases::containsKey)
    }
}

/** Shared folders have the same ids in every file, unlike the file's own categories. */
internal fun isSharedPoiFolderId(id: Int): Boolean = PoiFolder.ofId(id) != null || PoiSubfolder.ofId(id) != null

internal fun readPoiCategoryMetadata(poiFile: File): PoiCategoryMetadata {
    if (!poiFile.exists() || !poiFile.isFile) return PoiCategoryMetadata(emptyList(), emptyMap())

    val (rawCategories, filePlaces) =
        tracePoiMetadata("categories_open", poiFile) {
            SQLiteDatabase.openDatabase(poiFile.absolutePath, null, SQLiteDatabase.OPEN_READONLY)
        }.use { db ->
            tracePoiMetadata("category_rows", poiFile) { readRawPoiCategories(db) } to
                tracePoiMetadata("category_counts", poiFile) { readFilePlaces(db) }
        }
    return poiCategoryMetadata(rawCategories, filePlaces)
}

/** The shared folders for an OpenAndroMaps file, and any other file's own categories in the app's groups. */
internal fun poiCategoryMetadata(
    rawCategories: List<RawPoiCategory>,
    filePlaces: PoiPlaceCounts,
): PoiCategoryMetadata {
    val fileCategories = rawCategories.map { PoiFileCategory(it.id, it.name, it.parent) }
    return oamPoiFolders(fileCategories, filePlaces.categoryIds)?.toMetadata(filePlaces)
        ?: groupedPoiCategoryMetadata(rawCategories, filePlaces)
}

private fun OamPoiFolders.toMetadata(filePlaces: PoiPlaceCounts): PoiCategoryMetadata {
    val categories =
        members.keys.groupBy { it.folder }.flatMap { (folder, subfolders) ->
            listOf(PoiCategory(folder.id, folder.title, parentId = null, depth = 0, hasChildren = true)) +
                subfolders.map { PoiCategory(it.id, it.title, parentId = folder.id, depth = 1, hasChildren = false) }
        }
    val folderIds = categories.filter { it.hasChildren }.map { it.id }
    return PoiCategoryMetadata(
        categories = categories,
        aliases = folderIds.associateWith { emptySet<Int>() } + members.mapKeys { (subfolder, _) -> subfolder.id },
        places = filePlaces.regrouped { subfolderOfCategory[it]?.id },
        unknownNames = unknownNames,
    )
}

private fun groupedPoiCategoryMetadata(
    rawCategories: List<RawPoiCategory>,
    filePlaces: PoiPlaceCounts,
): PoiCategoryMetadata {
    val filteredRawCategories = keepCategoriesWithPoiData(rawCategories, filePlaces.categoryIds)
    val (collapsedRawCategories, aliases) = collapseDuplicateRetainedCategories(filteredRawCategories)
    val groupedRawCategories = applySyntheticTopLevelGrouping(collapsedRawCategories)
    val sortWeights =
        buildCategorySortWeights(
            categories = groupedRawCategories,
            directPointCountsByCategoryId = filePlaces.directCounts(),
            aliasMap = aliases,
        )
    val categories = buildCategoryTree(groupedRawCategories, sortWeights)
    val listedIdOf =
        buildMap {
            categories.forEach { category -> aliases[category.id].orEmpty().forEach { put(it, category.id) } }
        }
    return PoiCategoryMetadata(
        categories = categories,
        aliases = categories.associate { it.id to aliases[it.id].orEmpty() },
        places = filePlaces.regrouped(listedIdOf::get),
    )
}

private fun PoiPlaceCounts.directCounts(): Map<Int, Int> {
    val counts = mutableMapOf<Int, Int>()
    byCategories.forEach { (filedUnder, places) ->
        filedUnder.forEach { counts[it] = (counts[it] ?: 0) + places }
    }
    return counts
}

/** For the debug capture, so that the shared list can be completed. */
internal fun PoiCategoryMetadata.logUnknownNames() {
    if (unknownNames.isEmpty()) return
    DebugTelemetry.log("POI") {
        "event=unknown_poi_kinds count=${unknownNames.size} " +
            "names=${unknownNames.take(MAX_LOGGED_NAMES).joinToString("; ")}"
    }
}

private fun readRawPoiCategories(db: SQLiteDatabase): List<RawPoiCategory> {
    val rawCategories = mutableListOf<RawPoiCategory>()
    db.rawQuery("SELECT id, name, parent FROM poi_categories", emptyArray()).use { cursor ->
        val idIdx = cursor.getColumnIndex("id")
        val nameIdx = cursor.getColumnIndex("name")
        val parentIdx = cursor.getColumnIndex("parent")
        while (cursor.moveToNext()) {
            if (idIdx < 0 || nameIdx < 0) continue
            rawCategories +=
                RawPoiCategory(
                    id = cursor.getInt(idIdx),
                    name = cursor.getString(nameIdx).orEmpty(),
                    parent = if (parentIdx >= 0 && !cursor.isNull(parentIdx)) cursor.getInt(parentIdx) else null,
                )
        }
    }
    return rawCategories
}

private fun readFilePlaces(db: SQLiteDatabase): PoiPlaceCounts =
    db.rawQuery(PoiPlaceCounts.FILE_SQL, emptyArray()).use { cursor ->
        val rows =
            buildList {
                while (cursor.moveToNext()) {
                    add(PoiPlaceCounts.categoryIds(cursor.getString(0).orEmpty()) to cursor.getInt(1))
                }
            }
        PoiPlaceCounts.of(rows)
    }
