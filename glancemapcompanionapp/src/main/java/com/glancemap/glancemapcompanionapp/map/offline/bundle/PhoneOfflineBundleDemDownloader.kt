package com.glancemap.glancemapcompanionapp.map.offline.bundle

import com.glancemap.glancemapcompanionapp.diagnostics.PhoneDownloadDiagnostics
import com.glancemap.glancemapcompanionapp.library.OFFLINE_DATA_CHECK_PARALLELISM
import com.glancemap.glancemapcompanionapp.library.PhoneOfflineDataCheckCache
import com.glancemap.glancemapcompanionapp.map.storage.installPhoneDemFile
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.File
import java.net.HttpURLConnection
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger

/** The elevation tiles of one run and what the run already knows about them. */
internal data class PhoneOfflineDemRequest(
    val tileIds: List<String>,
    val source: PhoneOfflineDemSource,
    /** Tiles this run already found usable; they are not looked at again. */
    val available: Collection<String>,
    val forceTileIds: Set<String> = emptySet(),
    val skipUnavailable: Set<String> = emptySet(),
)

internal data class PhoneOfflineDemDownloadResult(
    val unavailableTileIds: List<String>,
    val reused: Int = 0,
    val downloaded: Int = 0,
    val knownUnavailable: Int = 0,
    val newlyUnavailable: Int = 0,
)

/** Fetches one tile into a temporary file, resuming a partial one, and returns what the server said about it. */
internal fun interface PhoneOfflineDemTransfer {
    suspend fun download(
        url: String,
        temporary: File,
        onProgress: (PhoneOfflineBundleProgress) -> Unit,
    ): PhoneOfflineRemoteFileMetadata?
}

private enum class PhoneOfflineDemTileOutcome { REUSED, DOWNLOADED, KNOWN_UNAVAILABLE, NEWLY_UNAVAILABLE }

/**
 * Downloads and installs the DEM tiles covering a bundle, recording tiles the source does not serve.
 *
 * Each tile is checked once per run: [checkTiles] decompresses only files the shared check cache does not know
 * (same path, size and modification time), and the download step works from that result instead of checking
 * every tile again. A downloaded tile is fully checked before it replaces anything.
 */
internal class PhoneOfflineBundleDemDownloader(
    private val elevationDirectory: () -> File,
    private val transfer: PhoneOfflineDemTransfer,
    private val checks: PhoneOfflineDataCheckCache,
    private val unavailableTiles: PhoneOfflineUnavailableTiles,
    private val records: PhoneOfflineRemoteFileRecords? = null,
    private val isUsable: (File, String) -> Boolean = ::isUsablePhoneDemFile,
) {
    /** Tiles of [source] known to be missing on its server. */
    fun knownUnavailable(source: PhoneOfflineDemSource): Set<String> = unavailableTiles.dem(source)

    /** The usable tiles, read from the check cache; only a new or changed file is decompressed. */
    fun availableDemFiles(
        expected: List<String>,
        source: PhoneOfflineDemSource,
    ): List<String> = expected.filter { tileId -> isUsableTile(tileFile(source, tileId)) }

    /** The run's first look at its tiles, reported as checking rather than downloading. */
    suspend fun checkTiles(
        expected: List<String>,
        source: PhoneOfflineDemSource,
        onProgress: (PhoneOfflineBundleProgress) -> Unit,
    ): List<String> {
        val startedAt = System.nanoTime()
        val present = expected.map { tileFile(source, it) }.filter(File::isFile)
        val uncached = present.filterNot(checks::isKnown)
        val done = AtomicInteger()
        onProgress(phoneOfflineDemCheckingProgress(0, uncached.size))
        checks.checkUncached(uncached.map { it to Unit }, OFFLINE_DATA_CHECK_PARALLELISM) { file, _ ->
            val usable = isUsable(file, file.name)
            onProgress(phoneOfflineDemCheckingProgress(done.incrementAndGet(), uncached.size))
            usable
        }
        val available = availableDemFiles(expected, source)
        PhoneDownloadDiagnostics.log(
            "Bundle",
            "event=dem_check source=${source.id} tiles=${expected.size} present=${present.size} " +
                "usable=${available.size} checked=${done.get()} duration_ms=${elapsedMs(startedAt)}",
        )
        return available
    }

    suspend fun downloadDem(
        request: PhoneOfflineDemRequest,
        onProgress: (PhoneOfflineBundleProgress) -> Unit,
        onTileUnavailable: (tileId: String, statusCode: Int, available: List<String>) -> Unit,
    ): PhoneOfflineDemDownloadResult {
        val startedAt = System.nanoTime()
        val run = PhoneOfflineDemRun(request)
        val outcomes =
            run.tileIds.associateWith { tileId ->
                currentCoroutineContext().ensureActive()
                tileOutcome(run, tileId, onProgress)
                    .also { (outcome, status) ->
                        if (outcome.isUnavailable()) onTileUnavailable(tileId, status, run.available())
                    }.first
            }
        val unavailable = outcomes.filterValues { it.isUnavailable() }.keys.toList()
        unavailableTiles.updateDem(request.source, unavailable.filterNot(run::isAvailable), run.available())
        val result =
            PhoneOfflineDemDownloadResult(
                unavailableTileIds = unavailable,
                reused = outcomes.values.count { it == PhoneOfflineDemTileOutcome.REUSED },
                downloaded = outcomes.values.count { it == PhoneOfflineDemTileOutcome.DOWNLOADED },
                knownUnavailable = outcomes.values.count { it == PhoneOfflineDemTileOutcome.KNOWN_UNAVAILABLE },
                newlyUnavailable = outcomes.values.count { it == PhoneOfflineDemTileOutcome.NEWLY_UNAVAILABLE },
            )
        PhoneDownloadDiagnostics.log(
            "Bundle",
            "event=dem_complete source=${request.source.id} tiles=${run.tileIds.size} reused=${result.reused} " +
                "downloaded=${result.downloaded} known_unavailable=${result.knownUnavailable} " +
                "new_unavailable=${result.newlyUnavailable} duration_ms=${elapsedMs(startedAt)}",
        )
        return result
    }

    private suspend fun tileOutcome(
        run: PhoneOfflineDemRun,
        tileId: String,
        onProgress: (PhoneOfflineBundleProgress) -> Unit,
    ): Pair<PhoneOfflineDemTileOutcome, Int> {
        val target = tileFile(run.source, tileId)
        return when {
            run.reuses(tileId) -> PhoneOfflineDemTileOutcome.REUSED to 0
            run.skips(tileId) -> {
                discardUnavailable(target, keepTarget = false)
                PhoneOfflineDemTileOutcome.KNOWN_UNAVAILABLE to HttpURLConnection.HTTP_NOT_FOUND
            }
            else -> fetch(run, tileId, target, onProgress)
        }
    }

    private suspend fun fetch(
        run: PhoneOfflineDemRun,
        tileId: String,
        target: File,
        onProgress: (PhoneOfflineBundleProgress) -> Unit,
    ): Pair<PhoneOfflineDemTileOutcome, Int> {
        onProgress(
            PhoneOfflineBundleProgress(
                phase = PhoneOfflineBundlePhase.DOWNLOADING_DEM,
                detail = "$tileId (${run.nextFetchNumber()}/${run.fetchCount})",
            ),
        )
        return try {
            downloadFileToTarget(run.source.remoteUrl(tileId), target, onProgress)
            run.markAvailable(tileId)
            PhoneOfflineDemTileOutcome.DOWNLOADED to HttpURLConnection.HTTP_OK
        } catch (error: PhoneOfflineHttpException) {
            if (!isPhoneOfflineRemoteUnavailable(error)) throw error
            // A usable tile that was being replaced stays; anything else at the target is removed.
            discardUnavailable(target, keepTarget = run.isAvailable(tileId))
            PhoneOfflineDemTileOutcome.NEWLY_UNAVAILABLE to error.statusCode
        }
    }

    private fun discardUnavailable(
        target: File,
        keepTarget: Boolean,
    ) {
        if (!keepTarget && target.exists() && !target.delete()) downloadFailure(PhoneOfflineBundleFailure.STORAGE)
        val partial = File(target.parentFile, "." + target.name + ".part")
        if (partial.exists() && !partial.delete()) downloadFailure(PhoneOfflineBundleFailure.STORAGE)
    }

    private suspend fun downloadFileToTarget(
        url: String,
        target: File,
        onProgress: (PhoneOfflineBundleProgress) -> Unit,
    ) {
        target.parentFile?.mkdirs()
        // A partial tile is kept and resumed, even when the completed tile is being replaced.
        val temporary = File(target.parentFile, ".${target.name}.part")
        val metadata = transfer.download(url, temporary) { progress -> onProgress(progress.copy(detail = target.name)) }
        if (!isUsable(temporary, target.name)) {
            temporary.delete()
            downloadFailure(PhoneOfflineBundleFailure.STORAGE)
        }
        installPhoneDemFile(temporary, target)
        checks.recordUsable(target)
        // "Check for updates" compares the server's copy with this record.
        metadata?.let { records?.record(target, it) }
    }

    private fun isUsableTile(file: File): Boolean = file.isFile && checks.isUsable(file) { isUsable(it, it.name) }

    private fun tileFile(
        source: PhoneOfflineDemSource,
        tileId: String,
    ): File = phoneOfflineDemFile(elevationDirectory(), source, tileId)
}

/** What one download run decided about each tile, from what the run already checked. */
private class PhoneOfflineDemRun(
    request: PhoneOfflineDemRequest,
) {
    val source = request.source
    val tileIds = request.tileIds.map { it.uppercase(Locale.ROOT) }
    private val forced = request.forceTileIds.map { it.uppercase(Locale.ROOT) }.toSet()
    private val skipped = request.skipUnavailable.map { it.uppercase(Locale.ROOT) }.toSet()
    private val usable = request.available.map { it.uppercase(Locale.ROOT) }.toMutableSet()
    val fetchCount = tileIds.count { !reuses(it) && !skips(it) }
    private var fetched = 0

    fun reuses(tileId: String): Boolean = tileId !in forced && tileId in usable

    fun skips(tileId: String): Boolean = tileId !in forced && tileId !in usable && tileId in skipped

    fun isAvailable(tileId: String): Boolean = tileId in usable

    fun markAvailable(tileId: String) {
        usable += tileId
    }

    fun nextFetchNumber(): Int = ++fetched

    fun available(): List<String> = tileIds.filter(usable::contains)
}

private fun PhoneOfflineDemTileOutcome.isUnavailable(): Boolean =
    when (this) {
        PhoneOfflineDemTileOutcome.KNOWN_UNAVAILABLE, PhoneOfflineDemTileOutcome.NEWLY_UNAVAILABLE -> true
        PhoneOfflineDemTileOutcome.REUSED, PhoneOfflineDemTileOutcome.DOWNLOADED -> false
    }

private const val PERCENT = 100
private const val NANOS_PER_MILLI = 1_000_000L

private fun elapsedMs(startedAt: Long): Long = (System.nanoTime() - startedAt) / NANOS_PER_MILLI

internal fun phoneOfflineDemCheckingProgress(
    checked: Int,
    total: Int,
): PhoneOfflineBundleProgress =
    PhoneOfflineBundleProgress(
        phase = PhoneOfflineBundlePhase.DOWNLOADING_DEM,
        percent = if (total > 0) checked * PERCENT / total else PERCENT,
        checking = true,
    )

internal fun PhoneOfflineBundleHttpClient.demTransfer(): PhoneOfflineDemTransfer =
    PhoneOfflineDemTransfer { url, temporary, onProgress ->
        var metadata: PhoneOfflineRemoteFileMetadata? = null
        downloadToTemporary(
            url = url,
            temporary = temporary,
            phase = PhoneOfflineBundlePhase.DOWNLOADING_DEM,
            resetPartial = false,
            onProgress = onProgress,
            onResponseMetadata = { connection, totalBytes ->
                metadata = connection.phoneOfflineRemoteMetadata(url, phoneOfflineRemoteFileName(url), totalBytes)
            },
        )
        metadata
    }
