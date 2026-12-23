package com.glancemap.glancemapcompanionapp.map.poi

import android.content.Context
import com.glancemap.glancemapcompanionapp.map.storage.PhoneOfflineStorage
import com.glancemap.glancemapcompanionapp.map.storage.syncToDisk
import com.glancemap.glancemapcompanionapp.refuges.PoiSqliteCodec
import com.glancemap.glancemapcompanionapp.refuges.PoiSqlitePoint
import com.glancemap.glancemapcompanionapp.refuges.PoiSqliteWriteOptions
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/**
 * Persists phone-created POIs in the same SQLite format already consumed by the map overlay. [onCreated] runs
 * after a new place is written; the app uses it to turn My creation back on so the new place shows.
 */
internal class PhoneMapUserPoiStore(
    private val poiDirectoryProvider: () -> File,
    private val onCreated: () -> Unit = {},
) {
    constructor(context: Context) : this(
        { PhoneOfflineStorage(context).poiDirectory() },
        { PhoneMapPoiSourceVisibilityPreferences(context).setEnabled(USER_POI_FILE_NAME, true) },
    )

    fun create(
        latitude: Double,
        longitude: Double,
        name: String,
    ): String {
        require(latitude in -90.0..90.0 && latitude.isFinite()) { "Invalid POI latitude." }
        require(longitude in -180.0..180.0 && longitude.isFinite()) { "Invalid POI longitude." }

        val directory = poiDirectoryProvider()
        check(directory.exists() || directory.mkdirs()) { "Unable to create the POI directory." }
        val file = File(directory, USER_POI_FILE_NAME)
        val points = if (file.exists()) PoiSqliteCodec.read(file) else emptyList()
        val normalizedName = normalizePhoneUserPoiName(name)
        val updatedPoints =
            points +
                PoiSqlitePoint(
                    lat = latitude,
                    lon = longitude,
                    categoryName = USER_POI_CATEGORY,
                    tags =
                        linkedMapOf(
                            "name" to normalizedName,
                            "tourism" to "information",
                            "description" to "Created on phone",
                        ),
                )

        writeAll(directory, updatedPoints)
        onCreated()
        return normalizedName
    }

    fun rename(
        sourceId: Long,
        name: String,
    ) {
        val normalizedName = normalizePhoneUserPoiName(name)
        update { points ->
            points.map { if (it.sourceId == sourceId) it.copy(tags = it.tags + ("name" to normalizedName)) else it }
        }
    }

    fun delete(sourceId: Long) {
        update { points -> points.filterNot { it.sourceId == sourceId } }
    }

    private fun update(change: (List<PoiSqlitePoint>) -> List<PoiSqlitePoint>) {
        val directory = poiDirectoryProvider()
        val file = File(directory, USER_POI_FILE_NAME)
        require(file.isFile) { "Your saved places could not be found." }
        writeAll(directory, change(PoiSqliteCodec.read(file)))
    }

    private fun writeAll(
        directory: File,
        points: List<PoiSqlitePoint>,
    ) = replaceUserPoiFile(File(directory, USER_POI_FILE_NAME), points) { target ->
        PoiSqliteCodec.write(
            file = target,
            points = points,
            options =
                PoiSqliteWriteOptions(
                    comment = "Phone-created POIs",
                    writer = "glancemap-phone",
                    extraMetadata = mapOf("phone_user_poi" to "true"),
                ),
        )
    }

    internal companion object {
        const val USER_POI_FILE_NAME = "my-places.poi"
        private const val USER_POI_CATEGORY = "Saved places"
    }
}

/**
 * Puts [points] in place of the saved places. [write] fills a temporary file, which takes [file]'s place in one step
 * once it is on disk, so a failure or a phone that shuts down leaves the old places or the new ones, never a cut
 * file. A POI file cannot be empty, so without points the file goes.
 */
internal fun replaceUserPoiFile(
    file: File,
    points: List<PoiSqlitePoint>,
    write: (File) -> Unit,
) {
    if (points.isEmpty()) {
        check(!file.exists() || file.delete()) { "Your saved places could not be deleted." }
        return
    }
    val temporaryFile = File(file.parentFile, ".${file.name}.part")
    temporaryFile.delete()
    try {
        write(temporaryFile)
        temporaryFile.syncToDisk()
        Files.move(
            temporaryFile.toPath(),
            file.toPath(),
            StandardCopyOption.ATOMIC_MOVE,
            StandardCopyOption.REPLACE_EXISTING,
        )
    } finally {
        temporaryFile.delete()
    }
}

internal fun normalizePhoneUserPoiName(name: String): String =
    name
        .trim()
        .take(MAX_PHONE_USER_POI_NAME_LENGTH)
        .ifBlank { "Point" }

private const val MAX_PHONE_USER_POI_NAME_LENGTH = 80

/**
 * Files a settings reset hides: every POI file except the user's own places, which stay on the map so a
 * place they made is never hidden without them choosing it.
 */
internal fun phoneMapPoiFilesHiddenByReset(fileNames: Collection<String>): Set<String> {
    val userPlaces = PhoneMapUserPoiStore.USER_POI_FILE_NAME
    return fileNames.filterNot { it.equals(userPlaces, ignoreCase = true) }.toSet()
}
