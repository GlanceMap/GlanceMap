package com.glancemap.glancemapcompanionapp.map.offline.bundle

import com.glancemap.glancemapcompanionapp.diagnostics.PhoneDownloadDiagnostics
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.io.File
import java.util.concurrent.atomic.AtomicInteger

internal enum class PhoneMapDataFileKind { ELEVATION, ROUTING }

/** One elevation tile or routing file of a map, as "Check for updates" sees it. */
internal data class PhoneMapDataUpdateFile(
    val kind: PhoneMapDataFileKind,
    /** The tile id or routing file name the download forces use. */
    val id: String,
    val request: PhoneOfflineRemoteFileRequest,
    val local: File,
)

internal enum class PhoneMapDataFileStatus {
    /** The phone has the server's current copy, or the server no longer offers the file. */
    CURRENT,

    /** The server's copy differs from the phone's. */
    CHANGED,

    /** The phone keeps no record of the download and size and date cannot tell. */
    UNKNOWN,

    /** The server did not have the file before and has it now. */
    NOW_AVAILABLE,

    /** The server still does not have the file. */
    STILL_UNAVAILABLE,

    /** The server could not be asked: no connection or a server error. */
    FAILED,
}

internal enum class PhoneMapDataUpdateOutcome { UP_TO_DATE, UPDATES, UNKNOWN, COULD_NOT_CHECK }

internal data class PhoneMapDataUpdateResult(
    val statuses: Map<PhoneMapDataUpdateFile, PhoneMapDataFileStatus>,
) {
    val outcome: PhoneMapDataUpdateOutcome
        get() =
            when {
                count(PhoneMapDataFileStatus.FAILED) > 0 -> PhoneMapDataUpdateOutcome.COULD_NOT_CHECK
                count(PhoneMapDataFileStatus.CHANGED) + count(PhoneMapDataFileStatus.NOW_AVAILABLE) > 0 ->
                    PhoneMapDataUpdateOutcome.UPDATES
                count(PhoneMapDataFileStatus.UNKNOWN) > 0 -> PhoneMapDataUpdateOutcome.UNKNOWN
                else -> PhoneMapDataUpdateOutcome.UP_TO_DATE
            }

    fun count(status: PhoneMapDataFileStatus): Int = statuses.values.count { it == status }

    fun ids(
        kind: PhoneMapDataFileKind,
        status: PhoneMapDataFileStatus,
    ): Set<String> =
        statuses
            .filter { (file, value) -> file.kind == kind && value == status }
            .keys
            .map { it.id }
            .toSet()
}

/**
 * Asks the servers about a map's routing files with HEAD requests, a few at a time, and
 * compares the answers with what the phone recorded when it downloaded them. Nothing is downloaded.
 */
internal class PhoneMapDataUpdateChecker(
    private val fetch: suspend (PhoneOfflineRemoteFileRequest) -> PhoneOfflineRemoteFileMetadata?,
    private val records: PhoneOfflineRemoteFileRecords,
    private val parallelism: Int = DEFAULT_PARALLELISM,
) {
    suspend fun check(
        files: List<PhoneMapDataUpdateFile>,
        onProgress: (checked: Int, total: Int) -> Unit,
    ): PhoneMapDataUpdateResult {
        val startedAt = System.nanoTime()
        val permits = Semaphore(parallelism.coerceAtLeast(1))
        val done = AtomicInteger()
        val statuses =
            coroutineScope {
                files
                    .map { file ->
                        async {
                            val status =
                                if (file.kind == PhoneMapDataFileKind.ELEVATION) {
                                    phoneMapDataElevationStatus(file.local)
                                } else {
                                    val current = permits.withPermit { fetch(file.request) }
                                    currentCoroutineContext().ensureActive()
                                    status(file, current)
                                }
                            onProgress(done.incrementAndGet(), files.size)
                            file to status
                        }
                    }.awaitAll()
                    .toMap()
            }
        val result = PhoneMapDataUpdateResult(statuses)
        PhoneDownloadDiagnostics.log(
            "Bundle",
            "event=map_data_update_check files=${files.size} outcome=${result.outcome} " +
                PhoneMapDataFileStatus.entries.joinToString(" ") { "${it.name.lowercase()}=${result.count(it)}" } +
                " duration_ms=${(System.nanoTime() - startedAt) / NANOS_PER_MILLI}",
        )
        return result
    }

    private fun status(
        file: PhoneMapDataUpdateFile,
        current: PhoneOfflineRemoteFileMetadata?,
    ): PhoneMapDataFileStatus {
        val recorded = if (file.local.isFile) records.find(file.request, file.local) else null
        val status = phoneMapDataFileStatus(file.local, recorded, current)
        // A file found current by size and date keeps the server's answer, so later checks can use its ETag.
        if (status == PhoneMapDataFileStatus.CURRENT && recorded == null && current != null) {
            records.record(file.local, current)
        }
        return status
    }

    private companion object {
        const val DEFAULT_PARALLELISM = 4
        const val NANOS_PER_MILLI = 1_000_000L
    }
}

/**
 * Elevation files are built on the phone from Mapterhorn, so no server copy can be compared: a file built by the
 * current converter is current, and one from the former dem3 or Skadi downloads (no source marker) is offered for
 * rebuilding. A tile the source had no data for stays unavailable until the user retries it.
 */
internal fun phoneMapDataElevationStatus(local: File): PhoneMapDataFileStatus =
    when {
        !local.isFile -> PhoneMapDataFileStatus.STILL_UNAVAILABLE
        isCurrentPhoneMapterhornDem(local) -> PhoneMapDataFileStatus.CURRENT
        else -> PhoneMapDataFileStatus.CHANGED
    }

internal fun phoneMapDataFileStatus(
    local: File,
    recorded: PhoneOfflineRemoteFileMetadata?,
    current: PhoneOfflineRemoteFileMetadata?,
): PhoneMapDataFileStatus =
    when {
        current == null -> PhoneMapDataFileStatus.FAILED
        !local.isFile ->
            if (current.httpStatusCode != null && isPhoneOfflineRemoteUnavailableStatus(current.httpStatusCode)) {
                PhoneMapDataFileStatus.STILL_UNAVAILABLE
            } else {
                PhoneMapDataFileStatus.NOW_AVAILABLE
            }
        // The server no longer offers a file the phone has: there is nothing newer to download.
        current.httpStatusCode != null -> PhoneMapDataFileStatus.CURRENT
        recorded != null ->
            when (recorded.compareWith(current)) {
                PhoneOfflineRemoteMetadataComparison.SAME -> PhoneMapDataFileStatus.CURRENT
                PhoneOfflineRemoteMetadataComparison.CHANGED -> PhoneMapDataFileStatus.CHANGED
                PhoneOfflineRemoteMetadataComparison.UNKNOWN -> PhoneMapDataFileStatus.UNKNOWN
            }
        else -> phoneMapDataUnrecordedFileStatus(local.length(), local.lastModified(), current)
    }

/**
 * A file downloaded before the phone kept records, or imported. The phone stores the server's file as it came,
 * so a different length means a different file. The same length counts as current only when the server's copy is
 * older than the phone's file, which was written when it was downloaded; anything else stays unknown.
 */
internal fun phoneMapDataUnrecordedFileStatus(
    localSizeBytes: Long,
    localModifiedMillis: Long,
    current: PhoneOfflineRemoteFileMetadata,
): PhoneMapDataFileStatus {
    val serverLength = current.contentLengthBytes
    val serverModified = current.lastModifiedMillis
    return when {
        serverLength == null -> PhoneMapDataFileStatus.UNKNOWN
        serverLength != localSizeBytes -> PhoneMapDataFileStatus.CHANGED
        serverModified != null && serverModified <= localModifiedMillis -> PhoneMapDataFileStatus.CURRENT
        else -> PhoneMapDataFileStatus.UNKNOWN
    }
}
