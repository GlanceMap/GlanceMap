package com.glancemap.glancemapwearos.testing

import com.glancemap.glancemapwearos.core.maps.GeoBounds
import com.glancemap.glancemapwearos.data.repository.PoiCategory
import com.glancemap.glancemapwearos.data.repository.PoiPoint
import com.glancemap.glancemapwearos.data.repository.PoiRepository
import com.glancemap.glancemapwearos.data.repository.PoiViewport
import java.io.File
import java.io.InputStream

/** One POI file: its categories and how many points each category holds. */
internal data class FakePoiFile(
    val file: File,
    val pointsByCategory: Map<PoiCategory, Int>,
)

/** [PoiRepository] over in-memory files, with the enabled state the real one keeps in preferences. */
internal class InMemoryPoiRepository(
    files: List<FakePoiFile>,
) : PoiRepository {
    private val files = files.associateBy { it.file.absolutePath }.toMutableMap()
    private val enabledFiles = mutableMapOf<String, Boolean>()
    private val enabledCategories = mutableMapOf<String, Set<Int>>()
    val deletedPaths = mutableListOf<String>()

    private fun categories(path: String) =
        files[path]
            ?.pointsByCategory
            ?.keys
            ?.toList()
            .orEmpty()

    override suspend fun listPoiFiles(): List<File> = synchronized(this) { files.values.map { it.file } }

    override suspend fun savePoiFileAtomic(
        fileName: String,
        inputStream: InputStream,
        onProgress: (bytesCopied: Long) -> Unit,
        expectedSize: Long?,
        resumeOffset: Long,
        diagnosticContext: String?,
        expectedSha256: String?,
        keepPartialOnCancel: Boolean,
        keepPartialOnFailure: Boolean,
    ): String? = throw UnsupportedOperationException("not used")

    override suspend fun deletePoiFile(path: String): Boolean =
        synchronized(this) {
            deletedPaths += path
            files.remove(path) != null
        }

    override suspend fun fileExists(fileName: String): Boolean {
        val names = synchronized(this) { files.values.map { it.file.name } }
        return fileName in names
    }

    override suspend fun readCategories(path: String): List<PoiCategory> = synchronized(this) { categories(path) }

    override suspend fun readCoverageBounds(path: String): GeoBounds? = null

    override suspend fun readLinkedGpxWaypointFileName(path: String): String? = null

    override suspend fun findGpxWaypointPoiFiles(gpxFileName: String): List<File> = emptyList()

    override suspend fun updateLinkedGpxWaypointFileName(
        previousGpxFileName: String,
        newGpxFileName: String,
    ): Int = 0

    override suspend fun isFileEnabled(path: String): Boolean = synchronized(this) { enabledFiles[path] ?: true }

    override suspend fun setFileEnabled(
        path: String,
        enabled: Boolean,
    ) {
        synchronized(this) { enabledFiles[path] = enabled }
    }

    override suspend fun getEnabledCategories(
        path: String,
        availableCategoryIds: Set<Int>,
    ): Set<Int> = synchronized(this) { enabledCategories[path] ?: availableCategoryIds }

    override suspend fun setEnabledCategories(
        path: String,
        enabledCategoryIds: Set<Int>,
    ) {
        synchronized(this) { enabledCategories[path] = enabledCategoryIds }
    }

    override suspend fun countPoiPoints(
        path: String,
        categoryIds: Set<Int>,
    ): Int =
        synchronized(this) {
            files[path]
                ?.pointsByCategory
                ?.filterKeys { it.id in categoryIds }
                ?.values
                ?.sum() ?: 0
        }

    override suspend fun queryPoiPointsByCategories(
        path: String,
        categoryIds: Set<Int>,
        limit: Int,
    ): List<PoiPoint> = emptyList()

    override suspend fun queryPoiPoints(
        path: String,
        viewport: PoiViewport,
        enabledCategoryIds: Set<Int>,
        limit: Int,
    ): List<PoiPoint> = emptyList()

    override suspend fun searchPoiPoints(
        path: String,
        query: String,
        enabledCategoryIds: Set<Int>,
        limit: Int,
    ): List<PoiPoint> = emptyList()

    override suspend fun deleteVisibilityState(path: String) {
        synchronized(this) {
            enabledFiles.remove(path)
            enabledCategories.remove(path)
        }
    }
}
