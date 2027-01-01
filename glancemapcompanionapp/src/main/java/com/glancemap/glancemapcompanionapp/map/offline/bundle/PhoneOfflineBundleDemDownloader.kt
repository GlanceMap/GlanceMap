package com.glancemap.glancemapcompanionapp.map.offline.bundle

import com.glancemap.glancemapcompanionapp.diagnostics.PhoneDownloadDiagnostics
import com.glancemap.glancemapcompanionapp.library.OFFLINE_DATA_CHECK_PARALLELISM
import com.glancemap.glancemapcompanionapp.library.PhoneOfflineDataCheckCache
import com.glancemap.glancemapcompanionapp.map.storage.installPhoneDemFile
import com.glancemap.trailcore.dem.MapterhornSharedTiles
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

/**
 * One elevation file to build: [temporary] receives it before it is checked and moved to [target]. A Fine build
 * also writes [standardTarget] from the same tiles when that file is missing or from an earlier source, so Mapsforge
 * hill shading and the watch, which read HGT only, have data.
 */
internal data class PhoneOfflineDemBuild(
    val tileId: String,
    val source: PhoneOfflineDemSource,
    val target: File,
    val temporary: File,
    val standardTarget: File? = null,
    /** Keeps the Mapterhorn tiles that the run's next areas need too. */
    val shared: MapterhornSharedTiles? = null,
)

/**
 * Builds one tile into its temporary file, resuming what an earlier attempt already downloaded. Throws
 * [PhoneOfflineHttpException] 404 when the source has no data for the tile.
 */
internal fun interface PhoneOfflineDemTransfer {
    suspend fun build(
        request: PhoneOfflineDemBuild,
        onProgress: (PhoneOfflineBundleProgress) -> Unit,
    )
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
        // The last build leaves none; this removes what an interrupted run left when there was nothing more to build.
        sharedTiles(elevationDirectory(), run.source).clear()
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
        // Shown for as long as this tile takes: its file and its place among the tiles still to download.
        val detail = "${target.name} (${run.nextFetchNumber()}/${run.fetchCount})"
        onProgress(PhoneOfflineBundleProgress(phase = PhoneOfflineBundlePhase.DOWNLOADING_DEM, detail = detail))
        return try {
            downloadFileToTarget(run, tileId, target) { progress -> onProgress(progress.copy(detail = detail)) }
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
        discardPhoneMapterhornStaging(target)
    }

    private suspend fun downloadFileToTarget(
        run: PhoneOfflineDemRun,
        tileId: String,
        target: File,
        onProgress: (PhoneOfflineBundleProgress) -> Unit,
    ) {
        target.parentFile?.mkdirs()
        // Downloaded Mapterhorn tiles are kept and resumed, even when the completed file is being replaced.
        val temporary = File(target.parentFile, ".${target.name}.part")
        val standardTarget = tileFile(PhoneOfflineDemSource.STANDARD, tileId).takeIf { run.source.writesStandardToo }
        val shared = sharedTiles(elevationDirectory(), run.source, run.nextBuilds(tileId))
        // A forced download fetches its tiles anew instead of taking those kept from other areas.
        if (run.isForced(tileId)) shared.clear()
        transfer.build(PhoneOfflineDemBuild(tileId, run.source, target, temporary, standardTarget, shared), onProgress)
        if (!isUsable(temporary, target.name)) {
            temporary.delete()
            downloadFailure(PhoneOfflineBundleFailure.STORAGE)
        }
        installPhoneDemFile(temporary, target)
        checks.recordUsable(target)
    }

    private fun isUsableTile(file: File): Boolean = file.isFile && checks.isUsable(file) { isUsable(it, it.name) }

    private fun tileFile(
        source: PhoneOfflineDemSource,
        tileId: String,
    ): File = phoneOfflineDemFile(elevationDirectory(), source, tileId)
}

private fun sharedTiles(
    elevationRoot: File,
    source: PhoneOfflineDemSource,
    nextAreas: List<String> = emptyList(),
) = MapterhornSharedTiles(File(elevationRoot, source.id), SHARED_TILES, nextAreas)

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

    fun isForced(tileId: String): Boolean = tileId in forced

    /** The areas after [tileId] that this run builds from tiles it may share. */
    fun nextBuilds(tileId: String): List<String> {
        val later = tileIds.drop(tileIds.indexOf(tileId) + 1)
        return later.filterNot { reuses(it) || skips(it) || isForced(it) }
    }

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

private const val SHARED_TILES = "bundle"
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
    PhoneOfflineDemTransfer { request, onProgress ->
        buildMapterhornDem(request, onProgress)
    }
