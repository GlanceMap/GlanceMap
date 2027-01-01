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
    val filedIds: PoiSqliteFiledIds? = null,
)

/**
 * The ids of the POIs filed under each combination of a file's categories, or null for a combination with more than
 * [MAXIMUM_FILED_IDS]. A folder with few POIs is then listed without searching the file for them, while the first
 * POIs of a large folder are found soon anyway.
 */
internal class PoiSqliteFiledIds(
    val byCategories: Map<Set<Int>, LongArray?>,
) {
    /** Every POI filed under one of [categoryIds], in id order, or null when some of them are not known. */
    fun idsIn(categoryIds: Set<Int>): List<Long>? {
        val filed = byCategories.filterKeys { it.any(categoryIds::contains) }.values
        val known = filed.filterNotNull()
        return if (known.size == filed.size) known.flatMap(LongArray::asList).sorted() else null
    }
}

internal fun readPoiSqliteFiling(file: File): PoiSqliteFiling {
    val database = SQLiteDatabase.openDatabase(file.absolutePath, null, SQLiteDatabase.OPEN_READONLY)
    return try {
        val filedIds = mutableMapOf<Set<Int>, LongArray?>()
        val places =
            database.rawQuery(FILING_SQL, null).use { cursor ->
                buildList {
                    while (cursor.moveToNext()) {
                        val filedUnder = PoiPlaceCounts.categoryIds(cursor.getString(0).orEmpty())
                        add(filedUnder to cursor.getInt(1))
                        val ids = if (cursor.isNull(2)) null else poiIds(cursor.getString(2))
                        // The same categories in another order are the same combination.
                        filedIds[filedUnder] =
                            if (filedUnder in filedIds) ids?.let { filedIds[filedUnder]?.plus(it) } else ids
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
        PoiSqliteFiling(categories, PoiPlaceCounts.of(places), PoiSqliteFiledIds(filedIds))
    } finally {
        database.close()
    }
}

private const val MAXIMUM_FILED_IDS = 1_000

private fun poiIds(joined: String): LongArray = joined.split(',').map(String::toLong).toLongArray()

/** The counts of [PoiPlaceCounts.FILE_SQL] in the same single scan, with the ids of the small combinations. */
private const val FILING_SQL =
    "SELECT filed_under, COUNT(*), CASE WHEN COUNT(*) <= $MAXIMUM_FILED_IDS THEN GROUP_CONCAT(id) END FROM " +
        "(SELECT id, GROUP_CONCAT(category) AS filed_under FROM poi_category_map GROUP BY id) GROUP BY filed_under"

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

/**
 * The first POIs filed under any of the given categories, for the Library's category list. Only the key of the
 * category table is read until there are enough, not each place of the file with its categories.
 */
internal fun readPoiSqliteCategoryPoints(
    file: File,
    categoryIds: Set<Int>,
    limit: Int,
    cancellation: CancellationSignal? = null,
): List<PoiSqlitePoint> {
    if (categoryIds.isEmpty() || limit <= 0 || !file.isFile) return emptyList()
    val placeholders = List(categoryIds.size) { "?" }.joinToString(", ")
    val filed = "SELECT DISTINCT id FROM poi_category_map WHERE category IN ($placeholders) ORDER BY id LIMIT ?"
    val limits = List(2) { limit.toString() }
    return readPoiSqlitePoints(
        file = file,
        sql = FIRST_POIS_SQL.format("WHERE pi.id IN ($filed)"),
        selectionArgs = (categoryIds.sorted().map(Int::toString) + limits).toTypedArray(),
        cancellation = cancellation,
    )
}

/** The first of the given POIs by id; those missing from the file are left out. */
internal fun readPoiSqlitePointsByIds(
    file: File,
    poiIds: Collection<Long>,
    limit: Int,
    cancellation: CancellationSignal? = null,
): List<PoiSqlitePoint> {
    val points = mutableListOf<PoiSqlitePoint>()
    if (!file.isFile) return points
    for (chunk in poiIds.sorted().chunked(POI_ID_QUERY_CHUNK)) {
        if (points.size >= limit) break
        val placeholders = List(chunk.size) { "?" }.joinToString(", ")
        points +=
            readPoiSqlitePoints(
                file = file,
                sql = FIRST_POIS_SQL.format("WHERE pi.id IN ($placeholders)"),
                selectionArgs = (chunk.map(Long::toString) + (limit - points.size).toString()).toTypedArray(),
                cancellation = cancellation,
            )
    }
    return points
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
                sql = FIRST_POIS_SQL.format("$POI_IN_BOUNDS_SQL AND pi.id IN ($placeholders)"),
                selectionArgs = (bounds + chunk.map(Long::toString) + limit.toString()).toTypedArray(),
                cancellation = cancellation,
            )
        }.take(limit)
}
