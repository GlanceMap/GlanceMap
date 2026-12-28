package com.glancemap.glancemapcompanionapp.refuges

import android.database.sqlite.SQLiteDatabase
import android.os.CancellationSignal
import com.glancemap.trailcore.poi.PoiFileCategory
import com.glancemap.trailcore.poi.PoiPlaceCounts
import java.io.File

/**
 * One folder the Library lists for a POI file, with the POIs filed directly under it. It is a row of the
 * file's category tree, or one of the shared folders of an OpenAndroMaps file, which then stands for the
 * several categories in [fileCategoryIds].
 */
internal data class PoiSqliteCategory(
    val id: Int,
    val name: String,
    val parentId: Int?,
    val directCount: Int,
    val fileCategoryIds: Set<Int> = setOf(id),
)

/** A POI file's own category tree and how many POIs are filed under each combination of its categories. */
internal class PoiSqliteFiling(
    val categories: List<PoiFileCategory>,
    val places: PoiPlaceCounts,
)

internal fun readPoiSqliteFiling(file: File): PoiSqliteFiling {
    val database = SQLiteDatabase.openDatabase(file.absolutePath, null, SQLiteDatabase.OPEN_READONLY)
    return try {
        val places =
            database.rawQuery(PoiPlaceCounts.FILE_SQL, null).use { cursor ->
                buildList {
                    while (cursor.moveToNext()) {
                        add(PoiPlaceCounts.categoryIds(cursor.getString(0).orEmpty()) to cursor.getInt(1))
                    }
                }
            }
        val categories =
            database.rawQuery("SELECT id, name, parent FROM poi_categories ORDER BY id", null).use { cursor ->
                buildList {
                    while (cursor.moveToNext()) {
                        add(
                            PoiFileCategory(
                                id = cursor.getInt(0),
                                name = cursor.getString(1).orEmpty().ifBlank { "Other" },
                                parentId = if (cursor.isNull(2)) null else cursor.getInt(2),
                            ),
                        )
                    }
                }
            }
        PoiSqliteFiling(categories, PoiPlaceCounts.of(places))
    } finally {
        database.close()
    }
}

/**
 * A single unnamed-looking `root` category, as GlanceMap and Mapsforge writers add, is dropped so its children
 * become the top level.
 */
internal fun withoutSyntheticRoot(categories: List<PoiSqliteCategory>): List<PoiSqliteCategory> {
    val roots = categories.filter { it.parentId == null }
    val root = roots.singleOrNull()?.takeIf { it.name.equals("root", ignoreCase = true) } ?: return categories
    return categories
        .filterNot { it.id == root.id }
        .map { if (it.parentId == root.id) it.copy(parentId = null) else it }
}

/** POIs filed under any of the given categories, for the Library's category list. */
internal fun readPoiSqliteCategoryPoints(
    file: File,
    categoryIds: Set<Int>,
    limit: Int,
): List<PoiSqlitePoint> {
    if (categoryIds.isEmpty() || limit <= 0 || !file.isFile) return emptyList()
    val ids = categoryIds.sorted()
    val placeholders = List(ids.size) { "?" }.joinToString(", ")
    val sql =
        """
        SELECT
            pi.id,
            pi.lat,
            pi.lon,
            pd.data,
            (
                SELECT pc.name
                FROM poi_category_map pcm2
                JOIN poi_categories pc ON pc.id = pcm2.category
                WHERE pcm2.id = pi.id
                ORDER BY pc.id
                LIMIT 1
            ) AS category_name
        FROM poi_index pi
        JOIN poi_data pd ON pd.id = pi.id
        WHERE EXISTS (SELECT 1 FROM poi_category_map m WHERE m.id = pi.id AND m.category IN ($placeholders))
        ORDER BY pi.id
        LIMIT ?
        """.trimIndent()
    return readPoiSqlitePoints(file, sql, (ids.map(Int::toString) + limit.toString()).toTypedArray())
}

/** The categories each given POI is filed under; POIs missing from the file are left out. */
internal fun readPoiSqlitePoiCategories(
    file: File,
    poiIds: Set<Long>,
): Map<Long, Set<Int>> {
    if (poiIds.isEmpty() || !file.isFile) return emptyMap()
    val database = SQLiteDatabase.openDatabase(file.absolutePath, null, SQLiteDatabase.OPEN_READONLY)
    val categories = mutableMapOf<Long, MutableSet<Int>>()
    try {
        poiIds.sorted().chunked(POI_ID_QUERY_CHUNK).forEach { chunk -> database.readPoiCategories(chunk, categories) }
    } finally {
        database.close()
    }
    return categories
}

private fun SQLiteDatabase.readPoiCategories(
    poiIds: List<Long>,
    into: MutableMap<Long, MutableSet<Int>>,
) {
    val placeholders = List(poiIds.size) { "?" }.joinToString(", ")
    rawQuery(
        "SELECT id, category FROM poi_category_map WHERE id IN ($placeholders)",
        poiIds.map(Long::toString).toTypedArray(),
    ).use { cursor ->
        while (cursor.moveToNext()) into.getOrPut(cursor.getLong(0)) { mutableSetOf() } += cursor.getInt(1)
    }
}

private const val POI_ID_QUERY_CHUNK = 500

/** The given POIs inside the viewport, in chunks that stay under SQLite's bound-argument limit. */
internal fun readPoiSqliteViewportByIds(
    file: File,
    viewport: PoiSqliteViewport,
    poiIds: Set<Long>,
    limit: Int,
    cancellation: CancellationSignal? = null,
): List<PoiSqlitePoint> {
    val ordered = viewport.minLat <= viewport.maxLat && viewport.minLon <= viewport.maxLon
    val readable = ordered && file.isFile
    if (poiIds.isEmpty() || limit <= 0 || !readable) return emptyList()
    val bounds = listOf(viewport.minLat, viewport.maxLat, viewport.minLon, viewport.maxLon).map(Double::toString)
    return poiIds
        .sorted()
        .chunked(POI_ID_QUERY_CHUNK)
        .flatMap { chunk ->
            val placeholders = List(chunk.size) { "?" }.joinToString(", ")
            readPoiSqlitePoints(
                file = file,
                sql = VIEWPORT_POI_SQL.format("AND pi.id IN ($placeholders)"),
                selectionArgs = (bounds + chunk.map(Long::toString) + limit.toString()).toTypedArray(),
                cancellation = cancellation,
            )
        }.take(limit)
}
