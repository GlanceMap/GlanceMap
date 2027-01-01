package com.glancemap.glancemapcompanionapp.map.offline.bundle

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.glancemap.glancemapcompanionapp.diagnostics.PhoneDownloadDiagnostics
import com.glancemap.glancemapcompanionapp.map.storage.installPhoneDemFile
import com.glancemap.trailcore.dem.HgtConversionStats
import com.glancemap.trailcore.dem.MAPTERHORN_TILE_SIZE
import com.glancemap.trailcore.dem.MapterhornHgtPlan
import com.glancemap.trailcore.dem.MapterhornHgtStaging
import com.glancemap.trailcore.dem.MapterhornTileId
import com.glancemap.trailcore.dem.isCurrentMapterhornHgt
import com.glancemap.trailcore.dem.terrariumHeights
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection

private const val PERCENT = 100
private const val NANOS_PER_MILLI = 1_000_000L

/**
 * Builds one elevation file from Mapterhorn: downloads the tiles covering the 1° tile into a staging folder beside
 * [target] (a finished tile is never fetched again, a partial one resumes, and those that the area before it left in
 * [PhoneOfflineDemBuild.shared] are taken over), then resamples them into [temporary] in
 * the same format and under the same name the old dem3 and Skadi files had.
 *
 * Fine stores the downloaded zoom-12 tiles themselves (see [installFineDem]).
 *
 * Throws [PhoneOfflineHttpException] 404 when the area has no data: every Mapterhorn tile missing, or sea only. The
 * download then records the tile as unavailable, as it did when the old servers answered 404.
 */
internal suspend fun PhoneOfflineBundleHttpClient.buildMapterhornDem(
    request: PhoneOfflineDemBuild,
    onProgress: (PhoneOfflineBundleProgress) -> Unit,
) {
    val startedAt = System.nanoTime()
    val plan =
        MapterhornHgtPlan.of(request.tileId, request.source.resolution, request.source.mapterhornZoom)
            ?: throw PhoneOfflineHttpException(HttpURLConnection.HTTP_NOT_FOUND, request.tileId)
    val staging = MapterhornHgtStaging(request.target, plan, request.shared)
    withContext(Dispatchers.IO) { staging.prepare() }
    val pending = staging.pending()
    var done = plan.tiles.size - pending.size
    pending.forEach { id ->
        currentCoroutineContext().ensureActive()
        downloadStagedTile(staging, id)
        done += 1
        onProgress(
            PhoneOfflineBundleProgress(
                phase = PhoneOfflineBundlePhase.DOWNLOADING_DEM,
                percent = done * PERCENT / plan.tiles.size,
            ),
        )
    }
    val stats =
        when {
            staging.allNotFound() -> null
            request.source.writesStandardToo -> withContext(Dispatchers.IO) { installFineDem(request, staging) }
            else -> withContext(Dispatchers.IO) { convertStandardOrDetailed(request, staging) }
        }
    staging.clear()
    PhoneDownloadDiagnostics.log(
        "Bundle",
        "event=dem_build tile=${request.tileId} source=${request.source.id} zoom=${plan.zoom} " +
            "requests=${pending.size} tiles=${plan.tiles.size} land=${stats?.landSamples ?: 0} " +
            "void=${stats?.voidSamples ?: 0} duration_ms=${(System.nanoTime() - startedAt) / NANOS_PER_MILLI}",
    )
    if (stats?.hasLand != true) {
        request.temporary.delete()
        throw PhoneOfflineHttpException(HttpURLConnection.HTTP_NOT_FOUND, request.tileId)
    }
}

/** Downloads one Mapterhorn tile into [staging], resuming a partial one; a 404 is remembered as no data. */
private suspend fun PhoneOfflineBundleHttpClient.downloadStagedTile(
    staging: MapterhornHgtStaging,
    id: MapterhornTileId,
) {
    try {
        downloadToTemporary(
            url = id.url(),
            temporary = staging.partFile(id),
            phase = PhoneOfflineBundlePhase.DOWNLOADING_DEM,
            resetPartial = false,
            onProgress = {},
        )
        staging.complete(id)
    } catch (error: PhoneOfflineHttpException) {
        if (!isPhoneOfflineRemoteUnavailable(error)) throw error
        staging.markNotFound(id)
    }
}

private fun convertStandardOrDetailed(
    request: PhoneOfflineDemBuild,
    staging: MapterhornHgtStaging,
): HgtConversionStats = staging.convert(request.temporary) { file -> decodeMapterhornHeights(file) }

/**
 * Fine: checks the tiles for land by converting them into the Standard HGT grid, keeps that file as
 * [PhoneOfflineDemBuild.standardTarget] when it is missing or from an earlier source, then stores the tiles
 * themselves in [PhoneOfflineDemBuild.temporary].
 */
private fun installFineDem(
    request: PhoneOfflineDemBuild,
    staging: MapterhornHgtStaging,
): HgtConversionStats? {
    val standardTarget = request.standardTarget
    val standardName = standardTarget?.name ?: PhoneOfflineDemSource.STANDARD.remoteFileName(request.tileId)
    val standard = File(staging.directory, "standard.part")
    val stats = staging.convert(standard, standardName) { file -> decodeMapterhornHeights(file) }
    if (!stats.hasLand) {
        standard.delete()
        return stats
    }
    val replaceable = standardTarget?.takeUnless { it.isFile && isCurrentPhoneMapterhornDem(it) }
    if (replaceable != null && isUsablePhoneDemFile(standard, standardName)) {
        replaceable.parentFile?.mkdirs()
        installPhoneDemFile(standard, replaceable)
    } else {
        standard.delete()
    }
    val tiles =
        staging.plan.tiles
            .filter { staging.tileFile(it).isFile }
            .map { it to staging.tileFile(it) }
    writePhoneFineDemMbtiles(request.temporary, staging.plan.tile, staging.plan.zoom, tiles)
    return stats
}

/** True for a file built from Mapterhorn by the current version; Fine files are only ever built that way. */
internal fun isCurrentPhoneMapterhornDem(file: File): Boolean {
    val fine = file.name.endsWith(".mbtiles", ignoreCase = true)
    return fine || isCurrentMapterhornHgt(file)
}

/** Heights of a downloaded Mapterhorn WebP tile, or null when it is not a readable 512 × 512 image. */
internal fun decodeMapterhornHeights(file: File): FloatArray? {
    val bitmap = BitmapFactory.decodeFile(file.absolutePath, mapterhornDecodeOptions())
    return mapterhornHeightsOf(bitmap)
}

/** The same for a tile read from a Fine elevation file. */
internal fun decodeMapterhornHeights(bytes: ByteArray): FloatArray? {
    val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, mapterhornDecodeOptions())
    return mapterhornHeightsOf(bitmap)
}

private fun mapterhornDecodeOptions() =
    BitmapFactory.Options().apply {
        inScaled = false
        inPreferredConfig = Bitmap.Config.ARGB_8888
    }

private fun mapterhornHeightsOf(bitmap: Bitmap?): FloatArray? =
    try {
        bitmap?.takeIf { it.width == MAPTERHORN_TILE_SIZE && it.height == MAPTERHORN_TILE_SIZE }?.let {
            val pixels = IntArray(MAPTERHORN_TILE_SIZE * MAPTERHORN_TILE_SIZE)
            it.getPixels(pixels, 0, MAPTERHORN_TILE_SIZE, 0, 0, MAPTERHORN_TILE_SIZE, MAPTERHORN_TILE_SIZE)
            terrariumHeights(pixels)
        }
    } finally {
        bitmap?.recycle()
    }

/** Removes the staged Mapterhorn tiles of an elevation file that is given up. */
internal fun discardPhoneMapterhornStaging(target: File) {
    MapterhornHgtStaging.stagingDirectoryFor(target).deleteRecursively()
}
