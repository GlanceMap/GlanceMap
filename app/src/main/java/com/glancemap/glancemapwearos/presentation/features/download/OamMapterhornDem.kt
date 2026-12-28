package com.glancemap.glancemapwearos.presentation.features.download

import com.glancemap.glancemapwearos.core.maps.DemSource
import com.glancemap.glancemapwearos.presentation.features.maps.theme.MapterhornDemBuildRequest
import com.glancemap.glancemapwearos.presentation.features.maps.theme.buildMapterhornDemFile
import com.glancemap.glancemapwearos.presentation.features.maps.theme.sharedMapterhornTiles
import com.glancemap.trailcore.dem.MapterhornHgtStaging
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import kotlin.coroutines.coroutineContext

/** Names the folder of the tiles that the areas of a bundle share. */
internal const val OAM_SHARED_TILES = "bundle"
private const val OAM_DEM_USER_AGENT = "GlanceMap-WearOS-DEM-Downloader/1.0"

/** One bundle elevation file to build from Mapterhorn, with the progress label the bundle shows for it. */
internal data class OamMapterhornDemRequest(
    val tileId: String,
    val source: DemSource,
    val target: File,
    val demRoot: File,
    val progressDetail: String,
    /** The bundle's areas after this one, which may need some of the same tiles. */
    val nextTileIds: List<String>,
)

/**
 * Builds a bundle's elevation file from Mapterhorn (see [buildMapterhornDemFile]). Each request's connection joins
 * [activeConnections], so stopping the bundle disconnects it. Progress is the size of the tiles downloaded so far
 * against an estimate from their average size. A tile with no data throws `FileNotFoundException("HTTP 404 …")`
 * after writing the `.hgt.missing` marker, which the bundle reads as an unavailable tile, as before.
 */
internal suspend fun buildOamMapterhornDem(
    request: OamMapterhornDemRequest,
    activeConnections: MutableSet<HttpURLConnection>,
    onProgress: (OamDownloadProgress) -> Unit,
): File =
    withContext(Dispatchers.IO) {
        val job = coroutineContext
        val staging = MapterhornHgtStaging.stagingDirectoryFor(request.target)
        var current: HttpURLConnection? = null
        try {
            buildMapterhornDemFile(
                request =
                    MapterhornDemBuildRequest(
                        tileId = request.tileId,
                        source = request.source,
                        target = request.target,
                        demRoot = request.demRoot,
                        userAgent = OAM_DEM_USER_AGENT,
                        shared = sharedMapterhornTiles(request.demRoot, OAM_SHARED_TILES, request.nextTileIds),
                    ),
                onConnectionOpened = { connection ->
                    current?.let(activeConnections::remove)
                    activeConnections.add(connection)
                    current = connection
                },
                onProgress = { done, total ->
                    val bytes = staging.listFiles()?.sumOf { it.length() } ?: 0L
                    onProgress(
                        OamDownloadProgress(
                            phase = "DOWNLOADING",
                            detail = request.progressDetail,
                            bytesDone = bytes,
                            totalBytes = if (done > 0L && total != null) bytes * total / done else null,
                        ),
                    )
                },
                ensureActive = { job.ensureActive() },
            )
        } finally {
            current?.let(activeConnections::remove)
        }
        request.target
    }
