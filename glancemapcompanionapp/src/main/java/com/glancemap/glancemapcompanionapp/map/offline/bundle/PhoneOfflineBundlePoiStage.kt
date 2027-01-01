package com.glancemap.glancemapcompanionapp.map.offline.bundle

import android.content.Context
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPoiSourceVisibilityPreferences
import com.glancemap.glancemapcompanionapp.map.poi.forgetPoisSwitchedOneByOne
import com.glancemap.glancemapcompanionapp.map.poi.isPhoneMapPoiFileValid
import com.glancemap.glancemapcompanionapp.map.poi.phoneMapPoiStorageDirectory
import com.glancemap.glancemapcompanionapp.refuges.BBox
import com.glancemap.glancemapcompanionapp.refuges.OsmOverpassPoiImporter
import kotlinx.coroutines.CancellationException
import org.mapsforge.core.model.BoundingBox
import java.io.File
import java.io.IOException

/** How a run gets the bundle's POI file. */
internal enum class PhoneOfflineBundlePoiPlan {
    /** POI is not part of this run, or a file made from the same choice is reused. */
    NONE,

    /** The OpenAndroMaps `<area>-poi.zip`, exactly as before the choice existed. */
    DOWNLOAD_OPEN_ANDRO_MAPS,

    /** Built from OpenStreetMap through Overpass; the OpenAndroMaps zip is not downloaded. */
    BUILD_FROM_OSM,
}

internal fun phoneOfflineBundlePoiPlan(
    selection: PhoneOfflineBundleSelection,
    hasReusableFile: Boolean,
): PhoneOfflineBundlePoiPlan =
    when {
        hasReusableFile || !selection.includePoi -> PhoneOfflineBundlePoiPlan.NONE
        selection.poiSource.isOsm -> PhoneOfflineBundlePoiPlan.BUILD_FROM_OSM
        else -> PhoneOfflineBundlePoiPlan.DOWNLOAD_OPEN_ANDRO_MAPS
    }

/** One POI stage request; [mapBounds] reads the installed map's area, which an OpenStreetMap build needs. */
internal data class PhoneOfflineBundlePoiRequest(
    val selection: PhoneOfflineBundleSelection,
    val replaceExisting: Boolean,
    val expectedArchiveSize: Long?,
    val previous: PhoneInstalledBundle?,
    val mapBounds: () -> BoundingBox?,
)

/** Reports which file the stage works on and, once it fails, a message for the failed popup. */
internal fun interface PhoneOfflineBundlePoiFailureContext {
    fun set(
        fileName: String,
        detail: String,
    )
}

/**
 * The bundle's POI stage: reuses a file made from the same choice, downloads the OpenAndroMaps POI zip, or builds
 * the POI file from OpenStreetMap. An OpenStreetMap file is written under a temporary name and moved over the
 * installed one only once it is complete and readable, so a failure or a pause keeps the earlier file.
 */
internal class PhoneOfflineBundlePoiStage(
    context: Context,
    private val archiveInstaller: PhoneOfflineBundleArchiveInstaller,
    private val osmImporter: OsmOverpassPoiImporter = OsmOverpassPoiImporter(context),
) {
    private val applicationContext = context.applicationContext

    fun findReusable(
        selection: PhoneOfflineBundleSelection,
        forces: PhoneOfflineBundleRefreshForces,
        existing: PhoneInstalledBundle?,
        recovery: PhoneOfflineBundleRecovery?,
    ): File? =
        if (forces.forcePoi && selection.includePoi) {
            null
        } else {
            resolvePhoneOfflineBundleLocalAsset(
                candidateFileNames = phoneOfflineBundlePoiCandidates(selection, existing, recovery),
                findValidAsset = { fileName -> File(poiDirectory(), fileName).takeIf(::isPhoneMapPoiFileValid) },
            )
        }

    suspend fun download(
        request: PhoneOfflineBundlePoiRequest,
        failureContext: PhoneOfflineBundlePoiFailureContext,
        onResponseMetadata: (PhoneOfflineRemoteFileMetadata) -> Unit,
        onProgress: (PhoneOfflineBundleProgress) -> Unit,
    ): PhoneOfflineInstalledPoi? =
        when (phoneOfflineBundlePoiPlan(request.selection, hasReusableFile = false)) {
            PhoneOfflineBundlePoiPlan.NONE -> null
            PhoneOfflineBundlePoiPlan.DOWNLOAD_OPEN_ANDRO_MAPS -> {
                val area = request.selection.area
                failureContext.set(phoneOfflineRemoteFileName(area.poiZipUrl), "")
                archiveInstaller
                    .downloadAndInstallPoi(
                        url = area.poiZipUrl,
                        areaId = area.id,
                        replaceExisting = request.replaceExisting,
                        expectedArchiveSize = request.expectedArchiveSize,
                        onResponseMetadata = onResponseMetadata,
                        onProgress = onProgress,
                    ).also { installed ->
                        if (!installed.reusedExisting) {
                            PhoneMapPoiSourceVisibilityPreferences(applicationContext)
                                .forgetPoisSwitchedOneByOne(installed.fileName)
                        }
                    }
            }
            PhoneOfflineBundlePoiPlan.BUILD_FROM_OSM -> buildFromOsm(request, failureContext, onProgress)
        }

    /**
     * Switching between OpenAndroMaps and OpenStreetMap installs a file under another name: once the bundle record
     * names the new file, the earlier one is removed so the map does not show both. A file kept by the same kind
     * of source is never touched here.
     */
    fun removeReplacedPoi(
        previous: PhoneInstalledBundle?,
        completed: PhoneInstalledBundle,
    ) {
        val previousName =
            previous
                ?.takeIf { it.poiSource.kind != completed.poiSource.kind }
                ?.poiFileName
                ?.let { File(it).name }
                ?.takeIf { it.isNotBlank() && it != File(completed.poiFileName).name }
                ?: return
        deletePhoneOfflinePoiFileWithJournal(File(poiDirectory(), previousName))
    }

    fun cancelActiveImport() {
        osmImporter.cancelActiveImport()
    }

    @Suppress("TooGenericExceptionCaught") // Every importer failure removes the temporary file first.
    private suspend fun buildFromOsm(
        request: PhoneOfflineBundlePoiRequest,
        failureContext: PhoneOfflineBundlePoiFailureContext,
        onProgress: (PhoneOfflineBundleProgress) -> Unit,
    ): PhoneOfflineInstalledPoi {
        val fileName = phoneOfflineBundleOsmPoiFileName(request.selection.area)
        failureContext.set(fileName, "")
        val directory = poiDirectory().apply { mkdirs() }
        val temporary = File(directory, ".$fileName.part")
        try {
            val bounds =
                checkNotNull(request.mapBounds()) {
                    applicationContext.getString(R.string.offline_bundle_maps_must_be_installed_before_osm_poi)
                }
            deletePhoneOfflinePoiFileWithJournal(temporary)
            osmImporter.importBundleArea(
                bbox = BBox(bounds.minLongitude, bounds.minLatitude, bounds.maxLongitude, bounds.maxLatitude),
                outputFile = temporary,
                selectedCategoryIds = request.selection.poiSource.osmCategoryIds,
                reportProgress = { percent, status ->
                    onProgress(
                        PhoneOfflineBundleProgress(
                            phase = PhoneOfflineBundlePhase.DOWNLOADING_POI,
                            percent = percent.coerceIn(0, PERCENT_COMPLETE),
                            detail = status,
                        ),
                    )
                },
            )
            if (!isPhoneMapPoiFileValid(temporary)) downloadFailure(PhoneOfflineBundleFailure.INVALID_POI)
            onProgress(PhoneOfflineBundleProgress(phase = PhoneOfflineBundlePhase.INSTALLING_POI))
            replacePhoneOfflinePoiFile(temporary, File(directory, fileName))
            return PhoneOfflineInstalledPoi(fileName, reusedExisting = false)
        } catch (error: Exception) {
            deletePhoneOfflinePoiFileWithJournal(temporary)
            throw error.asOsmPoiStageFailure(fileName, failureContext)
        }
    }

    private fun poiDirectory(): File = phoneMapPoiStorageDirectory(applicationContext)
}

/**
 * Cancellation and bundle failures pass through. Any other importer failure keeps its message for the failed popup
 * and becomes a network failure when a network error is anywhere in its causes (the importer wraps a failed
 * area's error in its own message), otherwise an unusable POI file.
 */
private fun Exception.asOsmPoiStageFailure(
    fileName: String,
    failureContext: PhoneOfflineBundlePoiFailureContext,
): Exception =
    when (this) {
        is CancellationException, is PhoneOfflineBundleDownloadException -> this
        else -> {
            failureContext.set(fileName, message.orEmpty())
            val reason =
                if (generateSequence<Throwable>(this) { it.cause }.any { it is IOException }) {
                    PhoneOfflineBundleFailure.NETWORK
                } else {
                    PhoneOfflineBundleFailure.INVALID_POI
                }
            PhoneOfflineBundleDownloadException(reason).apply { initCause(this@asOsmPoiStageFailure) }
        }
    }

/**
 * Moves a complete POI file over the installed one in a single rename in the same folder, so a reader sees either
 * the old file or the new one. A stale SQLite journal beside the target is removed first: it belongs to the old
 * file and must not be applied to the new one. If the rename fails, the temporary file is removed and the
 * installed file stays as it was.
 */
internal fun replacePhoneOfflinePoiFile(
    temporary: File,
    target: File,
) {
    File(target.path + SQLITE_JOURNAL_SUFFIX).delete()
    if (!temporary.renameTo(target)) {
        deletePhoneOfflinePoiFileWithJournal(temporary)
        throw IOException("Could not install ${target.name}")
    }
    SQLITE_SIDE_FILE_SUFFIXES.forEach { suffix -> File(temporary.path + suffix).delete() }
}

internal fun deletePhoneOfflinePoiFileWithJournal(file: File) {
    file.delete()
    SQLITE_SIDE_FILE_SUFFIXES.forEach { suffix -> File(file.path + suffix).delete() }
}

private const val SQLITE_JOURNAL_SUFFIX = "-journal"
private val SQLITE_SIDE_FILE_SUFFIXES = listOf(SQLITE_JOURNAL_SUFFIX, "-wal", "-shm")
private const val PERCENT_COMPLETE = 100
