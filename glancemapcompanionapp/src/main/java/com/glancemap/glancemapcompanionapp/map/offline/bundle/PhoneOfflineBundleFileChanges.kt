package com.glancemap.glancemapcompanionapp.map.offline.bundle

import com.glancemap.glancemapcompanionapp.map.storage.PhoneOfflineStorage
import com.glancemap.trailcore.dem.isStagedMapterhornFile
import java.io.File

/**
 * Tells whether a download operation changed any installed map, POI, routing or elevation file, so a run that
 * found everything already on the phone does not make the map screen reload the map and re-read every POI file.
 *
 * The baseline is taken when an operation first runs and kept through pauses, failures and retries in the same
 * process, so files changed by an earlier, interrupted run still count. Without a baseline (the process was
 * restarted), the operation is treated as having changed files, as before.
 */
internal object PhoneOfflineBundleFileChanges {
    private var baseline: Map<String, String>? = null

    @Synchronized
    fun begin(roots: List<File>) {
        if (baseline == null) baseline = phoneOfflineFileStamps(roots)
    }

    /** Whether anything changed since [begin]; ends the operation's tracking. */
    @Synchronized
    fun finish(roots: List<File>): Boolean {
        val before = baseline
        baseline = null
        return before == null || before != phoneOfflineFileStamps(roots)
    }
}

internal fun PhoneOfflineStorage.bundleFileRoots(): List<File> {
    val roots = listOf(mapsDirectory(), poiDirectory(), routingDirectory())
    return roots + elevationDirectory()
}

/** Size and modification time of every installed file; hidden files and partial downloads are left out. */
internal fun phoneOfflineFileStamps(roots: List<File>): Map<String, String> =
    roots
        .filter(File::isDirectory)
        .flatMap { root ->
            root
                .walkTopDown()
                .maxDepth(MAX_DEPTH)
                .filter { file -> file.isFile && !file.name.startsWith(".") && !file.name.isPartialDownload() }
                .filterNot(::isStagedMapterhornFile)
                .toList()
        }.associate { file -> file.absolutePath to "${file.length()}:${file.lastModified()}" }

private fun String.isPartialDownload(): Boolean = PARTIAL_SUFFIXES.any { suffix -> endsWith(suffix, ignoreCase = true) }

private val PARTIAL_SUFFIXES = listOf(".part", ".tmp")

/** Elevation tiles sit three levels down: source, latitude folder, tile. */
private const val MAX_DEPTH = 3
