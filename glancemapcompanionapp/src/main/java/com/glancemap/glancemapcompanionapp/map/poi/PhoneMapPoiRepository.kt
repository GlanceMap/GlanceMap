package com.glancemap.glancemapcompanionapp.map.poi

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import com.glancemap.glancemapcompanionapp.map.storage.PhoneOfflineStorage
import com.glancemap.glancemapcompanionapp.refuges.PoiSqlitePoint
import com.glancemap.glancemapcompanionapp.refuges.PoiSqliteViewport
import com.glancemap.glancemapcompanionapp.refuges.isReadablePoiSqliteFile
import com.glancemap.glancemapcompanionapp.refuges.readPoiSqliteCategories
import com.glancemap.glancemapcompanionapp.refuges.readPoiSqliteCategoryPoints
import com.glancemap.glancemapcompanionapp.refuges.readPoiSqlitePoiCategories
import com.glancemap.glancemapcompanionapp.refuges.readPoiSqliteViewport
import com.glancemap.glancemapcompanionapp.refuges.readPoiSqliteViewportByIds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

internal data class PhoneMapPoiQueryResult(
    val pois: List<PhoneMapPoi> = emptyList(),
    val queriedSources: Int = 0,
    val failedSources: Int = 0,
)

/** Reads the companion's canonical locally-imported POI files without involving the watch. */
internal class PhoneMapPoiRepository(
    private val poiDirectoryProvider: () -> File,
) {
    constructor(directory: File) : this({ directory })

    constructor(context: Context) : this({ PhoneOfflineStorage(context).poiDirectory() })

    suspend fun queryViewport(
        viewport: PhoneMapViewport,
        limit: Int,
        enabledSourceFileNames: Set<String>? = null,
        disabledCategoryIds: Map<String, Set<Int>> = emptyMap(),
        oneByOne: PhoneMapPoiOneByOne = PhoneMapPoiOneByOne(),
    ): PhoneMapPoiQueryResult =
        withContext(Dispatchers.IO) {
            if (viewport.zoom < MINIMUM_POI_ZOOM || limit <= 0) return@withContext PhoneMapPoiQueryResult()
            val sources =
                poiSourceFiles().filter { source ->
                    enabledSourceFileNames == null || source.name in enabledSourceFileNames
                }
            if (sources.isEmpty()) return@withContext PhoneMapPoiQueryResult()

            val pois = mutableListOf<PhoneMapPoi>()
            var queriedSources = 0
            var failedSources = 0
            val perSourceLimit = max(MINIMUM_PER_SOURCE_LIMIT, limit / sources.size)
            for (source in sources) {
                val remaining = limit - pois.size
                if (remaining <= 0) break
                queriedSources += 1
                val sourceLimit = min(perSourceLimit, remaining)
                val points =
                    runCatching {
                        readSourceViewport(
                            source,
                            PoiSqliteViewport(
                                minLat = viewport.minLat,
                                maxLat = viewport.maxLat,
                                minLon = viewport.minLon,
                                maxLon = viewport.maxLon,
                            ),
                            sourceLimit,
                            PhoneMapPoiSourceFilter(
                                excludedCategoryIds = disabledCategoryIds[source.name].orEmpty(),
                                hidden = oneByOne.hidden[source.name].orEmpty(),
                                shown = oneByOne.shown[source.name].orEmpty(),
                            ),
                        )
                    }.getOrElse { failure ->
                        if (failure is CancellationException) throw failure
                        failedSources += 1
                        emptyList()
                    }
                points.mapNotNullTo(pois) { point ->
                    point.toPhoneMapPoi(sourceKey = source.name)
                }
            }
            PhoneMapPoiQueryResult(pois, queriedSources, failedSources)
        }

    suspend fun sources(
        disabledSourceFileNames: Set<String> = emptySet(),
        disabledCategoryIds: Map<String, Set<Int>> = emptyMap(),
        oneByOne: PhoneMapPoiOneByOne = PhoneMapPoiOneByOne(),
    ): List<PhoneMapPoiSource> =
        withContext(Dispatchers.IO) {
            poiSourceFiles().map { file -> readSource(file, disabledSourceFileNames, disabledCategoryIds, oneByOne) }
        }

    /** Re-reads one POI file, so an edit to it does not rescan every region file; `null` once it is gone. */
    suspend fun source(
        fileName: String,
        disabledSourceFileNames: Set<String> = emptySet(),
        disabledCategoryIds: Map<String, Set<Int>> = emptyMap(),
        oneByOne: PhoneMapPoiOneByOne = PhoneMapPoiOneByOne(),
    ): PhoneMapPoiSource? =
        withContext(Dispatchers.IO) {
            managedPoiFile(fileName)
                .takeIf(File::isFile)
                ?.let { readSource(it, disabledSourceFileNames, disabledCategoryIds, oneByOne) }
        }

    private fun readSource(
        file: File,
        disabledSourceFileNames: Set<String>,
        disabledCategoryIds: Map<String, Set<Int>>,
        oneByOne: PhoneMapPoiOneByOne,
    ): PhoneMapPoiSource {
        val isReadable = isPhoneMapPoiFileValid(file)
        return PhoneMapPoiSource(
            fileName = file.name,
            isReadable = isReadable,
            isEnabled = file.name !in disabledSourceFileNames,
            poiCount = file.takeIf { isReadable }?.let(::readPoiPointCount),
            categories =
                if (isReadable) {
                    runCatching { readPoiSqliteCategories(file) }.getOrDefault(emptyList())
                } else {
                    emptyList()
                },
            disabledCategoryIds = disabledCategoryIds[file.name].orEmpty(),
            hiddenPois = filedPois(file, isReadable, oneByOne.hidden[file.name].orEmpty()),
            shownPois = filedPois(file, isReadable, oneByOne.shown[file.name].orEmpty()),
        )
    }

    /** The categories one POI is filed under, to count it once it is switched on its own. */
    suspend fun poiCategoryIds(
        fileName: String,
        poiId: Long,
    ): Set<Int> =
        withContext(Dispatchers.IO) {
            readPoiSqlitePoiCategories(managedPoiFile(fileName), setOf(poiId))[poiId].orEmpty()
        }

    /** POIs in a category and its sub-categories, for the Library's category list. */
    suspend fun categoryPois(
        fileName: String,
        categoryIds: Set<Int>,
        limit: Int,
    ): List<PhoneMapPoi> =
        withContext(Dispatchers.IO) {
            val file = managedPoiFile(fileName)
            readPoiSqliteCategoryPoints(file, categoryIds, limit).mapNotNull { it.toPhoneMapPoi(file.name) }
        }

    suspend fun renameSource(
        fileName: String,
        newName: String,
    ): String =
        withContext(Dispatchers.IO) {
            val source = managedPoiFile(fileName)
            require(source.isFile) { "The POI source could not be found." }
            val target = File(poiDirectoryProvider(), phoneMapPoiFileName(newName))
            if (source == target) return@withContext source.name
            require(!target.exists()) { "A POI source with that name already exists." }
            require(source.renameTo(target)) { "The POI source could not be renamed." }
            target.name
        }

    suspend fun deleteSource(fileName: String) {
        withContext(Dispatchers.IO) {
            val source = managedPoiFile(fileName)
            require(!source.exists() || source.delete()) { "The POI source could not be deleted." }
        }
    }

    private fun readPoiPointCount(file: File): Int? =
        runCatching {
            val database = SQLiteDatabase.openDatabase(file.absolutePath, null, SQLiteDatabase.OPEN_READONLY)
            try {
                database.rawQuery("SELECT COUNT(*) FROM poi_index", null).use { cursor ->
                    if (cursor.moveToFirst()) {
                        cursor.getLong(0).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
                    } else {
                        0
                    }
                }
            } finally {
                database.close()
            }
        }.getOrNull()

    private fun poiSourceFiles(): List<File> =
        poiDirectoryProvider()
            .listFiles()
            ?.asSequence()
            ?.filter { it.isFile && it.name.endsWith(POI_FILE_EXTENSION, ignoreCase = true) }
            ?.sortedBy { it.name.lowercase(Locale.ROOT) }
            ?.toList()
            .orEmpty()

    private fun managedPoiFile(fileName: String): File {
        val safeName = File(fileName).name
        require(safeName == fileName && safeName.endsWith(POI_FILE_EXTENSION, ignoreCase = true)) {
            "The POI source is outside the app storage."
        }
        val directory = poiDirectoryProvider()
        val file = File(directory, safeName)
        require(
            runCatching { file.canonicalFile.parentFile?.canonicalFile == directory.canonicalFile }.getOrDefault(false),
        ) { "The POI source is outside the app storage." }
        return file
    }

    private companion object {
        private const val MINIMUM_PER_SOURCE_LIMIT = 20
        private const val MINIMUM_POI_ZOOM = 10.0
        private const val POI_FILE_EXTENSION = ".poi"
    }
}

internal fun phoneMapPoiStorageDirectory(context: Context): File = PhoneOfflineStorage(context).poiDirectory()

internal fun isPhoneMapPoiFileValid(file: File): Boolean = isReadablePoiSqliteFile(file)

internal fun phoneMapPoiFileName(value: String): String {
    val trimmed = value.trim().replace(Regex("\\s+"), " ")
    require(trimmed.isNotBlank()) { "Enter a POI name first." }
    val safeName = File(trimmed).name
    require(safeName == trimmed) { "Enter a POI name without a folder path." }
    val baseName = safeName.removePhonePoiFileExtension(".poi").trim()
    require(baseName.isNotBlank()) { "Enter a POI name first." }
    return "$baseName.poi"
}

private fun String.removePhonePoiFileExtension(extension: String): String =
    takeIf { endsWith(extension, ignoreCase = true) }
        ?.dropLast(extension.length)
        ?: this

/** One file's viewport filter: hidden categories, and POIs switched one by one against them. */
private data class PhoneMapPoiSourceFilter(
    val excludedCategoryIds: Set<Int>,
    val hidden: Set<Long>,
    val shown: Set<Long>,
)

/**
 * POIs switched on one by one inside hidden categories first, then the file's other shown POIs.
 * Hidden categories are excluded in SQL, and it reads past POIs hidden one by one so they do not
 * take the visible ones' places.
 */
private fun readSourceViewport(
    source: File,
    bounds: PoiSqliteViewport,
    limit: Int,
    filter: PhoneMapPoiSourceFilter,
): List<PoiSqlitePoint> {
    val shownInside = readPoiSqliteViewportByIds(source, bounds, filter.shown, limit)
    val shownIds = shownInside.mapNotNullTo(mutableSetOf()) { it.sourceId }
    val others =
        readPoiSqliteViewport(
            file = source,
            viewport = bounds,
            limit = limit + filter.hidden.size,
            excludedCategoryIds = filter.excludedCategoryIds,
        ).filterNot { it.sourceId in filter.hidden || it.sourceId in shownIds }
    return (shownInside + others).take(limit)
}

/** The given POIs with the categories each is filed under, so the Library can count them. */
private fun filedPois(
    file: File,
    isReadable: Boolean,
    ids: Set<Long>,
): Map<Long, Set<Int>> {
    val filed =
        if (isReadable) {
            runCatching { readPoiSqlitePoiCategories(file, ids) }.getOrDefault(emptyMap())
        } else {
            emptyMap()
        }
    return ids.associateWith { filed[it].orEmpty() }
}
