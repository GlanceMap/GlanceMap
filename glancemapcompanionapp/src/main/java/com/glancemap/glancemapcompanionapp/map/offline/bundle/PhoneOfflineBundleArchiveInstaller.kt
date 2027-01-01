package com.glancemap.glancemapcompanionapp.map.offline.bundle

import android.content.Context
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMapBundleInstallResult
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMapError
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMapStore
import com.glancemap.glancemapcompanionapp.map.poi.isPhoneMapPoiFileValid
import com.glancemap.glancemapcompanionapp.map.poi.phoneMapPoiStorageDirectory
import com.glancemap.glancemapcompanionapp.map.storage.PhoneOfflineStorage
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipException
import java.util.zip.ZipInputStream

private const val MAP_EXTENSION = ".map"
private const val POI_EXTENSION = ".poi"

internal data class PhoneOfflineInstalledMap(
    val fileName: String,
    val reusedExisting: Boolean,
)

internal data class PhoneOfflineInstalledPoi(
    val fileName: String,
    val reusedExisting: Boolean,
)

/**
 * Downloads OAM map and POI archives into the bundle download directory, reuses a complete saved
 * archive, and streams the single expected entry into its final store.
 */
internal class PhoneOfflineBundleArchiveInstaller(
    context: Context,
    private val mapStore: PhoneOfflineMapStore,
    private val storage: PhoneOfflineStorage,
    private val http: PhoneOfflineBundleHttpClient,
) {
    private val applicationContext = context.applicationContext
    private val downloadDirectory: File by lazy { storage.bundleDownloadDirectory() }

    @Suppress(
        "ThrowsCount",
        "LongParameterList",
    ) // Streaming installation needs its source, archive validation, and progress callbacks together.
    suspend fun downloadAndInstallMap(
        url: String,
        areaId: String,
        replaceExisting: Boolean,
        expectedArchiveSize: Long?,
        onResponseMetadata: (PhoneOfflineRemoteFileMetadata) -> Unit,
        onProgress: (PhoneOfflineBundleProgress) -> Unit,
    ): PhoneOfflineInstalledMap {
        val archive =
            downloadArchive(
                url = url,
                fileName = "$areaId-map.zip",
                phase = PhoneOfflineBundlePhase.DOWNLOADING_MAP,
                resetPartial = replaceExisting,
                expectedArchiveSize = expectedArchiveSize,
                entryExtension = MAP_EXTENSION,
                reuseLabel = "Map",
                onResponseMetadata = onResponseMetadata,
                onProgress = onProgress,
            )
        var installed = false
        return try {
            extractExpectedEntry(
                archive = archive,
                extension = MAP_EXTENSION,
                phase = PhoneOfflineBundlePhase.INSTALLING_MAP,
                onProgress = onProgress,
            ) { fileName, input, entryProgress ->
                when (val result = mapStore.installBundleMap(fileName, input, replaceExisting, entryProgress)) {
                    is PhoneOfflineMapBundleInstallResult.Success ->
                        PhoneOfflineInstalledMap(result.map.displayName, result.reusedExisting)
                    is PhoneOfflineMapBundleInstallResult.Failure ->
                        throw PhoneOfflineBundleDownloadException(result.error.toMapFailure())
                }
            }.also { installed = true }
        } catch (error: PhoneOfflineBundleDownloadException) {
            if (error.reason == PhoneOfflineBundleFailure.ARCHIVE) archive.delete()
            throw error
        } catch (error: ZipException) {
            archive.delete()
            throw error
        } finally {
            if (installed) archive.delete()
        }
    }

    @Suppress(
        "LongParameterList",
    ) // Streaming installation needs its source, archive validation, and progress callbacks together.
    suspend fun downloadAndInstallPoi(
        url: String,
        areaId: String,
        replaceExisting: Boolean,
        expectedArchiveSize: Long?,
        onResponseMetadata: (PhoneOfflineRemoteFileMetadata) -> Unit,
        onProgress: (PhoneOfflineBundleProgress) -> Unit,
    ): PhoneOfflineInstalledPoi {
        val archive =
            downloadArchive(
                url = url,
                fileName = "$areaId-poi.zip",
                phase = PhoneOfflineBundlePhase.DOWNLOADING_POI,
                resetPartial = replaceExisting,
                expectedArchiveSize = expectedArchiveSize,
                entryExtension = POI_EXTENSION,
                reuseLabel = "POI",
                onResponseMetadata = onResponseMetadata,
                onProgress = onProgress,
            )
        var installed = false
        return try {
            extractExpectedEntry(
                archive = archive,
                extension = POI_EXTENSION,
                phase = PhoneOfflineBundlePhase.INSTALLING_POI,
                onProgress = onProgress,
            ) { fileName, input, entryProgress ->
                installPoi(fileName, input, entryProgress, replaceExisting)
            }.also { installed = true }
        } catch (error: PhoneOfflineBundleDownloadException) {
            if (error.reason == PhoneOfflineBundleFailure.ARCHIVE) archive.delete()
            throw error
        } catch (error: ZipException) {
            archive.delete()
            throw error
        } finally {
            if (installed) archive.delete()
        }
    }

    @Suppress("LongParameterList") // Archive reuse validates the same request that reports network progress.
    private suspend fun downloadArchive(
        url: String,
        fileName: String,
        phase: PhoneOfflineBundlePhase,
        resetPartial: Boolean,
        expectedArchiveSize: Long?,
        entryExtension: String,
        reuseLabel: String,
        onResponseMetadata: (PhoneOfflineRemoteFileMetadata) -> Unit,
        onProgress: (PhoneOfflineBundleProgress) -> Unit,
    ): File {
        val safeFileName = File(fileName).name
        val archive = File(downloadDirectory, safeFileName)
        val temporary = File(downloadDirectory, ".${archive.name}.part")
        migrateLegacyArchiveFile(File(applicationContext.cacheDir, safeFileName), archive)
        migrateLegacyArchiveFile(File(applicationContext.cacheDir, ".${archive.name}.part"), temporary)
        if (resetPartial) {
            archive.delete()
        }
        reusablePhoneBundleArchiveOrNull(
            directory = downloadDirectory,
            fileName = safeFileName,
            entryExtension = entryExtension,
            expectedSize = expectedArchiveSize,
        )?.let { reusableArchive ->
            onProgress(
                PhoneOfflineBundleProgress(
                    phase = phase,
                    detail =
                        applicationContext.getString(
                            R.string.offline_bundle_using_saved_value_archive,
                            reuseLabel,
                        ),
                ),
            )
            return reusableArchive
        }

        http.downloadToTemporary(
            url = url,
            temporary = temporary,
            phase = phase,
            // A forced refresh invalidates the completed archive, but a saved .part file is
            // still useful when the previous forced refresh was interrupted.
            resetPartial = false,
            onResponseMetadata = { connection, totalBytes ->
                onResponseMetadata(
                    connection.phoneOfflineRemoteMetadata(
                        url = url,
                        fileName = phoneOfflineRemoteFileName(url),
                        contentLengthOverride = totalBytes,
                    ),
                )
            },
            onProgress = onProgress,
        )
        if (!temporary.renameTo(archive)) {
            throw PhoneOfflineBundleDownloadException(PhoneOfflineBundleFailure.STORAGE)
        }
        return archive
    }

    private fun migrateLegacyArchiveFile(
        source: File,
        target: File,
    ) {
        if (!source.exists() || target.exists()) return
        runCatching {
            if (!source.renameTo(target)) {
                source.copyTo(target, overwrite = false)
                source.delete()
            }
        }
    }

    private suspend fun <T> extractExpectedEntry(
        archive: File,
        extension: String,
        phase: PhoneOfflineBundlePhase,
        onProgress: (PhoneOfflineBundleProgress) -> Unit,
        install: suspend (String, InputStream, (Long) -> Unit) -> T,
    ): T {
        ZipInputStream(BufferedInputStream(FileInputStream(archive))).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                currentCoroutineContext().ensureActive()
                val fileName = expectedPhoneBundleArchiveEntryName(entry.name, extension)
                if (!entry.isDirectory && fileName != null) {
                    return installArchiveEntry(zip, entry, fileName, phase, onProgress, install)
                }
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }
        throw PhoneOfflineBundleDownloadException(PhoneOfflineBundleFailure.ARCHIVE)
    }

    @Suppress("LongParameterList") // Streaming extraction needs the archive entry, installer, and progress context.
    private suspend fun <T> installArchiveEntry(
        zip: ZipInputStream,
        entry: ZipEntry,
        fileName: String,
        phase: PhoneOfflineBundlePhase,
        onProgress: (PhoneOfflineBundleProgress) -> Unit,
        install: suspend (String, InputStream, (Long) -> Unit) -> T,
    ): T {
        val totalBytes = entry.size.takeIf { it > 0L }
        onProgress(PhoneOfflineBundleProgress(phase = phase, totalBytes = totalBytes))
        return try {
            install(fileName, zip) { bytes ->
                onProgress(
                    PhoneOfflineBundleProgress(
                        phase = phase,
                        bytesDownloaded = bytes,
                        totalBytes = totalBytes,
                    ),
                )
            }
        } finally {
            zip.closeEntry()
        }
    }

    private suspend fun installPoi(
        fileName: String,
        input: InputStream,
        onBytesCopied: (Long) -> Unit,
        replaceExisting: Boolean,
    ): PhoneOfflineInstalledPoi {
        val directory = phoneMapPoiStorageDirectory(applicationContext)
        if (!directory.exists() && !directory.mkdirs()) {
            downloadFailure(PhoneOfflineBundleFailure.STORAGE)
        }
        val destination = File(directory, File(fileName).name)
        val temporary = File(directory, ".${destination.name}.bundle.part")
        var completed = false
        return try {
            temporary.outputStream().use { output ->
                input.copyWithProgress(output, totalBytes = null, onBytesCopied)
            }
            if (!isPhoneMapPoiFileValid(temporary)) {
                downloadFailure(PhoneOfflineBundleFailure.INVALID_POI)
            }
            when {
                isPhoneMapPoiFileValid(destination) && !replaceExisting ->
                    PhoneOfflineInstalledPoi(destination.name, reusedExisting = true)
                destination.exists() && !destination.delete() ->
                    downloadFailure(PhoneOfflineBundleFailure.STORAGE)
                !temporary.renameTo(destination) ->
                    downloadFailure(PhoneOfflineBundleFailure.STORAGE)
                else -> PhoneOfflineInstalledPoi(destination.name, reusedExisting = false)
            }.also { completed = true }
        } finally {
            if (completed && temporary.exists()) temporary.delete()
        }
    }
}

internal fun expectedPhoneBundleArchiveEntryName(
    entryName: String,
    expectedExtension: String,
): String? {
    val normalized = entryName.replace('\\', '/')
    if (normalized.startsWith('/') || normalized.split('/').any { it == ".." }) return null
    val fileName = normalized.substringAfterLast('/')
    return fileName.takeIf {
        it.isNotBlank() &&
            it.endsWith(expectedExtension, ignoreCase = true) &&
            File(it).name == it
    }
}

internal fun PhoneOfflineMapError.toMapFailure(): PhoneOfflineBundleFailure =
    when (this) {
        PhoneOfflineMapError.INVALID,
        PhoneOfflineMapError.FILE_NOT_MAP,
        -> PhoneOfflineBundleFailure.INVALID_MAP
        PhoneOfflineMapError.COPY_FAILED,
        PhoneOfflineMapError.FILE_NOT_READABLE,
        -> PhoneOfflineBundleFailure.STORAGE
        else -> PhoneOfflineBundleFailure.INVALID_MAP
    }
