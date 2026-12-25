package com.glancemap.glancemapwearos.presentation.features.maps.online

import android.content.Context
import com.glancemap.glancemapwearos.BuildConfig
import com.glancemap.glancemapwearos.core.maps.Dem3CoverageUtils
import com.glancemap.glancemapwearos.core.maps.DemSignatureStore
import com.glancemap.glancemapwearos.core.maps.DemSource
import com.glancemap.glancemapwearos.core.maps.OnlineData
import com.glancemap.glancemapwearos.core.maps.isOnlineMapSelection
import com.glancemap.glancemapwearos.core.service.diagnostics.DebugTelemetry
import com.glancemap.glancemapwearos.data.repository.SettingsRepository
import com.glancemap.glancemapwearos.data.repository.maps.theme.ThemeRepository
import com.glancemap.glancemapwearos.presentation.features.maps.demTileId
import com.glancemap.glancemapwearos.presentation.features.maps.resolveDemFile
import com.glancemap.glancemapwearos.presentation.features.maps.theme.MapterhornDemBuildRequest
import com.glancemap.glancemapwearos.presentation.features.maps.theme.buildMapterhornDemFile
import com.glancemap.glancemapwearos.presentation.features.maps.theme.isDemTileMarkedUnavailable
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
import kotlin.math.floor

private const val MAX_AREAS_IN_VIEW = 4
private const val VIEW_SETTLE_MS = 1_000L
private const val RETRY_MS = 60_000L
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

/** Where elevation areas are kept; replaced in tests. */
internal interface ElevationAreas {
    /** True when the area is on the watch, or the server has said that there is no land in it. */
    suspend fun isSettled(
        area: String,
        source: DemSource,
    ): Boolean

    /** Fetches one area. Throws [FileNotFoundException] when it has no land, another [IOException] when it failed. */
    suspend fun fetch(
        area: String,
        source: DemSource,
        onProgress: (Int) -> Unit,
    )
}

internal sealed interface OnlineElevationStatus {
    data object Idle : OnlineElevationStatus

    data class Loading(
        val percent: Int,
    ) : OnlineElevationStatus

    data object Failed : OnlineElevationStatus
}

/**
 * Fetches the elevation of the areas in view while [needed] is true, one area at a time, and keeps it with the
 * elevation downloaded for map files. Hill shading, slope, live elevation and 3D then read it like any other.
 */
internal class OnlineElevation(
    private val areas: ElevationAreas,
    needed: Flow<Boolean>,
    source: Flow<DemSource>,
    scope: CoroutineScope,
    private val onAreaAdded: suspend () -> Unit,
) {
    private val inView = MutableStateFlow<List<String>>(emptyList())
    private val _status = MutableStateFlow<OnlineElevationStatus>(OnlineElevationStatus.Idle)
    val status: StateFlow<OnlineElevationStatus> = _status.asStateFlow()

    /** False while the area at the centre is still missing: the 3D view cannot start without it. */
    private val _centerReady = MutableStateFlow(true)
    val centerReady: StateFlow<Boolean> = _centerReady.asStateFlow()

    init {
        scope.launch {
            combine(needed, source, inView) { isNeeded, dem, view -> dem to view.takeIf { isNeeded }.orEmpty() }
                .distinctUntilChanged()
                .collectLatest { (dem, view) -> settle(view, dem) }
        }
    }

    fun onViewChanged(
        view: BoundingBox,
        center: LatLong,
    ) {
        inView.value = elevationAreasInView(view, center)
    }

    private suspend fun settle(
        view: List<String>,
        source: DemSource,
    ) {
        _status.value = OnlineElevationStatus.Idle
        _centerReady.value = view.isEmpty() || areas.isSettled(view.first(), source)
        while (view.any { !areas.isSettled(it, source) }) {
            delay(VIEW_SETTLE_MS)
            val complete = view.filterNot { areas.isSettled(it, source) }.all { fetch(it, source) }
            _status.value = if (complete) OnlineElevationStatus.Idle else OnlineElevationStatus.Failed
            if (!complete) delay(RETRY_MS)
        }
    }

    /** False when the area could not be fetched for now. */
    private suspend fun fetch(
        area: String,
        source: DemSource,
    ): Boolean {
        _status.value = OnlineElevationStatus.Loading(percent = 0)
        try {
            areas.fetch(area, source) { _status.value = OnlineElevationStatus.Loading(it) }
        } catch (_: FileNotFoundException) {
            // Only sea here, and marked as such: nothing to draw, and nothing to ask for again.
        } catch (_: IOException) {
            return false
        }
        onAreaAdded()
        _centerReady.value = true
        return true
    }
}

/** Null outside the trial. Also keeps [OnlineData] up to date. */
internal fun CoroutineScope.createOnlineElevation(
    context: Context,
    settings: SettingsRepository,
    themes: ThemeRepository,
    shownMap: Flow<String?>,
    onAreaAdded: () -> Unit,
): OnlineElevation? {
    if (!BuildConfig.WATCH_ONLINE_MAP_TRIAL) return null
    val online = settings.onlineMaps
    online.onlineElevation.onEach { OnlineData.elevation = it }.launchIn(this)
    online.onlineRouting.onEach { OnlineData.routing = it }.launchIn(this)
    shownMap.onEach { OnlineData.mapShown.value = isOnlineMapSelection(it) }.launchIn(this)
    val isUsed =
        combine(
            themes.getThemeSelection().map { it.hillShadingEnabled || it.reliefOverlayEnabled },
            settings.liveElevation,
            settings.terrain3dEnabled,
        ) { overlays, liveElevation, terrain3d -> overlays || liveElevation || terrain3d }
    return OnlineElevation(
        areas = StoredElevationAreas(context),
        needed =
            combine(isUsed, online.onlineElevation, shownMap) { used, enabled, map ->
                used && enabled && isOnlineMapSelection(map)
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
    )
}

/** Elevation areas in the same folders, and built the same way, as those downloaded for map files. */
internal class StoredElevationAreas(
    private val context: Context,
) : ElevationAreas {
    override suspend fun isSettled(
        area: String,
        source: DemSource,
    ): Boolean =
        withContext(Dispatchers.IO) {
            val root = source.rootDir(context)
            resolveDemFile(listOf(root), area) != null || isDemTileMarkedUnavailable(root, area)
        }

    override suspend fun fetch(
        area: String,
        source: DemSource,
        onProgress: (Int) -> Unit,
    ) = withContext(Dispatchers.IO) {
        val job = currentCoroutineContext()
        val startedMs = System.currentTimeMillis()
        val root = source.rootDir(context)
        val folder = File(root, source.folderForTile(area)).apply { mkdirs() }
        var result = "failed"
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
                    ),
                onProgress = { done, total -> onProgress((done * 100 / (total ?: 1L).coerceAtLeast(1L)).toInt()) },
                ensureActive = { job.ensureActive() },
            )
            result = "ok"
        } catch (error: IOException) {
            result = error.javaClass.simpleName
            throw error
        } finally {
            val tookMs = System.currentTimeMillis() - startedMs
            DebugTelemetry.log("OnlineMap") { "event=elevation source=${source.id} result=$result ms=$tookMs" }
        }
    }
}
