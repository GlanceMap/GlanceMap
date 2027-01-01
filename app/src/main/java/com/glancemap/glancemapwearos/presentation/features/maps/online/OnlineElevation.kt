package com.glancemap.glancemapwearos.presentation.features.maps.online

import android.content.Context
import com.glancemap.glancemapwearos.core.maps.Dem3CoverageUtils
import com.glancemap.glancemapwearos.core.maps.DemSignatureStore
import com.glancemap.glancemapwearos.core.maps.DemSource
import com.glancemap.glancemapwearos.core.maps.OnlineData
import com.glancemap.glancemapwearos.core.maps.isOnlineMapSelection
import com.glancemap.glancemapwearos.core.service.diagnostics.DebugTelemetry
import com.glancemap.glancemapwearos.data.repository.SettingsRepository
import com.glancemap.glancemapwearos.data.repository.maps.theme.ThemeRepository
import com.glancemap.glancemapwearos.presentation.features.maps.demTileId
import com.glancemap.glancemapwearos.presentation.features.maps.theme.MapterhornDemBuildRequest
import com.glancemap.glancemapwearos.presentation.features.maps.theme.buildMapterhornDemFile
import com.glancemap.glancemapwearos.presentation.features.maps.theme.decodeWatchMapterhornHeights
import com.glancemap.glancemapwearos.presentation.features.maps.theme.isDemAreaSettled
import com.glancemap.glancemapwearos.presentation.features.maps.theme.sharedMapterhornTiles
import com.glancemap.trailcore.dem.HgtTileId
import com.glancemap.trailcore.dem.MapterhornStagedHeights
import com.glancemap.trailcore.dem.MapterhornTileId
import com.glancemap.trailcore.dem.mapterhornTileAt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.mapsforge.core.model.BoundingBox
import org.mapsforge.core.model.LatLong
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import kotlin.math.abs
import kotlin.math.floor

private const val MAX_AREAS_IN_VIEW = 4
private const val VIEW_SETTLE_MS = 1_000L
private const val RETRY_MS = 60_000L
private const val SHARED_TILES_KEPT_MS = 5 * 60_000L
private const val SHARED_TILES = "online"
private const val MIN_FREE_BYTES = 100L * 1024L * 1024L
private const val ELEVATION_USER_AGENT = "WatchOnlineMapTrial/1 (Wear OS)"

/** The elevation areas (1° each) in view, the one at the centre first. None when zoomed out over more than four. */
internal fun elevationAreasInView(
    view: BoundingBox,
    center: LatLong,
): List<String> {
    val rows = floor(view.minLatitude).toInt()..floor(view.maxLatitude).toInt()
    val columns = floor(view.minLongitude).toInt()..floor(view.maxLongitude).toInt()
    if (rows.count() * columns.count() > MAX_AREAS_IN_VIEW) return emptyList()
    val centerArea = floor(center.latitude).toInt() to floor(center.longitude).toInt()
    return rows
        .flatMap { row -> columns.map { column -> row to column } }
        .sortedByDescending { it == centerArea }
        .map { (row, column) -> demTileId(row, column) }
}

/** The eight areas around [area], where the map can move next. */
internal fun elevationAreasAround(area: String): List<String> {
    val center = HgtTileId.parse(area) ?: return emptyList()
    val around = (-1..1).flatMap { row -> (-1..1).map { column -> row to column } } - (0 to 0)
    return around.map { (row, column) -> demTileId(center.southLatitude + row, center.westLongitude + column) }
}

/** The missing tile that shows [center], else the one closest to it. */
internal fun nearestTile(
    missing: List<MapterhornTileId>,
    center: LatLong,
): MapterhornTileId {
    val wanted = mapterhornTileAt(center.latitude, center.longitude, missing.first().zoom)
    return missing.minBy { abs(it.x - wanted.x) + abs(it.y - wanted.y) }
}

/** Where elevation areas are kept; replaced in tests. */
internal interface ElevationAreas {
    /** True when the area is on the watch, or the server has said that there is no land in it. */
    suspend fun isSettled(
        area: String,
        source: DemSource,
    ): Boolean

    /**
     * Fetches one area, starting with the tile at [center], and keeps the tiles that [nextAreas] need too until
     * [dropSharedTiles]. Throws
     * [FileNotFoundException] when it has no land, another [IOException] when it failed.
     */
    suspend fun fetch(
        area: String,
        source: DemSource,
        nextAreas: List<String>,
        center: () -> LatLong,
        onProgress: (Int) -> Unit,
    )

    /** The height at a point of the area being fetched, once the tile that shows it is there. */
    fun heightWhileFetching(
        point: LatLong,
        source: DemSource,
    ): Double?

    /** Deletes the tiles kept for a next area. */
    suspend fun dropSharedTiles()
}

/** For which part of the view elevation is needed. */
internal enum class ElevationNeed {
    NONE,

    /** Live elevation alone: only the height at the centre is shown. */
    CENTER,

    /** Hill shading, slope or 3D: the whole view is drawn with it. */
    VIEW,
}

internal sealed interface OnlineElevationStatus {
    data object Idle : OnlineElevationStatus

    /** [percent] counts all areas that the view still misses together. */
    data class Loading(
        val percent: Int,
    ) : OnlineElevationStatus

    data object Failed : OnlineElevationStatus
}

/**
 * Fetches the elevation of the areas that [need] asks for, one area at a time, and keeps it with the elevation
 * downloaded for map files. Hill shading, slope, live elevation and 3D then read it like any other.
 *
 * The tiles along the edges of the latest area are kept for [SHARED_TILES_KEPT_MS] after the view is complete, so
 * that moving the map on to a neighbouring area does not download them again.
 */
internal class OnlineElevation(
    private val areas: ElevationAreas,
    need: Flow<ElevationNeed>,
    source: Flow<DemSource>,
    scope: CoroutineScope,
    private val onAreaAdded: suspend () -> Unit,
) {
    private val inView = MutableStateFlow<List<String>>(emptyList())

    @Volatile private var center = LatLong(0.0, 0.0)

    /** The source of the area being fetched, null while none is. */
    @Volatile private var fetching: DemSource? = null
    private var percent = 0
    private val _status = MutableStateFlow<OnlineElevationStatus>(OnlineElevationStatus.Idle)
    val status: StateFlow<OnlineElevationStatus> = _status.asStateFlow()

    /** False while the area at the centre is still missing: the 3D view cannot start without it. */
    private val _centerReady = MutableStateFlow(true)
    val centerReady: StateFlow<Boolean> = _centerReady.asStateFlow()

    init {
        scope.launch {
            combine(need, source, inView, ::wanted)
                .distinctUntilChanged()
                .collectLatest { settle(it) }
        }
    }

    fun onViewChanged(
        view: BoundingBox,
        center: LatLong,
    ) {
        this.center = center
        inView.value = elevationAreasInView(view, center)
    }

    /** The height at a point whose area is still being fetched, once the first tile it needs is there. */
    fun heightWhileLoading(
        latitude: Double,
        longitude: Double,
    ): Double? = fetching?.let { areas.heightWhileFetching(LatLong(latitude, longitude), it) }

    private suspend fun settle(wanted: WantedAreas) {
        val (view, source) = wanted
        if (view.all { areas.isSettled(it, source) }) showIdle()
        _centerReady.value = view.isEmpty() || areas.isSettled(view.first(), source)
        while (view.any { !areas.isSettled(it, source) }) {
            delay(VIEW_SETTLE_MS)
            val missing = view.filterNot { areas.isSettled(it, source) }
            val complete =
                missing.withIndex().all { (index, area) ->
                    fetch(area, wanted) { showLoading((index * 100 + it) / missing.size, wanted) }
                }
            showIdle()
            if (!complete) {
                _status.value = OnlineElevationStatus.Failed
                delay(RETRY_MS)
            }
        }
        // Also reached when nothing is needed, which removes what an earlier session left.
        delay(SHARED_TILES_KEPT_MS)
        areas.dropSharedTiles()
    }

    /** False when the area could not be fetched for now. */
    private suspend fun fetch(
        area: String,
        wanted: WantedAreas,
        onProgress: (Int) -> Unit,
    ): Boolean {
        onProgress(0)
        val nextAreas = (wanted.areas + elevationAreasAround(area)).distinct() - area
        fetching = wanted.source
        try {
            areas.fetch(area, wanted.source, nextAreas, { center }, onProgress)
        } catch (_: FileNotFoundException) {
            // Only sea here, and marked as such: nothing to draw, and nothing to ask for again.
        } catch (_: IOException) {
            return false
        } finally {
            fetching = null
        }
        onAreaAdded()
        _centerReady.value = true
        return true
    }

    /** One count that never goes back, also when the map moves and other areas come into view meanwhile. */
    private fun showLoading(
        percentNow: Int,
        wanted: WantedAreas,
    ) {
        percent = maxOf(percent, percentNow)
        val isEnough = wanted.isCenterEnough && heightWhileLoading(center.latitude, center.longitude) != null
        _status.value = if (isEnough) OnlineElevationStatus.Idle else OnlineElevationStatus.Loading(percent)
    }

    private fun showIdle() {
        percent = 0
        _status.value = OnlineElevationStatus.Idle
    }
}

private data class WantedAreas(
    val areas: List<String>,
    val source: DemSource,
    /** The height at the centre is all that is shown, so the rest of its area can come quietly. */
    val isCenterEnough: Boolean,
)

private fun wanted(
    need: ElevationNeed,
    source: DemSource,
    view: List<String>,
): WantedAreas {
    val areas =
        when (need) {
            ElevationNeed.NONE -> emptyList()
            ElevationNeed.CENTER -> view.take(1)
            ElevationNeed.VIEW -> view
        }
    return WantedAreas(areas, source, isCenterEnough = need == ElevationNeed.CENTER)
}

/** Also keeps [OnlineData] up to date. */
internal fun CoroutineScope.createOnlineElevation(
    context: Context,
    settings: SettingsRepository,
    themes: ThemeRepository,
    shownMap: Flow<String?>,
    onAreaAdded: () -> Unit,
): OnlineElevation {
    val online = settings.onlineMaps
    online.onlineElevation.onEach { OnlineData.elevation = it }.launchIn(this)
    online.onlineRouting.onEach { OnlineData.routing = it }.launchIn(this)
    shownMap.onEach { OnlineData.mapShown.value = isOnlineMapSelection(it) }.launchIn(this)
    val used =
        combine(
            themes.getThemeSelection().map { it.hillShadingEnabled || it.reliefOverlayEnabled },
            settings.liveElevation,
            settings.terrain3dEnabled,
        ) { overlays, liveElevation, terrain3d ->
            when {
                overlays || terrain3d -> ElevationNeed.VIEW
                liveElevation -> ElevationNeed.CENTER
                else -> ElevationNeed.NONE
            }
        }
    return OnlineElevation(
        areas = StoredElevationAreas(context),
        need =
            combine(used, online.onlineElevation, shownMap) { need, enabled, map ->
                if (enabled && isOnlineMapSelection(map)) need else ElevationNeed.NONE
            },
        source = settings.demSource,
        scope = this,
        onAreaAdded = {
            withContext(Dispatchers.IO) {
                DemSignatureStore.markDirty(context)
                Dem3CoverageUtils.clearCaches()
            }
            onAreaAdded()
        },
    ).also { OnlineData.heightWhileLoading = it::heightWhileLoading }
}

/** Elevation areas in the same folders, and built the same way, as those downloaded for map files. */
internal class StoredElevationAreas(
    private val context: Context,
) : ElevationAreas {
    private val stagedHeights = MapterhornStagedHeights(::decodeWatchMapterhornHeights)

    override fun heightWhileFetching(
        point: LatLong,
        source: DemSource,
    ): Double? {
        val area = demTileId(floor(point.latitude).toInt(), floor(point.longitude).toInt())
        val target = File(File(source.rootDir(context), source.folderForTile(area)), source.localFileName(area))
        val zoom = source.resolution.mapterhornZoom
        return stagedHeights.heightAt(target, zoom, point.latitude, point.longitude)?.toDouble()
    }

    override suspend fun isSettled(
        area: String,
        source: DemSource,
    ): Boolean = withContext(Dispatchers.IO) { isDemAreaSettled(source.rootDir(context), area) }

    override suspend fun dropSharedTiles() =
        withContext(Dispatchers.IO) {
            DemSource.entries.forEach { sharedMapterhornTiles(it.rootDir(context), SHARED_TILES).clear() }
        }

    override suspend fun fetch(
        area: String,
        source: DemSource,
        nextAreas: List<String>,
        center: () -> LatLong,
        onProgress: (Int) -> Unit,
    ) = withContext(Dispatchers.IO) {
        val job = currentCoroutineContext()
        val startedMs = System.currentTimeMillis()
        val root = source.rootDir(context)
        val folder = File(root, source.folderForTile(area)).apply { mkdirs() }
        var result = "failed"
        var firstTileMs = 0L
        var downloadedMs = 0L
        try {
            if (folder.usableSpace < MIN_FREE_BYTES) throw IOException("Not enough space for elevation")
            buildMapterhornDemFile(
                request =
                    MapterhornDemBuildRequest(
                        tileId = area,
                        source = source,
                        target = File(folder, source.localFileName(area)),
                        demRoot = root,
                        userAgent = ELEVATION_USER_AGENT,
                        shared = sharedMapterhornTiles(root, SHARED_TILES, nextAreas),
                        nextTile = { nearestTile(it, center()) },
                    ),
                onProgress = { done, total ->
                    downloadedMs = System.currentTimeMillis() - startedMs
                    if (done > 0L && firstTileMs == 0L) firstTileMs = downloadedMs
                    onProgress((done * 100 / (total ?: 1L).coerceAtLeast(1L)).toInt())
                },
                ensureActive = { job.ensureActive() },
            )
            result = "ok"
        } catch (error: CancellationException) {
            // The map moved on; the tiles already here are used when this area is needed again.
            result = "cancelled"
            throw error
        } catch (error: IOException) {
            result = error.javaClass.simpleName
            throw error
        } finally {
            stagedHeights.clear()
            val tookMs = System.currentTimeMillis() - startedMs
            DebugTelemetry.log("OnlineMap") {
                "event=elevation source=${source.id} result=$result firstTileMs=$firstTileMs " +
                    "downloadedMs=$downloadedMs ms=$tookMs"
            }
        }
    }
}
