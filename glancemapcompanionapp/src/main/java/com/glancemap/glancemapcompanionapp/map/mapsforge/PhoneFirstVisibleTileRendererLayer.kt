package com.glancemap.glancemapcompanionapp.map.mapsforge

import android.os.SystemClock
import com.glancemap.glancemapcompanionapp.map.diagnostics.PhoneTileFillEvent
import com.glancemap.glancemapcompanionapp.map.diagnostics.PhoneTileFillTracker
import com.glancemap.glancemapcompanionapp.map.diagnostics.phoneViewportFillDetail
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMapRendererDiagnostics
import org.mapsforge.core.graphics.Canvas
import org.mapsforge.core.graphics.GraphicFactory
import org.mapsforge.core.model.BoundingBox
import org.mapsforge.core.model.Point
import org.mapsforge.core.model.Rotation
import org.mapsforge.core.model.Tile
import org.mapsforge.map.layer.cache.TileCache
import org.mapsforge.map.layer.renderer.TileRendererLayer
import org.mapsforge.map.model.MapViewPosition
import org.mapsforge.map.reader.MapFile
import org.mapsforge.map.util.LayerUtil
import java.util.concurrent.atomic.AtomicBoolean

private const val PHONE_MAP_MAX_PARENT_TILE_DEPTH = 4
private const val PHONE_FIRST_VISIBLE_TILE_COVERAGE_SAMPLE_INTERVAL_MS = 250L

internal data class PhoneFirstVisibleTileCoverage(
    val visibleTileCount: Int = 0,
    val drawableVisibleTiles: Int = 0,
    val parentFallbackTiles: Int = 0,
    val pendingJobCount: Int = -1,
)

internal fun phoneFirstVisibleTileCoverage(
    visibleTiles: Iterable<Tile>,
    hasDrawableTile: (Tile) -> Boolean,
): PhoneFirstVisibleTileCoverage {
    var visible = 0
    var drawable = 0
    var parentFallback = 0
    visibleTiles.forEach { tile ->
        visible += 1
        if (hasDrawableTile(tile)) {
            drawable += 1
        } else if (
            generateSequence(tile.parent) { candidate -> candidate.parent }
                .take(PHONE_MAP_MAX_PARENT_TILE_DEPTH)
                .any(hasDrawableTile)
        ) {
            parentFallback += 1
        }
    }
    return PhoneFirstVisibleTileCoverage(
        visibleTileCount = visible,
        drawableVisibleTiles = drawable,
        parentFallbackTiles = parentFallback,
    )
}

internal fun isPhoneFirstVisibleTileCoverageSampleDue(
    lastSampleAtElapsedMs: Long?,
    nowElapsedMs: Long,
    sampleIntervalMs: Long = PHONE_FIRST_VISIBLE_TILE_COVERAGE_SAMPLE_INTERVAL_MS,
): Boolean =
    lastSampleAtElapsedMs == null ||
        nowElapsedMs - lastSampleAtElapsedMs >= sampleIntervalMs.coerceAtLeast(1L)

internal enum class PhoneFirstVisibleTileSource {
    WARM_CACHE,
    COLD_RENDER,
}

/** Timing of the first drawable tile after a layer's first draw. */
internal data class PhoneFirstVisibleTileTiming(
    val source: PhoneFirstVisibleTileSource,
    val zoom: Int,
    val firstDrawToTileMs: Long,
    val drawableAtFirstDraw: Int,
)

internal data class PhoneFirstVisibleTileCallbacks(
    val onFirstDraw: (PhoneFirstVisibleTileRendererLayer) -> Unit,
    val onFirstVisibleTile: (PhoneFirstVisibleTileRendererLayer, PhoneFirstVisibleTileTiming) -> Unit,
    val onCoverageChanged: () -> Unit,
    val onViewportFilled: (PhoneFirstVisibleTileRendererLayer, Int, PhoneTileFillEvent) -> Unit,
    val onQueueReprioritized: (PhoneFirstVisibleTileRendererLayer, Int, Int, Int, PhoneMapTileQueueTrim) -> Unit,
)

/** Debug-capture lifecycle events for one renderer's tile layers. */
internal fun phoneFirstVisibleTileCallbacks(
    rendererId: Long,
    onRuntimeChanged: () -> Unit,
    cacheStats: () -> PhoneMapsforgeTileCacheStats?,
): PhoneFirstVisibleTileCallbacks =
    PhoneFirstVisibleTileCallbacks(
        onFirstDraw = { layer ->
            PhoneOfflineMapRendererDiagnostics.recordLifecycleEvent(
                event = "tile_layer_first_draw",
                detail = "renderer=$rendererId layer=${System.identityHashCode(layer)}",
            )
            onRuntimeChanged()
        },
        onFirstVisibleTile = { layer, timing ->
            PhoneOfflineMapRendererDiagnostics.recordLifecycleEvent(
                event = "first_visible_tile_${timing.source.name.lowercase()}",
                detail =
                    "renderer=$rendererId layer=${System.identityHashCode(layer)} zoom=${timing.zoom} " +
                        "firstDrawToTileMs=${timing.firstDrawToTileMs} " +
                        "drawableAtFirstDraw=${timing.drawableAtFirstDraw}",
            )
            onRuntimeChanged()
        },
        onCoverageChanged = onRuntimeChanged,
        onViewportFilled = { layer, zoom, fill ->
            PhoneOfflineMapRendererDiagnostics.recordLifecycleEvent(
                event = "viewport_tiles_complete",
                detail = phoneViewportFillDetail(rendererId, System.identityHashCode(layer), zoom, fill, cacheStats()),
            )
        },
        onQueueReprioritized = { layer, fromZoom, toZoom, pendingJobs, trim ->
            PhoneOfflineMapRendererDiagnostics.recordLifecycleEvent(
                event = "tile_queue_reprioritized",
                detail =
                    "renderer=$rendererId layer=${System.identityHashCode(layer)} " +
                        "fromZoom=$fromZoom toZoom=$toZoom pendingJobs=$pendingJobs " +
                        "droppedJobs=${trim.droppedJobs} keptJobs=${trim.keptJobs}",
            )
        },
    )

/** Phone adaptation of Wear's first-visible renderer seam, without Wear telemetry dependencies. */
internal class PhoneFirstVisibleTileRendererLayer(
    private val cache: TileCache,
    mapDataStore: MapFile,
    mapViewPosition: MapViewPosition,
    graphicFactory: GraphicFactory,
    private val callbacks: PhoneFirstVisibleTileCallbacks,
    labelPlacement: PhoneMapsforgeLabelPlacement = PhoneMapsforgeLabelPlacement.IN_TILES,
) : TileRendererLayer(
        cache,
        mapDataStore,
        mapViewPosition,
        false,
        labelPlacement.renderLabelsInTiles,
        labelPlacement.cacheLabels,
        graphicFactory,
        null,
    ) {
    private val drawObserved = AtomicBoolean(false)
    private val firstVisibleTileObserved = AtomicBoolean(false)
    private var lastCoverageSampleAtElapsedMs: Long? = null
    private var firstDrawAtElapsedMs = 0L
    private var drawableAtFirstDraw = 0
    private var lastDrawnZoom: Byte? = null
    private val fillTracker = PhoneTileFillTracker()

    /** Set from the main thread; the tracker is only touched on the drawing thread. */
    private val renderPauseRequested = AtomicBoolean(false)

    @Volatile
    var latestCoverage: PhoneFirstVisibleTileCoverage = PhoneFirstVisibleTileCoverage()
        private set

    val hasDrawObserved: Boolean
        get() = drawObserved.get()

    val hasFirstVisibleBaseTileObserved: Boolean
        get() = firstVisibleTileObserved.get()

    /** The map stopped rendering, so an unfinished viewport fill must not be timed across the pause. */
    fun onRenderPaused() {
        renderPauseRequested.set(true)
    }

    override fun draw(
        boundingBox: BoundingBox,
        zoomLevel: Byte,
        canvas: Canvas,
        topLeftPoint: Point,
        rotation: Rotation,
    ) {
        val firstDraw = drawObserved.compareAndSet(false, true)
        if (renderPauseRequested.getAndSet(false)) fillTracker.onRenderPaused()
        refreshQueueAfterZoomChange(zoomLevel)
        val coverageBefore = if (firstDraw) visibleTileCoverage(boundingBox, zoomLevel) else latestCoverage
        if (firstDraw) {
            firstDrawAtElapsedMs = SystemClock.elapsedRealtime()
            drawableAtFirstDraw = coverageBefore.drawableVisibleTiles
            fillTracker.onFirstDraw(firstDrawAtElapsedMs, coverageBefore, renderedTileCount())
            callbacks.onFirstDraw(this)
        }
        super.draw(boundingBox, zoomLevel, canvas, topLeftPoint, rotation)
        val nowElapsedMs = SystemClock.elapsedRealtime()
        // While a fill is timed, sample every draw so completion is not delayed by the throttle.
        val shouldSampleCoverage =
            firstDraw ||
                fillTracker.isFilling ||
                isPhoneFirstVisibleTileCoverageSampleDue(
                    lastSampleAtElapsedMs = lastCoverageSampleAtElapsedMs,
                    nowElapsedMs = nowElapsedMs,
                )
        val coverageAfter =
            if (shouldSampleCoverage) {
                lastCoverageSampleAtElapsedMs = nowElapsedMs
                visibleTileCoverage(boundingBox, zoomLevel)
            } else {
                latestCoverage
            }
        latestCoverage = coverageAfter
        if (coverageAfter != coverageBefore) callbacks.onCoverageChanged()
        if (shouldSampleCoverage) {
            fillTracker.onCoverage(coverageAfter, nowElapsedMs, renderedTileCount())?.let { fill ->
                callbacks.onViewportFilled(this, zoomLevel.toInt(), fill)
            }
        }
        if (
            coverageAfter.drawableVisibleTiles + coverageAfter.parentFallbackTiles > 0 &&
            firstVisibleTileObserved.compareAndSet(false, true)
        ) {
            callbacks.onFirstVisibleTile(
                this,
                PhoneFirstVisibleTileTiming(
                    source =
                        if (firstDraw && coverageBefore.drawableVisibleTiles + coverageBefore.parentFallbackTiles > 0) {
                            PhoneFirstVisibleTileSource.WARM_CACHE
                        } else {
                            PhoneFirstVisibleTileSource.COLD_RENDER
                        },
                    zoom = zoomLevel.toInt(),
                    firstDrawToTileMs = (nowElapsedMs - firstDrawAtElapsedMs).coerceAtLeast(0L),
                    drawableAtFirstDraw = drawableAtFirstDraw,
                ),
            )
        }
    }

    private fun renderedTileCount(): Int = (cache as? PhoneMapsforgeTileCache)?.renderedTileCount ?: 0

    private fun refreshQueueAfterZoomChange(zoomLevel: Byte) {
        val previousZoom = lastDrawnZoom
        lastDrawnZoom = zoomLevel
        val queue = jobQueue
        if (previousZoom == null || previousZoom == zoomLevel || queue == null) return
        val pendingJobs = queue.size()
        dropPhoneMapTileJobsOutsideZoom(queue, zoomLevel)?.let { trim ->
            callbacks.onQueueReprioritized(this, previousZoom.toInt(), zoomLevel.toInt(), pendingJobs, trim)
        }
    }

    private fun visibleTileCoverage(
        boundingBox: BoundingBox,
        zoomLevel: Byte,
    ): PhoneFirstVisibleTileCoverage =
        runCatching {
            if (renderThemeFuture == null) return@runCatching PhoneFirstVisibleTileCoverage()
            val tileSize = displayModel?.tileSize ?: return@runCatching PhoneFirstVisibleTileCoverage()
            val tiles = LayerUtil.getTiles(boundingBox, zoomLevel, tileSize)
            phoneFirstVisibleTileCoverage(tiles, ::hasDrawableTile).copy(
                pendingJobCount = jobQueue?.size() ?: -1,
            )
        }.getOrDefault(PhoneFirstVisibleTileCoverage())

    private fun hasDrawableTile(tile: Tile): Boolean =
        cache.getImmediately(createJob(tile))?.let { bitmap ->
            bitmap.decrementRefCount()
            true
        } ?: false
}
