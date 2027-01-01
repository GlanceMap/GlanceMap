package com.glancemap.glancemapcompanionapp.map.terrain

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import com.glancemap.glancemapcompanionapp.library.PhoneOfflineDataCheckCache
import com.glancemap.glancemapcompanionapp.map.diagnostics.PhoneFolderSourceDiagnostics
import com.glancemap.glancemapcompanionapp.map.diagnostics.diagnosticSummary
import com.glancemap.glancemapcompanionapp.map.diagnostics.elapsedMillisSince
import com.glancemap.glancemapcompanionapp.map.diagnostics.phoneFolderStorageKind
import com.glancemap.glancemapcompanionapp.map.offline.bundle.isUsablePhoneDemFile
import com.glancemap.glancemapcompanionapp.map.source.PHONE_ELEVATION_FOLDER_PREFERENCES
import com.glancemap.glancemapcompanionapp.map.source.PHONE_SOURCE_FOLDER_URI_KEY
import java.io.File
import java.io.InputStream

private const val ELEVATION_FOLDER_TARGET_SCAN_MAX_DEPTH = 3
private const val INVALID_DEM_REASON = "invalid_dem"

internal enum class PhoneElevationFolderError {
    PERMISSION_LOST,
    SCAN_FAILED,
    COPY_FAILED,
}

internal data class PhoneElevationFolderSyncResult(
    val folderName: String? = null,
    val validCount: Int = 0,
    val importedCount: Int = 0,
    val reusedCount: Int = 0,
    val invalidCount: Int = 0,
    val error: PhoneElevationFolderError? = null,
)

internal data class PhoneElevationFolderInput(
    val name: String?,
    val isFile: Boolean,
    val openInputStream: () -> InputStream?,
)

/**
 * Imports selected SAF elevation content into the canonical private elevation tree. A tile that is already there is
 * checked in full once: [checks] keeps the result until the file's size or modification time changes.
 */
internal class PhoneElevationFolderImporter(
    private val elevationDirectory: File,
    /** Receives the tile file name and why it was not installed; diagnostics only. */
    private val onFileNotInstalled: (fileName: String, reason: String) -> Unit = { _, _ -> },
    private val checks: PhoneOfflineDataCheckCache? = null,
    /** Checks a file's contents as the tile of the given name, which a temporary copy does not carry itself. */
    private val isUsableDemFile: (file: File, tileName: String) -> Boolean = ::isUsablePhoneDemFile,
) {
    // Promotion keeps a valid canonical DEM intact until its replacement validates.
    @Suppress("CyclomaticComplexMethod")
    fun synchronize(
        inputs: List<PhoneElevationFolderInput>,
        folderName: String? = null,
    ): PhoneElevationFolderSyncResult {
        var imported = 0
        var reused = 0
        var invalid = 0
        var firstError: PhoneElevationFolderError? = null
        val installedFiles = installedElevationFiles()
        inputs.forEach { input ->
            val fileName = phoneElevationFolderFileName(input.name)
            if (!input.isFile || fileName == null) return@forEach
            val target = installedFiles.getOrPut(fileName) { File(elevationDirectory, fileName) }
            if (isInstalledTileUsable(target)) {
                reused += 1
                return@forEach
            }
            val temporary = File(elevationDirectory, "$fileName.import.part")
            val notInstalledReason = installTile(input, temporary, target)
            if (notInstalledReason?.startsWith(INVALID_DEM_REASON) == true) invalid += 1
            if (notInstalledReason == null) {
                imported += 1
            } else {
                onFileNotInstalled(fileName, notInstalledReason)
                temporary.delete()
                if (firstError == null && invalid == 0) {
                    firstError = PhoneElevationFolderError.COPY_FAILED
                }
            }
        }
        checks?.save()
        return PhoneElevationFolderSyncResult(
            folderName = folderName,
            validCount = imported + reused,
            importedCount = imported,
            reusedCount = reused,
            invalidCount = invalid,
            error = firstError,
        )
    }

    /** Copies one tile through [temporary]; null when installed, otherwise why it was not. */
    private fun installTile(
        input: PhoneElevationFolderInput,
        temporary: File,
        target: File,
    ): String? =
        runCatching {
            if (!elevationDirectory.exists() && !elevationDirectory.mkdirs()) return@runCatching "directory_unavailable"
            temporary.delete()
            input.openInputStream()?.use { source ->
                temporary.outputStream().use { destination -> source.copyTo(destination) }
            } ?: return@runCatching "stream_unavailable"
            if (!isUsableDemFile(temporary, target.name)) {
                return@runCatching "$INVALID_DEM_REASON bytes=${temporary.length()}"
            }
            if (target.exists() && !target.delete()) return@runCatching "replace_failed"
            if (!temporary.renameTo(target)) return@runCatching "rename_failed"
            checks?.recordUsable(target)
            null
        }.getOrElse { failure -> "copy_failed ${failure.diagnosticSummary()}" }

    private fun isInstalledTileUsable(file: File): Boolean {
        if (!file.isFile) return false
        val check = { tile: File -> isUsableDemFile(tile, tile.name) }
        return checks?.isUsable(file, check) ?: check(file)
    }

    /** The first file of each name in the elevation tree, found in one walk for the whole folder. */
    private fun installedElevationFiles(): MutableMap<String, File> {
        val files = mutableMapOf<String, File>()
        elevationDirectory
            .takeIf(File::isDirectory)
            ?.walkTopDown()
            ?.maxDepth(ELEVATION_FOLDER_TARGET_SCAN_MAX_DEPTH)
            ?.filter(File::isFile)
            ?.forEach { file -> files.getOrPut(file.name) { file } }
        return files
    }
}

/** Persists a direct SAF import source; Mapsforge continues to read only [PhoneElevationStore]. */
internal class PhoneElevationFolderSource(
    private val context: Context,
    private val elevationStore: PhoneElevationStore = PhoneElevationStore(context),
    private val checks: PhoneOfflineDataCheckCache = PhoneOfflineDataCheckCache.shared(context),
) {
    fun hasSelectedFolder(): Boolean = selectedFolderUri() != null

    fun selectFolder(uri: Uri): PhoneElevationFolderError? {
        val previousUri = selectedFolderUri()
        val selection =
            runCatching {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                preferences().edit().putString(KEY_FOLDER_URI, uri.toString()).apply()
                if (previousUri != null && previousUri != uri) releasePermission(previousUri)
            }
        PhoneFolderSourceDiagnostics.folderSelected(
            context = context,
            source = DIAGNOSTIC_SOURCE,
            uri = uri,
            replacedPrevious = previousUri != null && previousUri != uri,
            failure = selection.exceptionOrNull(),
        )
        return selection.fold(
            onSuccess = { null },
            onFailure = { PhoneElevationFolderError.PERMISSION_LOST },
        )
    }

    fun clearSelectedFolder() {
        selectedFolderUri()?.let(::releasePermission)
        preferences().edit().remove(KEY_FOLDER_URI).apply()
        PhoneFolderSourceDiagnostics.log(DIAGNOSTIC_SOURCE, "folder_cleared")
    }

    // Permission loss is a distinct recoverable state for persisted SAF access; content providers may
    // throw framework-specific exceptions.
    @Suppress("ReturnCount", "TooGenericExceptionCaught")
    fun syncSelectedFolder(): PhoneElevationFolderSyncResult {
        val treeUri = selectedFolderUri() ?: return PhoneElevationFolderSyncResult()
        val startedAtMs = System.currentTimeMillis()
        PhoneFolderSourceDiagnostics.log(
            DIAGNOSTIC_SOURCE,
            "scan_started",
            "storage=${phoneFolderStorageKind(treeUri)}",
        )
        val folder = runCatching { DocumentFile.fromTreeUri(context, treeUri) }.getOrNull()
        if (folder == null || !folder.canRead()) {
            PhoneFolderSourceDiagnostics.log(
                DIAGNOSTIC_SOURCE,
                "scan_failed",
                "error=${PhoneElevationFolderError.PERMISSION_LOST} folderResolved=${folder != null} " +
                    "durationMs=${elapsedMillisSince(startedAtMs)}",
            )
            return PhoneElevationFolderSyncResult(error = PhoneElevationFolderError.PERMISSION_LOST)
        }
        return try {
            val documents = folder.listFiles()
            importer()
                .synchronize(
                    inputs =
                        documents.map { document ->
                            PhoneElevationFolderInput(
                                name = document.name,
                                isFile = document.isFile,
                                openInputStream = { context.contentResolver.openInputStream(document.uri) },
                            )
                        },
                    folderName = folder.name?.takeIf(String::isNotBlank),
                ).also { result ->
                    PhoneFolderSourceDiagnostics.log(
                        DIAGNOSTIC_SOURCE,
                        "scan_completed",
                        "entries=${documents.size} valid=${result.validCount} imported=${result.importedCount} " +
                            "reused=${result.reusedCount} invalid=${result.invalidCount} " +
                            "error=${result.error ?: "none"} durationMs=${elapsedMillisSince(startedAtMs)}",
                    )
                }
        } catch (failure: SecurityException) {
            logScanFailure(PhoneElevationFolderError.PERMISSION_LOST, failure, startedAtMs)
            PhoneElevationFolderSyncResult(error = PhoneElevationFolderError.PERMISSION_LOST)
        } catch (failure: Exception) {
            logScanFailure(PhoneElevationFolderError.SCAN_FAILED, failure, startedAtMs)
            PhoneElevationFolderSyncResult(error = PhoneElevationFolderError.SCAN_FAILED)
        }
    }

    private fun importer() =
        PhoneElevationFolderImporter(
            elevationDirectory = elevationStore.directory,
            onFileNotInstalled = { fileName, reason ->
                PhoneFolderSourceDiagnostics.log(
                    DIAGNOSTIC_SOURCE,
                    "file_not_installed",
                    "tile=$fileName reason=$reason",
                )
            },
            checks = checks,
        )

    private fun logScanFailure(
        error: PhoneElevationFolderError,
        failure: Throwable,
        startedAtMs: Long,
    ) {
        PhoneFolderSourceDiagnostics.log(
            DIAGNOSTIC_SOURCE,
            "scan_failed",
            "error=$error ${failure.diagnosticSummary()} durationMs=${elapsedMillisSince(startedAtMs)}",
        )
    }

    private fun selectedFolderUri(): Uri? = preferences().getString(KEY_FOLDER_URI, null)?.let(Uri::parse)

    private fun releasePermission(uri: Uri) {
        runCatching {
            context.contentResolver.releasePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    private fun preferences() = context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    private companion object {
        const val PREFERENCES_NAME = PHONE_ELEVATION_FOLDER_PREFERENCES
        const val DIAGNOSTIC_SOURCE = "elevation_folder"
        const val KEY_FOLDER_URI = PHONE_SOURCE_FOLDER_URI_KEY
    }
}

internal fun phoneElevationFolderFileName(name: String?): String? =
    name
        ?.trim()
        ?.takeIf(String::isNotBlank)
        ?.takeIf { value -> value == File(value).name && !value.contains('\\') }
        ?.takeIf(String::isPhoneDemFileName)
