package com.glancemap.glancemapcompanionapp.map.poi

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import com.glancemap.glancemapcompanionapp.diagnostics.PhoneDebugCapture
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
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

internal data class PhoneMapPoiQueryResult(
    val pois: List<PhoneMapPoi> = emptyList(),
    val queriedSources: Int = 0,
    val failedSources: Int = 0,
    /** Read at far zoom, where only far-visible POIs show. */
    val far: Boolean = false,
)

/** Reads the companion's canonical locally-imported POI files without involving the watch. */
internal class PhoneMapPoiRepository(
    private val poiDirectoryProvider: () -> File,
) : PhoneMapPoiFiles {
    constructor(directory: File) : this({ directory })

    constructor(context: Context) : this({ PhoneOfflineStorage(context).poiDirectory() })

    override suspend fun queryViewport(
        viewport: PhoneMapViewport,
        limit: Int,
        filter: PhoneMapPoiViewportFilter,
    ): PhoneMapPoiQueryResult =
        withContext(Dispatchers.IO) {
            val band = phoneMapPoiZoomBand(viewport.zoom)
            val far = band == PhoneMapPoiZoomBand.FAR
            val bandLimit = band.resultLimit(limit)
            if (bandLimit <= 0) return@withContext PhoneMapPoiQueryResult(far = far)
            val enabledSourceFileNames = filter.enabledSourceFileNames
            // At far zoom a file with no far category and no POI switched on one by one is not even opened.
            val sources =
                poiSourceFiles(poiDirectoryProvider()).mapNotNull { source ->
                    filter
                        .sourceFilter(source.name, band)
                        ?.takeIf { enabledSourceFileNames == null || source.name in enabledSourceFileNames }
                        ?.let { source to it }
                }
            if (sources.isEmpty()) return@withContext PhoneMapPoiQueryResult(far = far)

            val pois = mutableListOf<PhoneMapPoi>()
            var queriedSources = 0
            var failedSources = 0
            val perSourceLimit = max(MINIMUM_PER_SOURCE_LIMIT, bandLimit / sources.size)
            for ((source, sourceFilter) in sources) {
                // A superseded query stops here instead of reading every remaining file before it is discarded.
                ensureActive()
                val remaining = bandLimit - pois.size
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
                            sourceFilter,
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
            PhoneMapPoiQueryResult(pois, queriedSources, failedSources, far)
        }

    override suspend fun sourceFileNames(): List<String> {
        val files = withContext(Dispatchers.IO) { poiSourceFiles(poiDirectoryProvider()) }
        return files.map(File::getName)
    }

    override suspend fun sources(
        disabledSourceFileNames: Set<String>,
        disabledCategoryIds: Map<String, Set<Int>>,
        oneByOne: PhoneMapPoiOneByOne,
    ): List<PhoneMapPoiSource> =
        withContext(Dispatchers.IO) {
            val timing = PhoneMapPoiSourceReadTiming()
            val files = poiSourceFiles(poiDirectoryProvider())
            files
                .map { file ->
                    timing.file { readSource(file, disabledSourceFileNames, disabledCategoryIds, oneByOne, timing) }
                }.also { timing.log(files.size) }
        }

    override suspend fun source(
        fileName: String,
        disabledSourceFileNames: Set<String>,
        disabledCategoryIds: Map<String, Set<Int>>,
        oneByOne: PhoneMapPoiOneByOne,
    ): PhoneMapPoiSource? =
        withContext(Dispatchers.IO) {
            managedPoiFile(fileName)
                .takeIf(File::isFile)
                ?.let { readSource(it, disabledSourceFileNames, disabledCategoryIds, oneByOne) }
        }

    override suspend fun poiCategoryIds(
        fileName: String,
        poiId: Long,
    ): Set<Int> =
        withContext(Dispatchers.IO) {
            readPoiSqlitePoiCategories(managedPoiFile(fileName), setOf(poiId))[poiId].orEmpty()
        }

    override suspend fun categoryPois(
        fileName: String,
        categoryIds: Set<Int>,
        limit: Int,
    ): List<PhoneMapPoi> =
        withContext(Dispatchers.IO) {
            val file = managedPoiFile(fileName)
            readPoiSqliteCategoryPoints(file, categoryIds, limit).mapNotNull { it.toPhoneMapPoi(file.name) }
        }

    override suspend fun renameSource(
        fileName: String,
        newName: String,
    ): String =
        phoneMapPoiFileNameLock.withLock {
            withContext(Dispatchers.IO) {
                val source = managedPoiFile(fileName)
                require(source.isFile) { "The POI source could not be found." }
                val target = File(poiDirectoryProvider(), phoneMapPoiFileName(newName))
                if (source != target) {
                    require(!target.exists()) { "A POI source with that name already exists." }
                    require(source.renameTo(target)) { "The POI source could not be renamed." }
                }
                target.name
            }
        }

    override suspend fun deleteSource(fileName: String) {
        val requestedAtNanos = System.nanoTime()
        phoneMapPoiFileNameLock.withLock {
            val lockedAtNanos = System.nanoTime()
            withContext(Dispatchers.IO) { deleteSourceFile(fileName) }
            PhoneDebugCapture.log(
                "PhoneMapPoi",
                "event=source_delete lock_wait_ms=${phoneMapPoiElapsedMs(requestedAtNanos, lockedAtNanos)} " +
                    "delete_ms=${phoneMapPoiElapsedMs(lockedAtNanos)}",
            )
        }
    }

    /** Deletes [fileName] for a caller that already holds [phoneMapPoiFileNameLock]. */
    fun deleteSourceFile(fileName: String) {
        val source = managedPoiFile(fileName)
        require(!source.exists() || source.delete()) { "The POI source could not be deleted." }
    }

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
    }
}

private const val POI_FILE_EXTENSION = ".poi"

/** The `.poi` files directly in [directory], in name order; listing them opens none. */
private fun poiSourceFiles(directory: File): List<File> =
    directory
        .listFiles()
        ?.asSequence()
        ?.filter { it.isFile && it.name.endsWith(POI_FILE_EXTENSION, ignoreCase = true) }
        ?.sortedBy { it.name.lowercase(Locale.ROOT) }
        ?.toList()
        .orEmpty()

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

/**
 * POIs switched on one by one inside hidden categories first, then the file's other shown POIs.
 * Hidden categories are excluded in SQL, and it reads past POIs hidden one by one so they do not
 * take the visible ones' places. At far zoom the other POIs are only those of the far categories,
 * also matched in SQL, and none when the file has no far category.
 */
private fun readSourceViewport(
    source: File,
    bounds: PoiSqliteViewport,
    limit: Int,
    filter: PhoneMapPoiSourceFilter,
): List<PoiSqlitePoint> {
    val shownInside = readPoiSqliteViewportByIds(source, bounds, filter.shown, limit)
    val shownIds = shownInside.mapNotNullTo(mutableSetOf()) { it.sourceId }
    val required = filter.requiredCategoryIds
    val others =
        if (required != null && required.isEmpty()) {
            emptyList()
        } else {
            readPoiSqliteViewport(
                file = source,
                viewport = bounds,
                limit = limit + filter.hidden.size,
                excludedCategoryIds = filter.excludedCategoryIds,
                requiredCategoryIds = required.orEmpty(),
            ).filterNot { it.sourceId in filter.hidden || it.sourceId in shownIds }
        }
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

private fun readSource(
    file: File,
    disabledSourceFileNames: Set<String>,
    disabledCategoryIds: Map<String, Set<Int>>,
    oneByOne: PhoneMapPoiOneByOne,
    timing: PhoneMapPoiSourceReadTiming = PhoneMapPoiSourceReadTiming(),
): PhoneMapPoiSource {
    val isReadable = timing.validate { isPhoneMapPoiFileValid(file) }
    return PhoneMapPoiSource(
        fileName = file.name,
        isReadable = isReadable,
        isEnabled = file.name !in disabledSourceFileNames,
        poiCount = timing.count { file.takeIf { isReadable }?.let(::readPoiPointCount) },
        categories =
            timing.categories {
                if (isReadable) {
                    runCatching { readPoiSqliteCategories(file) }.getOrDefault(emptyList())
                } else {
                    emptyList()
                }
            },
        disabledCategoryIds = disabledCategoryIds[file.name].orEmpty(),
        hiddenPois = timing.filed { filedPois(file, isReadable, oneByOne.hidden[file.name].orEmpty()) },
        shownPois = timing.filed { filedPois(file, isReadable, oneByOne.shown[file.name].orEmpty()) },
    )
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
