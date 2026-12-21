package com.glancemap.glancemapwearos.presentation.features.maps.theme

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.glancemap.glancemapwearos.core.maps.DemSource
import com.glancemap.glancemapwearos.core.service.diagnostics.DemDownloadDiagnostics
import com.glancemap.trailcore.dem.MAPTERHORN_TILE_SIZE
import com.glancemap.trailcore.dem.MapterhornHgtPlan
import com.glancemap.trailcore.dem.MapterhornHgtStaging
import com.glancemap.trailcore.dem.terrariumHeights
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** One elevation file to build on the watch, under the name and folder the old downloads used. */
internal data class MapterhornDemBuildRequest(
    val tileId: String,
    val source: DemSource,
    val target: File,
    val demRoot: File,
    val userAgent: String,
    /** Turns a downloaded WebP tile into 512 × 512 heights; replaced in tests. */
    val decode: (File) -> FloatArray? = ::decodeWatchMapterhornHeights,
)

/**
 * Builds one elevation file from Mapterhorn on the watch: each covering tile (about 12 for Standard, 60 for Detailed)
 * is downloaded into a staging folder beside the target, resuming a partial one, and kept, so a retry continues
 * where it stopped. The tiles are then resampled into the HGT file row by row, holding one row of tiles in memory.
 *
 * When the area has no data (every tile 404, or sea only), the old `.hgt.missing` marker is written and a
 * [FileNotFoundException] thrown, exactly as when the old servers answered 404. [onProgress] reports finished tiles.
 */
internal fun buildMapterhornDemFile(
    request: MapterhornDemBuildRequest,
    onConnectionOpened: (HttpURLConnection) -> Unit = {},
    onProgress: (tilesDone: Long, tilesTotal: Long?) -> Unit = { _, _ -> },
    openConnection: (URL) -> HttpURLConnection = { it.openConnection() as HttpURLConnection },
    ensureActive: () -> Unit = {},
) {
    val startedAt = System.currentTimeMillis()
    val plan =
        MapterhornHgtPlan.of(request.tileId, request.source.resolution)
            ?: throw FileNotFoundException("HTTP 404 for Mapterhorn ${request.tileId}: not a 1° tile")
    val staging = MapterhornHgtStaging(request.target, plan)
    staging.prepare()
    val pending = staging.pending()
    var done = (plan.tiles.size - pending.size).toLong()
    onProgress(done, plan.tiles.size.toLong())
    pending.forEach { id ->
        ensureActive()
        try {
            downloadDemFile(
                request =
                    DemDownloadRequest(
                        sourceId = request.source.id,
                        url = id.url(),
                        target = staging.tileFile(id),
                        demRoot = request.demRoot,
                        userAgent = request.userAgent,
                        markMissing = false,
                        validate = { file -> if (file.length() <= 0L) throw IOException("Empty Mapterhorn tile") },
                    ),
                onConnectionOpened = onConnectionOpened,
                openConnection = openConnection,
            )
        } catch (_: FileNotFoundException) {
            staging.markNotFound(id)
        }
        done += 1
        onProgress(done, plan.tiles.size.toLong())
    }
    ensureActive()
    val part = File(request.target.parentFile, ".${request.target.name}.part")
    val stats = if (staging.allNotFound()) null else staging.convert(part, decode = request.decode)
    staging.clear()
    DemDownloadDiagnostics.record(
        event = "tile_built",
        detail =
            "source=${request.source.id} tile=${request.tileId} zoom=${plan.zoom} requests=${pending.size} " +
                "tiles=${plan.tiles.size} land=${stats?.landSamples ?: 0} void=${stats?.voidSamples ?: 0} " +
                "ms=${System.currentTimeMillis() - startedAt}",
    )
    installBuiltDem(request, part, hasLand = stats?.hasLand == true)
}

/** Moves the built file into place, or records the tile as missing when it has no land. */
private fun installBuiltDem(
    request: MapterhornDemBuildRequest,
    part: File,
    hasLand: Boolean,
) {
    if (!hasLand) {
        part.delete()
        createMissingDemMarker(target = request.target, demRoot = request.demRoot)
        throw FileNotFoundException("HTTP 404 for Mapterhorn ${request.tileId}: no land data")
    }
    request.target.delete()
    if (!part.renameTo(request.target)) throw IOException("Failed moving built DEM file to ${request.target.name}")
    runCatching { validateDemTileFile(request.target) }.onFailure { request.target.delete() }.getOrThrow()
}

/** Removes the staged Mapterhorn tiles of an elevation file whose download is given up or forced again. */
internal fun discardMapterhornDemStaging(target: File) {
    MapterhornHgtStaging.stagingDirectoryFor(target).deleteRecursively()
}

/** Heights of a downloaded Mapterhorn WebP tile, or null when it is not a readable 512 × 512 image. */
internal fun decodeWatchMapterhornHeights(file: File): FloatArray? {
    val options =
        BitmapFactory.Options().apply {
            inScaled = false
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
    val bitmap = BitmapFactory.decodeFile(file.absolutePath, options) ?: return null
    return try {
        bitmap.takeIf { it.width == MAPTERHORN_TILE_SIZE && it.height == MAPTERHORN_TILE_SIZE }?.let {
            val pixels = IntArray(MAPTERHORN_TILE_SIZE * MAPTERHORN_TILE_SIZE)
            it.getPixels(pixels, 0, MAPTERHORN_TILE_SIZE, 0, 0, MAPTERHORN_TILE_SIZE, MAPTERHORN_TILE_SIZE)
            terrariumHeights(pixels)
        }
    } finally {
        bitmap.recycle()
    }
}
