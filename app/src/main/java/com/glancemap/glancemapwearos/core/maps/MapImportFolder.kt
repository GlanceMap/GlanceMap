package com.glancemap.glancemapwearos.core.maps

import android.content.Context
import android.util.Log
import com.glancemap.glancemapwearos.data.repository.MapRepositoryImpl
import com.glancemap.glancemapwearos.presentation.SyncManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.mapsforge.map.reader.MapFile
import java.io.File
import java.io.IOException
import java.io.InputStream

/**
 * Imports `.map` files that were copied with `adb push` into the app's own external files folder
 * (`Android/data/<package>/files/map-import/`), so maps can come from a computer without a debuggable build
 * (GitHub issue #129).
 *
 * Mapsforge rejects a file whose header size does not match its length, so a push that is still running or
 * was cut short is left in place and retried on the next resume. A map that already exists is never replaced.
 */
internal class MapImportFolder(
    private val context: Context,
    private val mapRepository: MapRepositoryImpl,
    private val syncManager: SyncManager,
    private val scope: CoroutineScope,
) {
    private val mutex = Mutex()

    /** Creates the folder, so `adb push` works once the app has run, then imports what is waiting there. */
    fun importPendingInBackground() {
        scope.launch(Dispatchers.IO) {
            runCatching { importPending() }
                .onFailure { error ->
                    if (error is CancellationException) throw error
                    Log.w(TAG, "Map import folder scan failed", error)
                }
        }
    }

    private suspend fun importPending() {
        val importDir = context.getExternalFilesDir(null)?.let { File(it, IMPORT_DIR_NAME) } ?: return
        if (!importDir.isDirectory && !importDir.mkdirs()) return
        val results =
            mutex.withLock {
                importMapsFromFolder(
                    importDir = importDir,
                    mapExists = { name -> mapRepository.fileExists(name) },
                    opensAsMap = ::opensAsMapsforgeMap,
                    usableBytes = { context.getDir("maps", Context.MODE_PRIVATE).usableSpace },
                    save = { name, input, size ->
                        mapRepository.saveMapFileAtomic(
                            fileName = name,
                            inputStream = input,
                            onProgress = {},
                            expectedSize = size,
                            computeSha256 = false,
                            diagnosticContext = "map_import_folder",
                            keepPartialOnCancel = false,
                            keepPartialOnFailure = false,
                        )
                    },
                )
            }
        results.forEach { Log.i(TAG, "${it.fileName}: ${it.outcome}") }
        if (results.any { it.outcome == MapImportOutcome.IMPORTED }) {
            syncManager.requestMapSync()
        }
    }

    private fun opensAsMapsforgeMap(file: File): Boolean =
        runCatching {
            val mapFile = MapFile(file)
            try {
                mapFile.boundingBox()
            } finally {
                runCatching { mapFile.close() }
            }
        }.isSuccess

    companion object {
        const val IMPORT_DIR_NAME = "map-import"
        private const val TAG = "MapImportFolder"
    }
}

internal enum class MapImportOutcome {
    IMPORTED,
    SKIPPED_ALREADY_EXISTS,
    SKIPPED_INCOMPLETE_OR_INVALID,
    SKIPPED_NOT_ENOUGH_SPACE,
    FAILED,
}

internal data class MapImportResult(
    val fileName: String,
    val outcome: MapImportOutcome,
)

/** Keeps a little room free after the copy so the watch never runs completely out of storage. */
internal const val MAP_IMPORT_FREE_SPACE_MARGIN_BYTES = 64L * 1024L * 1024L

/**
 * Copies each valid `.map` in [importDir] into the maps folder through [save], then deletes the pushed copy.
 * Anything skipped stays in [importDir]; the existing map is never touched.
 */
internal suspend fun importMapsFromFolder(
    importDir: File,
    mapExists: suspend (String) -> Boolean,
    opensAsMap: (File) -> Boolean,
    usableBytes: () -> Long,
    save: suspend (fileName: String, input: InputStream, size: Long) -> Unit,
): List<MapImportResult> {
    val candidates =
        importDir
            .listFiles { file -> file.isFile && isImportableMapFileName(file.name) }
            ?.sortedBy { it.name }
            .orEmpty()
    return candidates.map { file ->
        val name = file.name
        val outcome =
            when {
                mapExists(name) -> MapImportOutcome.SKIPPED_ALREADY_EXISTS
                !opensAsMap(file) -> MapImportOutcome.SKIPPED_INCOMPLETE_OR_INVALID
                usableBytes() < file.length() + MAP_IMPORT_FREE_SPACE_MARGIN_BYTES ->
                    MapImportOutcome.SKIPPED_NOT_ENOUGH_SPACE
                else -> copyThenDelete(file, save)
            }
        MapImportResult(name, outcome)
    }
}

private suspend fun copyThenDelete(
    file: File,
    save: suspend (fileName: String, input: InputStream, size: Long) -> Unit,
): MapImportOutcome =
    try {
        val size = file.length()
        file.inputStream().use { input -> save(file.name, input, size) }
        file.delete()
        MapImportOutcome.IMPORTED
    } catch (_: IOException) {
        // The safe write removes its temporary file; the pushed copy stays for another try.
        MapImportOutcome.FAILED
    }

internal fun isImportableMapFileName(name: String): Boolean =
    name.endsWith(".map", ignoreCase = true) &&
        !name.startsWith(".") &&
        name.length > ".map".length &&
        name == File(name).name
