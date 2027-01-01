package com.glancemap.glancemapwearos.presentation.features.maps

import android.os.SystemClock
import com.glancemap.glancemapwearos.core.maps.DemSource
import com.glancemap.glancemapwearos.core.service.diagnostics.BenchmarkTrace
import com.glancemap.glancemapwearos.core.service.diagnostics.MapHotPathDiagnostics
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.util.concurrent.atomic.AtomicLong

private const val FIRST_VISIBLE_MAP_TRACE_STAGE = "mapRenderer.firstVisibleMap"
private const val FIRST_VISIBLE_MAP_DIAGNOSTIC_STAGE = "mapRenderer.firstVisibleMap"
private const val FIRST_VISIBLE_MAP_TIMING_TIMEOUT_MS = 10_000L
private const val FIRST_VISIBLE_HILLSHADE_TRACE_STAGE = "mapRenderer.firstVisibleHillshade"
private const val FIRST_VISIBLE_HILLSHADE_DIAGNOSTIC_STAGE = "mapRenderer.firstVisibleHillshade"
private const val FIRST_VISIBLE_HILLSHADE_TIMING_TIMEOUT_MS = 30_000L

/**
 * Times how long the first base-map tile and the first hillshade tile take to become visible, for
 * [MapRenderer]. Owns the pending timings, the trace markers and the first-visible-map event stream.
 *
 * The renderer keeps the layer-identity checks: it calls in only for its current layer, and passes
 * [startHillshade] a predicate so a timeout from a replaced hillshade layer is ignored. All calls
 * happen on the map view's thread.
 */
internal class MapFirstVisibleTiming(
    private val postDelayed: (delayMs: Long, action: () -> Unit) -> Unit,
    private val onHillshadeTimeout: () -> Unit,
) {
    private data class PendingMapTiming(
        val requestId: Long,
        val mapName: String,
        val cacheId: String,
        val startedAtElapsedMs: Long,
        val traceMarker: BenchmarkTrace.AsyncMarker,
    )

    private data class PendingHillshadeTiming(
        val requestId: Long,
        val mapName: String,
        val demSources: String,
        val zoomLevel: Int,
        val visibleTileCount: Int,
        val detailedDemTileCount: Int,
        val standardFallbackDemTileCount: Int,
        val missingDemTileCount: Int,
        val startedAtElapsedMs: Long,
        val traceMarker: BenchmarkTrace.AsyncMarker,
    )

    private val mapCounter = AtomicLong(0L)
    private val mapEvent = MutableStateFlow<MapRenderer.FirstVisibleMapEvent?>(null)
    val mapEvents: StateFlow<MapRenderer.FirstVisibleMapEvent?> = mapEvent.asStateFlow()
    private var nextMapRequestId: Long = 0L
    private var pendingMapTiming: PendingMapTiming? = null
    private var nextHillshadeRequestId: Long = 0L
    private var pendingHillshadeTiming: PendingHillshadeTiming? = null

    fun currentMapVersion(): Long = mapCounter.get()

    fun prepareMap(
        mapPath: String?,
        cacheId: String,
    ) {
        if (mapPath.isNullOrBlank()) {
            cancelMap(reason = "map_disabled")
        } else {
            startMap(
                mapPath = mapPath,
                cacheId = cacheId,
            )
        }
    }

    private fun startMap(
        mapPath: String,
        cacheId: String,
    ) {
        cancelMap(reason = "superseded")
        val requestId = ++nextMapRequestId
        val startedAtElapsedMs = SystemClock.elapsedRealtime()
        pendingMapTiming =
            PendingMapTiming(
                requestId = requestId,
                mapName = File(mapPath).name,
                cacheId = cacheId,
                startedAtElapsedMs = startedAtElapsedMs,
                traceMarker = BenchmarkTrace.beginAsync(FIRST_VISIBLE_MAP_TRACE_STAGE),
            )
        postDelayed(FIRST_VISIBLE_MAP_TIMING_TIMEOUT_MS) {
            if (pendingMapTiming?.requestId == requestId) {
                cancelMap(reason = "timeout")
            }
        }
    }

    /** Called for the renderer's current base layer only. */
    fun onBaseTile(
        source: FirstVisibleBaseTileSource,
        visibleAtElapsedMs: Long,
    ) {
        val timing = pendingMapTiming ?: return
        pendingMapTiming = null
        BenchmarkTrace.endAsync(timing.traceMarker)
        val version = mapCounter.incrementAndGet()
        mapEvent.value =
            MapRenderer.FirstVisibleMapEvent(
                version = version,
                source = source,
            )
        MapHotPathDiagnostics.recordInterval(
            stage = "$FIRST_VISIBLE_MAP_DIAGNOSTIC_STAGE.${source.telemetryToken}",
            startedAtElapsedMs = timing.startedAtElapsedMs,
            completedAtElapsedMs = visibleAtElapsedMs,
            status = source.telemetryToken,
            detail = "map=${timing.mapName} cacheId=${timing.cacheId}",
        )
    }

    fun cancelMap(reason: String) {
        val timing = pendingMapTiming ?: return
        pendingMapTiming = null
        BenchmarkTrace.endAsync(timing.traceMarker)
        MapHotPathDiagnostics.recordInterval(
            stage = "$FIRST_VISIBLE_MAP_DIAGNOSTIC_STAGE.cancelled",
            startedAtElapsedMs = timing.startedAtElapsedMs,
            completedAtElapsedMs = SystemClock.elapsedRealtime(),
            status = reason,
            detail = "map=${timing.mapName} cacheId=${timing.cacheId}",
        )
    }

    /**
     * Called for the renderer's current hillshade layer only. [isLayerCurrent] is checked again when
     * the timeout fires; `onHillshadeTimeout` then drops the hillshade layer.
     */
    fun startHillshade(
        mapFile: File,
        zoomLevel: Byte,
        visibleTileCount: Int,
        terrainCoverage: VisibleHillshadeTerrainCoverage,
        isLayerCurrent: () -> Boolean,
    ) {
        if (pendingHillshadeTiming != null) return
        cancelHillshade(reason = "superseded")
        val requestId = ++nextHillshadeRequestId
        val startedAtElapsedMs = SystemClock.elapsedRealtime()
        pendingHillshadeTiming =
            PendingHillshadeTiming(
                requestId = requestId,
                mapName = mapFile.name,
                demSources = DemSource.LOAD_PRIORITY.joinToString(">") { source -> source.id },
                zoomLevel = zoomLevel.toInt(),
                visibleTileCount = visibleTileCount,
                detailedDemTileCount = terrainCoverage.detailedTileCount,
                standardFallbackDemTileCount = terrainCoverage.standardFallbackTileCount,
                missingDemTileCount = terrainCoverage.missingTileCount,
                startedAtElapsedMs = startedAtElapsedMs,
                traceMarker = BenchmarkTrace.beginAsync(FIRST_VISIBLE_HILLSHADE_TRACE_STAGE),
            )
        postDelayed(FIRST_VISIBLE_HILLSHADE_TIMING_TIMEOUT_MS) {
            val timing = pendingHillshadeTiming
            if (timing?.requestId != requestId || !isLayerCurrent()) return@postDelayed
            pendingHillshadeTiming = null
            BenchmarkTrace.endAsync(timing.traceMarker)
            MapHotPathDiagnostics.recordInterval(
                stage = "$FIRST_VISIBLE_HILLSHADE_DIAGNOSTIC_STAGE.cancelled",
                startedAtElapsedMs = timing.startedAtElapsedMs,
                completedAtElapsedMs = SystemClock.elapsedRealtime(),
                status = "timeout",
                detail = timing.hillshadeDiagnosticDetail(),
            )
            onHillshadeTimeout()
        }
    }

    /** Called for the renderer's current hillshade layer only. */
    fun onHillshadeTile() {
        val timing = pendingHillshadeTiming ?: return
        pendingHillshadeTiming = null
        BenchmarkTrace.endAsync(timing.traceMarker)
        MapHotPathDiagnostics.recordInterval(
            stage = "$FIRST_VISIBLE_HILLSHADE_DIAGNOSTIC_STAGE.ready",
            startedAtElapsedMs = timing.startedAtElapsedMs,
            completedAtElapsedMs = SystemClock.elapsedRealtime(),
            status = "ready",
            detail = timing.hillshadeDiagnosticDetail(),
        )
    }

    fun cancelHillshade(reason: String) {
        val timing = pendingHillshadeTiming ?: return
        pendingHillshadeTiming = null
        BenchmarkTrace.endAsync(timing.traceMarker)
        MapHotPathDiagnostics.recordInterval(
            stage = "$FIRST_VISIBLE_HILLSHADE_DIAGNOSTIC_STAGE.cancelled",
            startedAtElapsedMs = timing.startedAtElapsedMs,
            completedAtElapsedMs = SystemClock.elapsedRealtime(),
            status = reason,
            detail = timing.hillshadeDiagnosticDetail(),
        )
    }

    private fun PendingHillshadeTiming.hillshadeDiagnosticDetail(): String =
        "map=$mapName demSources=$demSources zoom=$zoomLevel visibleTiles=$visibleTileCount " +
            "detailedDemTiles=$detailedDemTileCount standardFallbackDemTiles=$standardFallbackDemTileCount " +
            "missingDemTiles=$missingDemTileCount"
}
