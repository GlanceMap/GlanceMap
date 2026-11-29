package com.glancemap.glancemapcompanionapp.map

import android.app.ActivityManager
import android.content.Context
import android.graphics.Bitmap
import android.os.SystemClock
import com.glancemap.glancemapcompanionapp.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.mapsforge.core.graphics.Canvas
import org.mapsforge.core.graphics.GraphicFactory
import org.mapsforge.core.graphics.TileBitmap
import org.mapsforge.core.model.BoundingBox
import org.mapsforge.core.model.LatLong
import org.mapsforge.core.model.MapPosition
import org.mapsforge.core.model.Point
import org.mapsforge.core.model.Rotation
import org.mapsforge.core.model.Tile
import org.mapsforge.map.android.graphics.AndroidGraphicFactory
import org.mapsforge.map.android.util.AndroidUtil
import org.mapsforge.map.android.view.MapView
import org.mapsforge.map.layer.Layer
import org.mapsforge.map.layer.Layers
import org.mapsforge.map.layer.cache.TileCache
import org.mapsforge.map.layer.cache.TwoLevelTileCache
import org.mapsforge.map.layer.hills.AClasyHillShading
import org.mapsforge.map.layer.hills.AdaptiveClasyHillShading
import org.mapsforge.map.layer.hills.HillsRenderConfig
import org.mapsforge.map.layer.hills.MemoryCachingHgtReaderTileSource
import org.mapsforge.map.layer.queue.Job
import org.mapsforge.map.layer.renderer.TileRendererLayer
import org.mapsforge.map.model.MapViewPosition
import org.mapsforge.map.reader.MapFile
import org.mapsforge.map.rendertheme.internal.MapsforgeThemes
import org.mapsforge.map.util.LayerUtil
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.min
import kotlinx.coroutines.Job as CoroutineJob

private const val PHONE_MAP_CACHE_MAX_TILES = 256
private const val PHONE_MAP_CONSTRAINED_CACHE_MAX_TILES = 80
private const val PHONE_MAP_MEMORY_BUDGET_FRACTION = 1.0 / 16.0
private const val PHONE_MAP_MEMORY_BUDGET_CAP_BYTES = 32L * 1024L * 1024L
private const val PHONE_MAP_CONSTRAINED_MEMORY_BUDGET_FRACTION = 1.0 / 20.0
private const val PHONE_MAP_CONSTRAINED_MEMORY_BUDGET_CAP_BYTES = 8L * 1024L * 1024L
private const val PHONE_MAP_CONSTRAINED_MEMORY_CLASS_MB = 128
private const val PHONE_MAP_CONSTRAINED_MAX_HEAP_BYTES = 160L * 1024L * 1024L

/**
 * Mapsforge pins the visible tiles in memory and evicts everything else beyond the first-level
 * capacity. Dense phone tiles (about 672-896 px) made the heap-fraction budget hold one screen or
 * less, so panning back or zooming out and in reread or re-rendered tiles. Regular-memory phones
 * keep at least this many screens, within [PHONE_MAP_SCREEN_FLOOR_CAP_BYTES] of tile pixels.
 */
private const val PHONE_MAP_SCREENS_RETAINED = 2
private const val PHONE_MAP_SCREEN_FLOOR_CAP_BYTES = 64L * 1024L * 1024L
private const val PHONE_MAP_MAX_PARENT_TILE_DEPTH = 4
private const val PHONE_FIRST_VISIBLE_TILE_COVERAGE_SAMPLE_INTERVAL_MS = 250L

internal data class PhoneMapsforgeTileCacheConfig(
    val firstLevelTiles: Int,
    val memoryBudgetBytes: Long,
    val constrainedMemory: Boolean,
    val tileSizePx: Int,
    val bytesPerPixel: Int,
    val tilesPerScreen: Int = 0,
) {
    val estimatedFirstLevelBitmapBytes: Long
        get() = phoneMapsforgeEstimatedFirstLevelBitmapBytes(tileSizePx, bytesPerPixel, firstLevelTiles)
}

internal fun phoneMapsforgeEstimatedFirstLevelBitmapBytes(
    tileSizePx: Int,
    bytesPerPixel: Int,
    firstLevelCapacity: Int,
): Long {
    require(tileSizePx > 0 && bytesPerPixel > 0 && firstLevelCapacity >= 0) {
        "Tile dimensions, pixel format, and capacity must be valid."
    }
    val tileBytes =
        Math.multiplyExact(
            Math.multiplyExact(tileSizePx.toLong(), tileSizePx.toLong()),
            bytesPerPixel.toLong(),
        )
    return Math.multiplyExact(tileBytes, firstLevelCapacity.toLong())
}

internal fun phoneMapsforgeTileCacheConfig(
    tileSize: Int,
    bytesPerPixel: Int,
    memoryClassMb: Int,
    maxHeapBytes: Long,
    tilesPerScreen: Int = 0,
): PhoneMapsforgeTileCacheConfig {
    require(tileSize > 0 && bytesPerPixel > 0) { "Tile and pixel sizes must be positive." }
    require(tilesPerScreen >= 0) { "Tiles per screen must not be negative." }
    val constrained =
        (memoryClassMb in 1..PHONE_MAP_CONSTRAINED_MEMORY_CLASS_MB) ||
            maxHeapBytes <= PHONE_MAP_CONSTRAINED_MAX_HEAP_BYTES
    val budget =
        min(
            (
                maxHeapBytes *
                    if (constrained) {
                        PHONE_MAP_CONSTRAINED_MEMORY_BUDGET_FRACTION
                    } else {
                        PHONE_MAP_MEMORY_BUDGET_FRACTION
                    }
            ).toLong(),
            if (constrained) {
                PHONE_MAP_CONSTRAINED_MEMORY_BUDGET_CAP_BYTES
            } else {
                PHONE_MAP_MEMORY_BUDGET_CAP_BYTES
            },
        )
    val maximum =
        if (constrained) PHONE_MAP_CONSTRAINED_CACHE_MAX_TILES else PHONE_MAP_CACHE_MAX_TILES
    val tileBytes = tileSize.toLong() * tileSize * bytesPerPixel
    require(tileBytes in 1..budget) { "A map tile must fit within the cache memory budget." }
    val heapTiles = budget / tileBytes
    // Constrained devices keep the heap-fraction budget only; the floor would outgrow it there.
    val screenFloorTiles =
        if (constrained) {
            0L
        } else {
            min(
                tilesPerScreen.toLong() * PHONE_MAP_SCREENS_RETAINED,
                PHONE_MAP_SCREEN_FLOOR_CAP_BYTES / tileBytes,
            )
        }
    val calculated = maxOf(heapTiles, screenFloorTiles).coerceAtMost(maximum.toLong()).toInt()
    return PhoneMapsforgeTileCacheConfig(
        firstLevelTiles = calculated,
        memoryBudgetBytes = maxOf(budget, screenFloorTiles * tileBytes),
        constrainedMemory = constrained,
        tileSizePx = tileSize,
        bytesPerPixel = bytesPerPixel,
        tilesPerScreen = tilesPerScreen,
    )
}

/** Reads disk-backed visible tiles even when the memory budget cannot retain the full working set. */
internal class PhoneMapsforgeTileCache(
    firstLevel: TileCache,
    secondLevel: TileCache,
    val tileSizePx: Int = 0,
    val bytesPerPixel: Int = 0,
    val configuredMemoryBudgetBytes: Long = 0L,
    private val bucket: PhoneMapsforgePersistentBucket? = null,
) : TwoLevelTileCache(firstLevel, secondLevel) {
    private val destroyed = AtomicBoolean(false)
    private val diskTileReader = bucket?.reader
    private val clockMs = bucket?.clockMs ?: { 0L }
    private val openedAtMs = clockMs()
    private val renderedTilesStored = AtomicInteger(0)
    private val diskFallbackReads = AtomicInteger(0)
    private val diskFallbackFailures = AtomicInteger(0)
    private val unreadableDiskKeys = ConcurrentHashMap.newKeySet<String>()

    val estimatedFirstLevelBitmapBytes: Long
        get() =
            if (tileSizePx > 0 && bytesPerPixel > 0) {
                phoneMapsforgeEstimatedFirstLevelBitmapBytes(tileSizePx, bytesPerPixel, capacityFirstLevel)
            } else {
                0L
            }

    val renderedTileCount: Int
        get() = renderedTilesStored.get()

    val stats: PhoneMapsforgeTileCacheStats
        get() =
            PhoneMapsforgeTileCacheStats(
                persistent = diskTileReader != null,
                renderedTilesStored = renderedTilesStored.get(),
                diskFallbackReads = diskFallbackReads.get(),
                diskFallbackFailures = diskFallbackFailures.get(),
                diskFallbackActive = isDiskFallbackActive(),
            )

    override fun containsKey(key: Job): Boolean = super.containsKey(key) || canReadFromDisk(key)

    override fun get(key: Job): TileBitmap? = super.get(key) ?: readFromDisk(key)

    override fun getImmediately(key: Job): TileBitmap? = get(key)

    /** Only render workers store tiles through this entry point; level promotions bypass it. */
    override fun put(
        key: Job,
        bitmap: TileBitmap,
    ) {
        super.put(key, bitmap)
        renderedTilesStored.incrementAndGet()
    }

    private fun isDiskFallbackActive(): Boolean {
        val windowMs = bucket?.fallbackWindowMs ?: return false
        return !destroyed.get() && clockMs() - openedAtMs < windowMs
    }

    private fun canReadFromDisk(key: Job): Boolean {
        val reader = diskTileReader ?: return false
        return isDiskFallbackActive() && key.key !in unreadableDiskKeys && reader.hasTile(key)
    }

    private fun readFromDisk(key: Job): TileBitmap? {
        val bitmap = if (canReadFromDisk(key)) decodeOrMarkUnreadable(key) else null
        if (bitmap != null) {
            // Same ownership as TwoLevelTileCache.get: the first level keeps one reference.
            firstLevelTileCache.put(key, bitmap)
            diskFallbackReads.incrementAndGet()
        }
        return bitmap
    }

    private fun decodeOrMarkUnreadable(key: Job): TileBitmap? =
        runCatching { diskTileReader?.read(key) }.getOrNull().also { bitmap ->
            if (bitmap == null) {
                // A partial or corrupt file must not block rendering of that tile.
                unreadableDiskKeys += key.key
                diskFallbackFailures.incrementAndGet()
            }
        }

    override fun destroy() {
        if (!destroyed.compareAndSet(false, true)) return
        try {
            super.destroy()
        } finally {
            bucket?.onReleased?.invoke()
        }
    }
}

internal fun phoneMapsforgeTileCacheId(
    identity: PhoneMapsforgeBaseLayerIdentity,
    role: PhoneOfflineMapRendererRole = PhoneOfflineMapRendererRole.BASE,
    renderSignature: String = "",
): String {
    val themeIdentity =
        buildString {
            append(identity.themeConfig.themeId)
            append(':')
            append(identity.themeConfig.styleId)
            identity.themeConfig.externalRevision?.let { append(':').append(it) }
            identity.themeConfig.enabledOverlayLayerIds?.let { overlayIds ->
                append(':')
                append(overlayIds.sorted().joinToString(","))
            }
            // Only other sizes change the key, so existing tiles at the default size stay valid.
            if (identity.themeConfig.labelScale != 1f) append(":labels=").append(identity.themeConfig.labelScale)
            if (renderSignature.isNotEmpty()) append('|').append(renderSignature)
        }
    val id =
        "$PHONE_MAP_TILE_CACHE_DIR_PREFIX${phoneMapsforgeIdentityHash(identity.mapIdentity)}-" +
            phoneMapsforgeIdentityHash(themeIdentity)
    return if (role == PhoneOfflineMapRendererRole.COMPARISON) "$id-comparison" else id
}

private fun phoneMapsforgeIdentityHash(value: String): String = value.hashCode().toUInt().toString(16)

internal enum class PhoneOfflineInitialCameraReason {
    CURRENT_VIEWPORT,
    MAP_METADATA,
    DEFAULT,
}

internal data class PhoneOfflineInitialCameraSelection(
    val camera: PhoneMapCameraSnapshot,
    val reason: PhoneOfflineInitialCameraReason,
    val zoomClamped: Boolean,
    val rendererZoom: Double = camera.zoom,
)

internal data class PhoneOfflineMapCameraContext(
    val bounds: BoundingBox,
    val mapStart: org.mapsforge.core.model.LatLong?,
    val mapStartZoom: Byte?,
    val zoomMin: Byte,
    val zoomMax: Byte,
)

internal fun phoneOfflineInitialCameraSelection(
    requested: PhoneMapCameraSnapshot,
    context: PhoneOfflineMapCameraContext,
    mapsforgeTileSizePx: Double = PHONE_MAPLIBRE_CAMERA_TILE_SIZE_PX,
    mapLibrePixelRatio: Double = 1.0,
): PhoneOfflineInitialCameraSelection {
    val rangeMin = minOf(context.zoomMin.toInt(), context.zoomMax.toInt())
    val rangeMax = maxOf(context.zoomMin.toInt(), context.zoomMax.toInt())
    if (context.bounds.contains(requested.latitude, requested.longitude)) {
        val requestedRendererZoom =
            requested.groundResolutionMetersPerPixel?.let { resolution ->
                phoneMapsforgeZoomForGroundResolution(
                    requested.latitude,
                    resolution,
                    mapsforgeTileSizePx,
                )
            } ?: phoneMapsforgeZoomForMapLibreZoom(
                requested.zoom,
                mapsforgeTileSizePx,
                mapLibrePixelRatio,
            )
        val rendererZoom = requestedRendererZoom.coerceIn(rangeMin.toDouble(), rangeMax.toDouble())
        val cameraZoom = requested.zoom.coerceIn(rangeMin.toDouble(), rangeMax.toDouble())
        return PhoneOfflineInitialCameraSelection(
            camera = requested.copy(zoom = cameraZoom),
            reason = PhoneOfflineInitialCameraReason.CURRENT_VIEWPORT,
            zoomClamped = rendererZoom != requestedRendererZoom,
            rendererZoom = rendererZoom,
        )
    }
    val hasMapStart = context.mapStart != null
    val start = context.mapStart ?: context.bounds.centerPoint
    val requestedZoom = context.mapStartZoom?.toInt() ?: PHONE_MAP_DEFAULT_ZOOM.toInt()
    val zoom = requestedZoom.coerceIn(rangeMin, rangeMax)
    return PhoneOfflineInitialCameraSelection(
        camera =
            PhoneMapCameraSnapshot(
                latitude = start.latitude,
                longitude = start.longitude,
                zoom = zoom.toDouble(),
            ),
        reason =
            if (hasMapStart) {
                PhoneOfflineInitialCameraReason.MAP_METADATA
            } else {
                PhoneOfflineInitialCameraReason.DEFAULT
            },
        zoomClamped = zoom != requestedZoom,
        rendererZoom = zoom.toDouble(),
    )
}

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

private data class PhoneFirstVisibleTileCallbacks(
    val onFirstDraw: (PhoneFirstVisibleTileRendererLayer) -> Unit,
    val onFirstVisibleTile: (PhoneFirstVisibleTileRendererLayer, PhoneFirstVisibleTileTiming) -> Unit,
    val onCoverageChanged: () -> Unit,
    val onViewportFilled: (PhoneFirstVisibleTileRendererLayer, Int, PhoneTileFillEvent) -> Unit,
    val onQueueReprioritized: (PhoneFirstVisibleTileRendererLayer, Int, Int, Int) -> Unit,
)

/** Debug-capture lifecycle events for one renderer's tile layers. */
private fun phoneFirstVisibleTileCallbacks(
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
        onQueueReprioritized = { layer, fromZoom, toZoom, pendingJobs ->
            PhoneOfflineMapRendererDiagnostics.recordLifecycleEvent(
                event = "tile_queue_reprioritized",
                detail =
                    "renderer=$rendererId layer=${System.identityHashCode(layer)} " +
                        "fromZoom=$fromZoom toZoom=$toZoom pendingJobs=$pendingJobs",
            )
        },
    )

/** Owns only the current Mapsforge base layer and its map-file/cache resources. */
@Suppress(
    "LargeClass",
    "TooManyFunctions", // Lifecycle ownership is intentionally explicit for Mapsforge resources.
    "LongParameterList", // The host passes each callback by name.
)
internal class PhoneMapsforgeRenderer(
    private val context: Context,
    private val mapView: MapView,
    private val role: PhoneOfflineMapRendererRole,
    private val onMapBoundsChanged: (BoundingBox?) -> Unit,
    private val onRendererFailure: (PhoneOfflineMapError) -> Unit,
    private val onRuntimeChanged: () -> Unit,
    private val canApplyBaseLayer: () -> Boolean = { true },
    private val baseLayerOpacity: () -> Float = { 1f },
) {
    private var rendererIdentity = PhoneOfflineMapRendererDiagnostics.registerRenderer(role)
    private val rendererId = rendererIdentity.rendererId
    private var currentIdentity: PhoneMapsforgeBaseLayerIdentity? = null
    private var requestedIdentity: PhoneMapsforgeBaseLayerIdentity? = null
    private var cacheReuseEventFor: PhoneMapsforgeBaseLayerIdentity? = null
    private var currentBase: PhoneMapsforgePreparedBaseLayer? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val preparationMutex = Mutex()
    private var baseLayerPreparation: CoroutineJob? = null
    private var requestedTerrainSettings = PhoneMapSettings()
    private var requestedTerrainDataVersion: Long = 0L
    private var requestedTerrainDataAvailable = false
    private var activeTerrainKey: String? = null
    private var hillshadeLayer: TileRendererLayer? = null
    private var hillshadeTileCache: TileCache? = null
    private var hillshadeMapFile: MapFile? = null
    private var hillsRenderConfig: HillsRenderConfig? = null
    private var reliefOverlayLayer: PhoneReliefOverlayLayer? = null
    private val elevationRepository = PhoneElevationRepository(context)
    private var destroyed = false

    val mapBounds: BoundingBox?
        get() = currentBase?.bounds

    val currentBaseLayer: TileRendererLayer?
        get() = currentBase?.layer

    val isBaseLayerReady: Boolean
        get() = currentBase != null && currentIdentity == requestedIdentity

    val isPreparingBaseLayer: Boolean
        get() = baseLayerPreparation?.isActive == true

    val mapZoomLevelMin: Byte?
        get() = currentBase?.mapFile?.mapFileInfo?.zoomLevelMin

    val mapZoomLevelMax: Byte?
        get() = currentBase?.mapFile?.mapFileInfo?.zoomLevelMax

    fun updateBaseLayer(
        map: PhoneOfflineMap,
        themeConfig: PhoneOfflineThemeConfig,
        initialCamera: PhoneMapCameraSnapshot,
    ) {
        if (destroyed) return
        val resolvedTheme = PhoneOfflineThemeCatalog.resolve(themeConfig)
        val desired = PhoneMapsforgeBaseLayerIdentity(map.rendererIdentity, resolvedTheme)
        if (requestedIdentity == desired) {
            if (currentIdentity == desired && cacheReuseEventFor != desired) {
                cacheReuseEventFor = desired
                PhoneOfflineMapRendererDiagnostics.recordLifecycleEvent(
                    event = "tile_cache_reused",
                    detail = "renderer=$rendererId cache=${currentBase?.cacheId ?: "none"}",
                )
            }
            return
        }
        cancelPendingBaseLayer()
        requestedIdentity = desired
        cacheReuseEventFor = null
        val change = phoneMapsforgeBaseLayerChange(currentIdentity, desired)
        if (change != PhoneMapsforgeBaseLayerChange.NONE) {
            val tileSizePx = mapView.model.displayModel.tileSize
            baseLayerPreparation =
                scope.launch {
                    preparationMutex.withLock {
                        prepareAndSwapBaseLayer(map, desired, initialCamera, change, tileSizePx)
                    }
                    onRuntimeChanged()
                }
        }
    }

    fun cancelPendingBaseLayer() {
        if (!isPreparingBaseLayer) return
        baseLayerPreparation?.cancel()
        baseLayerPreparation = null
        requestedIdentity = currentIdentity
    }

    /** Terrain is independent from the base layer and can be toggled without reopening the map. */
    @Suppress("ReturnCount") // Renderer state updates intentionally exit when no base layer is attached.
    fun updateTerrain(
        settings: PhoneMapSettings,
        dataVersion: Long,
        dataAvailable: Boolean,
    ) {
        if (destroyed) return
        requestedTerrainSettings = settings
        requestedTerrainDataAvailable = dataAvailable
        if (requestedTerrainDataVersion != dataVersion) {
            requestedTerrainDataVersion = dataVersion
            elevationRepository.invalidate()
        }
        val base = currentBase ?: return
        if (activeTerrainKey == terrainKey(base.sourceFile, settings, dataVersion, dataAvailable)) return
        PhoneMapLayerMutationCoordinator.mutateLayers(mapView, TERRAIN_LAYER_MUTATION_KEY) { layers ->
            if (!destroyed && currentBase === base) applyTerrainLayers(layers)
        }
    }

    fun destroy() {
        if (destroyed) return
        destroyed = true
        scope.cancel()
        PhoneMapLayerMutationCoordinator.mutateLayersImmediately(mapView) { layers ->
            clearCurrentBaseLayer(layers, reason = "renderer_destroyed")
        }
        PhoneOfflineMapRendererDiagnostics.recordLifecycleEvent(
            event = "renderer_destroyed",
            detail = "renderer=$rendererId mapView=${System.identityHashCode(mapView)}",
        )
        PhoneOfflineMapRendererDiagnostics.markDisposed(rendererIdentity)
        onRuntimeChanged()
    }

    fun runtimeSnapshot(): PhoneMapsforgeRendererRuntimeSnapshot =
        PhoneMapsforgeRendererRuntimeSnapshot(
            role = rendererIdentity.role,
            rendererId = rendererId,
            generation = rendererIdentity.generation,
            offlineMapId = rendererIdentity.offlineMapId,
            layerId = currentBase?.layer?.let(System::identityHashCode),
            cacheId = currentBase?.cacheId,
            tileSizePx = (currentBase?.cache as? PhoneMapsforgeTileCache)?.tileSizePx?.takeIf { it > 0 },
            firstLevelCacheCapacity = (currentBase?.cache as? PhoneMapsforgeTileCache)?.capacityFirstLevel,
            estimatedFirstLevelBitmapBytes =
                (currentBase?.cache as? PhoneMapsforgeTileCache)
                    ?.estimatedFirstLevelBitmapBytes
                    ?.takeIf { it > 0L },
            configuredCacheMemoryBudgetBytes =
                (currentBase?.cache as? PhoneMapsforgeTileCache)
                    ?.configuredMemoryBudgetBytes
                    ?.takeIf { it > 0L },
            mapBounds = currentBase?.bounds,
            tileCacheStats = cacheStats(),
            coverage = currentBase?.layer?.latestCoverage ?: PhoneFirstVisibleTileCoverage(),
            tileLayerDrawObserved = currentBase?.layer?.hasDrawObserved == true,
            firstVisibleBaseTileObserved = currentBase?.layer?.hasFirstVisibleBaseTileObserved == true,
        )

    @Suppress("TooGenericExceptionCaught") // Mapsforge constructors expose unchecked failures.
    private suspend fun prepareAndSwapBaseLayer(
        map: PhoneOfflineMap,
        identity: PhoneMapsforgeBaseLayerIdentity,
        initialCamera: PhoneMapCameraSnapshot,
        change: PhoneMapsforgeBaseLayerChange,
        tileSizePx: Int,
    ) {
        rendererIdentity =
            PhoneOfflineMapRendererDiagnostics.beginGeneration(
                previous = rendererIdentity,
                offlineMapId = map.opaqueDiagnosticId(),
            )
        val trace = PhoneOfflineMapRendererTrace(rendererIdentity, identity.themeConfig)
        trace.complete(PhoneOfflineMapRendererStage.MAP_SELECTED)
        if (mapView.isAttachedToWindow) trace.viewAttached()
        var unclaimed: PhoneMapsforgeBaseResources? = null
        try {
            val resources =
                withContext(Dispatchers.IO) {
                    prepareBaseResources(map, identity, tileSizePx, trace).also { unclaimed = it }
                }
            mutateBaseLayerWhenIdle { layers ->
                clearCurrentBaseLayer(layers, reason = change.name.lowercase())
                val camera = configureMapFile(resources.mapFile, initialCamera, change, trace)
                trace.tileCacheCreated()
                trace.complete(PhoneOfflineMapRendererStage.TILE_CACHE_CREATE)
                val layer = createTileLayer(resources, identity.themeConfig, trace)
                val base =
                    PhoneMapsforgePreparedBaseLayer(
                        resources.sourceFile,
                        resources.mapFile,
                        resources.cache,
                        resources.cacheId,
                        layer,
                        camera.bounds,
                    )
                unclaimed = null
                attachBaseLayer(layers, base, identity, trace)
                if (change == PhoneMapsforgeBaseLayerChange.MAP_SWAP) {
                    PhoneOfflineMapRendererDiagnostics.recordLifecycleEvent(
                        event = "map_switched",
                        detail =
                            "role=${role.name.lowercase()} renderer=$rendererId " +
                                "generation=${trace.generation} offlineMap=${trace.offlineMapId}",
                    )
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            mutateBaseLayerWhenIdle { layers -> onBaseLayerFailure(layers, trace, error) }
        } finally {
            // Cancellation can win after IO finishes or while the gesture queue holds the swap.
            unclaimed?.let { resources ->
                withContext(NonCancellable + Dispatchers.IO) { resources.release() }
            }
        }
    }

    private suspend fun mutateBaseLayerWhenIdle(mutation: (Layers) -> Unit) {
        suspendCancellableCoroutine { continuation ->
            PhoneMapLayerMutationCoordinator.mutateLayers(mapView, BASE_LAYER_MUTATION_KEY) { layers ->
                if (!continuation.isActive) return@mutateLayers
                continuation.resumeWith(
                    runCatching {
                        if (canApplyBaseLayer()) {
                            mutation(layers)
                        } else {
                            // The surface retries pending state once the view is ready again.
                            requestedIdentity = currentIdentity
                        }
                    },
                )
            }
        }
    }

    @Suppress("TooGenericExceptionCaught") // Release partially opened Mapsforge resources on any failure.
    private fun prepareBaseResources(
        map: PhoneOfflineMap,
        identity: PhoneMapsforgeBaseLayerIdentity,
        tileSizePx: Int,
        trace: PhoneOfflineMapRendererTrace,
    ): PhoneMapsforgeBaseResources {
        trace.begin(PhoneOfflineMapRendererStage.MAPFILE_OPEN)
        check(isPhoneOfflineMapCandidate(map.file)) { "Selected map is unavailable." }
        val mapFile = MapFile(map.file)
        var cache: TileCache? = null
        try {
            trace.begin(PhoneOfflineMapRendererStage.TILE_CACHE_CREATE)
            val cacheId =
                phoneMapsforgeTileCacheId(
                    identity = identity,
                    role = role,
                    renderSignature =
                        phoneMapsforgeTileRenderSignature(
                            tileSizePx = tileSizePx,
                            appVersionCode = BuildConfig.VERSION_CODE,
                        ),
                )
            cache = createTileCache(cacheId, tileSizePx)
            trace.begin(PhoneOfflineMapRendererStage.THEME_CREATE)
            val theme =
                PhoneOfflineThemeCatalog.renderTheme(
                    config = identity.themeConfig,
                    context = context,
                    onResourceProviderFailure = trace::resourceProviderFailed,
                )
            return PhoneMapsforgeBaseResources(map.file, mapFile, cache, cacheId, theme)
        } catch (error: Exception) {
            runCatching { mapFile.close() }
            runCatching { cache?.destroy() }
            throw error
        }
    }

    private fun configureMapFile(
        mapFile: MapFile,
        initialCamera: PhoneMapCameraSnapshot,
        change: PhoneMapsforgeBaseLayerChange,
        trace: PhoneOfflineMapRendererTrace,
    ): PhoneOfflineMapCameraContext {
        val bounds = mapFile.boundingBox()
        val cameraContext =
            PhoneOfflineMapCameraContext(
                bounds = bounds,
                mapStart = mapFile.startPosition(),
                mapStartZoom = mapFile.startZoomLevel(),
                zoomMin = mapFile.mapFileInfo.zoomLevelMin,
                zoomMax = mapFile.mapFileInfo.zoomLevelMax,
            )
        val model = mapView.model
        val mapsforgeTileSizePx = model.displayModel.tileSize.toDouble()
        val resources = context.resources
        val mapLibrePixelRatio = resources.displayMetrics.density.toDouble()
        val camera =
            phoneOfflineInitialCameraSelection(
                requested = initialCamera,
                context = cameraContext,
                mapsforgeTileSizePx = mapsforgeTileSizePx,
                mapLibrePixelRatio = mapLibrePixelRatio,
            )
        trace.begin(PhoneOfflineMapRendererStage.MAPFILE_OPEN)
        trace.mapFileOpened(
            boundsAvailable = true,
            cameraInsideBounds = camera.reason == PhoneOfflineInitialCameraReason.CURRENT_VIEWPORT,
            initialZoom = camera.camera.zoom.toInt(),
            initialZoomSource = camera.reason,
            zoomClamped = camera.zoomClamped,
        )
        trace.complete(PhoneOfflineMapRendererStage.MAPFILE_OPEN)
        PhoneOfflineMapRendererDiagnostics.recordLifecycleEvent(
            event = "mapfile_opened",
            detail =
                "role=${trace.role.name.lowercase()} renderer=${trace.rendererId} " +
                    "generation=${trace.generation} offlineMap=${trace.offlineMapId} " +
                    "initialZoom=${camera.camera.zoom.toInt()} " +
                    "reason=${camera.reason} clamped=${camera.zoomClamped}",
        )
        if (change == PhoneMapsforgeBaseLayerChange.MAP_SWAP) {
            model.mapViewPosition.setZoomLevelRange(
                mapFile.mapFileInfo.zoomLevelMin,
                mapFile.mapFileInfo.zoomLevelMax,
            )
            val mapViewPosition = model.mapViewPosition
            mapViewPosition.setMapPosition(
                MapPosition(
                    LatLong(camera.camera.latitude, camera.camera.longitude),
                    camera.rendererZoom,
                    // Keep the shown bearing; the surface applies a new one once the layer is attached.
                    mapView.mapRotation,
                ),
                false,
            )
        }
        return cameraContext
    }

    private fun createTileLayer(
        resources: PhoneMapsforgeBaseResources,
        themeConfig: PhoneOfflineThemeConfig,
        trace: PhoneOfflineMapRendererTrace,
    ): PhoneFirstVisibleTileRendererLayer {
        val renderTheme = resources.theme
        trace.themeCreated(themeConfig, renderTheme.fallbackUsed)
        trace.complete(PhoneOfflineMapRendererStage.THEME_CREATE)
        trace.begin(PhoneOfflineMapRendererStage.TILE_LAYER_CREATE)
        return PhoneFirstVisibleTileRendererLayer(
            cache = resources.cache,
            mapDataStore = resources.mapFile,
            mapViewPosition = mapView.model.mapViewPosition,
            graphicFactory = AndroidGraphicFactory.INSTANCE,
            callbacks = phoneFirstVisibleTileCallbacks(rendererId, onRuntimeChanged, ::cacheStats),
        ).apply {
            setXmlRenderTheme(renderTheme.theme)
            setTextScale(themeConfig.labelScale)
            trace.complete(PhoneOfflineMapRendererStage.TILE_LAYER_CREATE)
            trace.themeApplied(renderTheme.fallbackUsed)
            trace.complete(PhoneOfflineMapRendererStage.THEME_APPLY)
        }
    }

    private fun cacheStats(): PhoneMapsforgeTileCacheStats? = (currentBase?.cache as? PhoneMapsforgeTileCache)?.stats

    // A failed attachment must release the prepared Mapsforge resources as one unit.
    @Suppress("TooGenericExceptionCaught")
    private fun attachBaseLayer(
        layers: Layers,
        prepared: PhoneMapsforgePreparedBaseLayer,
        identity: PhoneMapsforgeBaseLayerIdentity,
        trace: PhoneOfflineMapRendererTrace,
    ) {
        try {
            PhoneOfflineMapRendererDiagnostics.recordLifecycleEvent(
                event = "base_layer_created",
                detail =
                    "renderer=$rendererId layer=${System.identityHashCode(prepared.layer)} " +
                        "cache=${prepared.cacheId}",
            )
            // Before attaching, so no frame shows the new map at full strength.
            prepared.layer.alpha = baseLayerOpacity()
            layers.add(0, prepared.layer)
            currentIdentity = identity
            currentBase = prepared
            onMapBoundsChanged(prepared.bounds)
            trace.tileLayerAttached()
            trace.complete(PhoneOfflineMapRendererStage.LAYER_ATTACH)
            PhoneOfflineMapRendererDiagnostics.recordLifecycleEvent(
                event = "base_layer_attached",
                detail = "renderer=$rendererId layer=${System.identityHashCode(prepared.layer)}",
            )
            forceRedraw()
            trace.firstCameraPublished(true)
            trace.complete(PhoneOfflineMapRendererStage.FIRST_CAMERA)
            PhoneOfflineMapRendererDiagnostics.record(trace.ready())
            PhoneOfflineMapRendererDiagnostics.recordLifecycleEvent(
                event = "renderer_ready",
                detail = "renderer=$rendererId mapView=${System.identityHashCode(mapView)}",
            )
            onRuntimeChanged()
        } catch (error: Exception) {
            layers.remove(prepared.layer)
            currentBase = null
            prepared.release()
            throw error
        }
    }

    private fun onBaseLayerFailure(
        layers: Layers,
        trace: PhoneOfflineMapRendererTrace,
        error: Exception,
    ) {
        clearCurrentBaseLayer(layers, reason = "load_failure")
        PhoneOfflineMapRendererDiagnostics.record(trace.failed(error))
        onRendererFailure(PhoneOfflineMapError.INVALID)
        onRuntimeChanged()
    }

    internal fun createTileCache(
        cacheId: String,
        tileSizePx: Int = mapView.model.displayModel.tileSize,
    ): TileCache {
        val bytesPerPixel =
            if (AndroidGraphicFactory.INSTANCE.nonTransparentBitmapConfig == Bitmap.Config.RGB_565) 2 else 4
        val config =
            phoneMapsforgeTileCacheConfig(
                tileSize = tileSizePx,
                bytesPerPixel = bytesPerPixel,
                memoryClassMb = context.getSystemService(ActivityManager::class.java)?.memoryClass ?: 0,
                maxHeapBytes = Runtime.getRuntime().maxMemory(),
                tilesPerScreen = context.displayTilesPerScreen(tileSizePx),
            )
        val appContext = context.applicationContext
        val cacheRoots = listOfNotNull(appContext.externalCacheDir, appContext.cacheDir)
        // Persistent buckets let a recreated surface reuse rendered tiles instead of re-rendering them.
        val (cache, bucketDir) = openRetainedTwoLevelTileCache(appContext, cacheId, config, cacheRoots)
        val drawableCache =
            PhoneMapsforgeTileCache(
                cache.firstLevelTileCache,
                cache.secondLevelTileCache,
                tileSizePx = config.tileSizePx,
                bytesPerPixel = config.bytesPerPixel,
                configuredMemoryBudgetBytes = config.memoryBudgetBytes,
                bucket =
                    PhoneMapsforgePersistentBucket(
                        reader = PhoneMapsforgeFileDiskTileReader(bucketDir, AndroidGraphicFactory.INSTANCE),
                        onReleased = { PhoneMapsforgeTileCacheRetention.release(cacheId) },
                    ),
            )
        PhoneOfflineMapRendererDiagnostics.recordLifecycleEvent(
            event = "tile_cache_created",
            detail =
                "renderer=$rendererId cache=$cacheId tiles=${drawableCache.capacityFirstLevel} " +
                    "tilesPerScreen=${config.tilesPerScreen} " +
                    "constrained=${config.constrainedMemory} persistent=true " +
                    "diskFallbackMs=$PHONE_MAP_DISK_INDEX_FALLBACK_MS",
        )
        PhoneMapsforgeTileCacheRetention.scheduleCleanupOnce(cacheRoots) { result ->
            PhoneOfflineMapRendererDiagnostics.recordLifecycleEvent(
                event = "tile_cache_retention",
                detail =
                    "bucketsBefore=${result.bucketsBefore} bytesBefore=${result.bytesBefore} " +
                        "deletedBuckets=${result.deletedBuckets} bytesAfter=${result.bytesAfter}",
            )
        }
        return drawableCache
    }

    private fun clearCurrentBaseLayer(
        layers: Layers,
        reason: String,
    ) {
        clearTerrainLayers(layers, reason)
        val previousBase = currentBase
        if (previousBase != null) {
            layers.remove(previousBase.layer)
            previousBase.release()
            PhoneOfflineMapRendererDiagnostics.recordLifecycleEvent(
                event = "base_layer_removed",
                detail = "renderer=$rendererId reason=$reason",
            )
        }
        currentIdentity = null
        currentBase = null
        onMapBoundsChanged(null)
    }

    private fun forceRedraw() {
        PhoneMapLayerMutationCoordinator.redrawLayersSafely(mapView)
        PhoneOfflineMapRendererDiagnostics.recordLifecycleEvent(
            event = "redraw_requested",
            detail = "renderer=$rendererId",
        )
    }

    private fun terrainKey(
        sourceFile: File,
        settings: PhoneMapSettings,
        dataVersion: Long,
        dataAvailable: Boolean,
    ): String =
        "${sourceFile.absolutePath}|$dataVersion|$dataAvailable|" +
            "${settings.hillShadingEnabled}|${settings.reliefOverlayEnabled}|" +
            settings.reliefOverlayOpacityPercent

    @Suppress("LongMethod", "ReturnCount", "TooGenericExceptionCaught")
    private fun applyTerrainLayers(layers: Layers) {
        val base = currentBase ?: return
        val desiredKey =
            terrainKey(
                base.sourceFile,
                requestedTerrainSettings,
                requestedTerrainDataVersion,
                requestedTerrainDataAvailable,
            )
        if (activeTerrainKey == desiredKey) return
        clearTerrainLayers(layers, reason = "replace")
        activeTerrainKey = desiredKey
        if (!requestedTerrainSettings.hillShadingEnabled && !requestedTerrainSettings.reliefOverlayEnabled) return
        if (!requestedTerrainDataAvailable) {
            PhoneOfflineMapRendererDiagnostics.recordLifecycleEvent(
                event = "terrain_unavailable",
                detail = "renderer=$rendererId reason=missing_dem",
            )
            return
        }

        if (requestedTerrainSettings.hillShadingEnabled) {
            var terrainMapFile: MapFile? = null
            var terrainCache: TileCache? = null
            var terrainConfig: HillsRenderConfig? = null
            try {
                val demRoots = PhoneElevationStore(context).readDirectories()
                val requiredDemTileIds = phoneDemTileIdsForBounds(base.bounds).toSet()
                val demFolder =
                    PhoneMapsforgeDemFolder(
                        demRoots,
                        requiredDemTileIds,
                        File(context.cacheDir, PHONE_DEM_UNPACKED_DIRECTORY),
                    )
                val availableDemFiles = demFolder.files().toList()
                PhoneOfflineMapRendererDiagnostics.recordLifecycleEvent(
                    event = "hillshade_dem_indexed",
                    detail =
                        "renderer=$rendererId required=${requiredDemTileIds.size} " +
                            "available=${availableDemFiles.size}",
                )
                if (availableDemFiles.isEmpty()) {
                    PhoneOfflineMapRendererDiagnostics.recordLifecycleEvent(
                        event = "hillshade_unavailable",
                        detail = "renderer=$rendererId reason=no_dem_for_map",
                    )
                    return
                }
                val algorithm =
                    AdaptiveClasyHillShading(
                        AClasyHillShading
                            .ClasyParams()
                            .setReadingThreadsCount(1)
                            .setComputingThreadsCount(1)
                            .setPreprocess(false),
                        false,
                    ).setAdaptiveZoomEnabled(true)
                        .setCustomQualityScale(0.5)
                        .setZoomMinOverride(10)
                terrainConfig =
                    HillsRenderConfig(
                        MemoryCachingHgtReaderTileSource(
                            demFolder,
                            algorithm,
                            AndroidGraphicFactory.INSTANCE,
                        ),
                    ).setMagnitudeScaleFactor(1f).setExternal(true).indexOnThread()
                terrainMapFile = MapFile(base.sourceFile)
                val cacheId =
                    "phone-hillshade-${phoneMapsforgeIdentityHash(
                        "${base.sourceFile.absolutePath}|${requestedTerrainSettings.demSource.id}|" +
                            "$requestedTerrainDataVersion|${availableDemFiles.joinToString { it.name }}",
                    )}"
                terrainCache =
                    AndroidUtil.createExternalStorageTileCache(
                        context,
                        cacheId,
                        16,
                        mapView.model.displayModel.tileSize,
                        true,
                    )
                val layer =
                    TileRendererLayer(
                        terrainCache,
                        terrainMapFile,
                        mapView.model.mapViewPosition,
                        true,
                        false,
                        false,
                        AndroidGraphicFactory.INSTANCE,
                        terrainConfig,
                    ).apply {
                        setXmlRenderTheme(MapsforgeThemes.HILLSHADING)
                        setCacheZoomPlus(0)
                        setCacheZoomMinus(0)
                        setCacheTileMargin(0)
                    }
                layers.add(1.coerceAtMost(layers.size()), layer)
                hillshadeLayer = layer
                hillshadeTileCache = terrainCache
                hillshadeMapFile = terrainMapFile
                hillsRenderConfig = terrainConfig
                terrainCache = null
                terrainMapFile = null
                terrainConfig = null
                PhoneOfflineMapRendererDiagnostics.recordLifecycleEvent(
                    event = "hillshade_layer_attached",
                    detail = "renderer=$rendererId",
                )
            } catch (error: Exception) {
                PhoneOfflineMapRendererDiagnostics.recordLifecycleEvent(
                    event = "hillshade_layer_failed",
                    detail = "renderer=$rendererId error=${error.javaClass.simpleName}",
                )
                runCatching { terrainMapFile?.close() }
                runCatching { terrainCache?.destroy() }
                runCatching { terrainConfig?.interruptAndDestroy() }
            }
        }
        if (requestedTerrainSettings.reliefOverlayEnabled) {
            runCatching {
                PhoneReliefOverlayLayer(
                    elevation = elevationRepository,
                    opacityPercent = requestedTerrainSettings.reliefOverlayOpacityPercent,
                ).also { layer ->
                    val terrainIndex =
                        hillshadeLayer?.let(layers::indexOf)
                            ?: currentBase?.layer?.let(layers::indexOf)
                            ?: -1
                    val belowOverlays = terrainIndex + 1
                    layers.add(belowOverlays.coerceIn(0, layers.size()), layer)
                    reliefOverlayLayer = layer
                }
                PhoneOfflineMapRendererDiagnostics.recordLifecycleEvent(
                    event = "relief_overlay_attached",
                    detail = "renderer=$rendererId",
                )
            }.onFailure { error ->
                PhoneOfflineMapRendererDiagnostics.recordLifecycleEvent(
                    event = "relief_overlay_failed",
                    detail = "renderer=$rendererId error=${error.javaClass.simpleName}",
                )
            }
        }
        PhoneMapLayerMutationCoordinator.redrawLayersSafely(mapView)
    }

    private fun clearTerrainLayers(
        layers: Layers,
        reason: String,
    ) {
        reliefOverlayLayer?.let { layer ->
            layers.remove(layer)
            runCatching { layer.onDestroy() }
        }
        reliefOverlayLayer = null
        hillshadeLayer?.let { layer ->
            layers.remove(layer)
            runCatching { layer.onDestroy() }
        }
        hillshadeLayer = null
        hillshadeTileCache?.let { cache -> runCatching { cache.destroy() } }
        hillshadeTileCache = null
        hillshadeMapFile?.let { mapFile -> runCatching { mapFile.close() } }
        hillshadeMapFile = null
        hillsRenderConfig?.let { config -> runCatching { config.interruptAndDestroy() } }
        hillsRenderConfig = null
        if (activeTerrainKey != null) {
            PhoneOfflineMapRendererDiagnostics.recordLifecycleEvent(
                event = "terrain_layers_removed",
                detail = "renderer=$rendererId reason=$reason",
            )
        }
        activeTerrainKey = null
    }

    private companion object {
        const val BASE_LAYER_MUTATION_KEY = "phone_mapsforge_base_layer"
        const val TERRAIN_LAYER_MUTATION_KEY = "phone_mapsforge_terrain"
    }
}

internal data class PhoneMapsforgeRendererRuntimeSnapshot(
    val role: PhoneOfflineMapRendererRole,
    val rendererId: Long,
    val generation: Long,
    val offlineMapId: String?,
    val layerId: Int?,
    val cacheId: String?,
    val tileSizePx: Int?,
    val firstLevelCacheCapacity: Int?,
    val estimatedFirstLevelBitmapBytes: Long?,
    val configuredCacheMemoryBudgetBytes: Long?,
    val mapBounds: BoundingBox?,
    val tileCacheStats: PhoneMapsforgeTileCacheStats? = null,
    val coverage: PhoneFirstVisibleTileCoverage,
    val tileLayerDrawObserved: Boolean,
    val firstVisibleBaseTileObserved: Boolean,
) {
    fun layerPresentIn(layers: Iterable<Layer>): Boolean {
        val expectedLayerId = layerId ?: return false
        return layers.any { System.identityHashCode(it) == expectedLayerId }
    }
}

private data class PhoneMapsforgeBaseResources(
    val sourceFile: File,
    val mapFile: MapFile,
    val cache: TileCache,
    val cacheId: String,
    val theme: PhoneOfflineRenderTheme,
) {
    fun release() {
        runCatching { mapFile.close() }
        runCatching { cache.destroy() }
    }
}

private data class PhoneMapsforgePreparedBaseLayer(
    val sourceFile: File,
    val mapFile: MapFile,
    val cache: TileCache,
    val cacheId: String,
    val layer: PhoneFirstVisibleTileRendererLayer,
    val bounds: BoundingBox,
) {
    private val releaseOnce = PhoneMapsforgeReleaseOnce()

    fun release() {
        releaseOnce.release {
            val layerDestroyed = runCatching { layer.onDestroy() }.isSuccess
            if (!layerDestroyed) runCatching { mapFile.close() }
            runCatching { cache.destroy() }
        }
    }
}

/** Phone adaptation of Wear's first-visible renderer seam, without Wear telemetry dependencies. */
private class PhoneFirstVisibleTileRendererLayer(
    private val cache: TileCache,
    mapDataStore: MapFile,
    mapViewPosition: MapViewPosition,
    graphicFactory: GraphicFactory,
    private val callbacks: PhoneFirstVisibleTileCallbacks,
) : TileRendererLayer(
        cache,
        mapDataStore,
        mapViewPosition,
        false,
        true,
        false,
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

    @Volatile
    var latestCoverage: PhoneFirstVisibleTileCoverage = PhoneFirstVisibleTileCoverage()
        private set

    val hasDrawObserved: Boolean
        get() = drawObserved.get()

    val hasFirstVisibleBaseTileObserved: Boolean
        get() = firstVisibleTileObserved.get()

    override fun draw(
        boundingBox: BoundingBox,
        zoomLevel: Byte,
        canvas: Canvas,
        topLeftPoint: Point,
        rotation: Rotation,
    ) {
        val firstDraw = drawObserved.compareAndSet(false, true)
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
        if (refreshPhoneMapTileJobPriorities(queue)) {
            callbacks.onQueueReprioritized(this, previousZoom.toInt(), zoomLevel.toInt(), pendingJobs)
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

internal fun PhoneMapCameraSnapshot.toRendererMapPosition(
    mapsforgeTileSizePx: Double = PHONE_MAPLIBRE_CAMERA_TILE_SIZE_PX,
    mapLibrePixelRatio: Double = 1.0,
    rotation: Rotation = Rotation.NULL_ROTATION,
): MapPosition {
    val mapsforgeZoom =
        groundResolutionMetersPerPixel?.let { resolution ->
            phoneMapsforgeZoomForGroundResolution(latitude, resolution, mapsforgeTileSizePx)
        } ?: phoneMapsforgeZoomForMapLibreZoom(zoom, mapsforgeTileSizePx, mapLibrePixelRatio)
    return MapPosition(
        LatLong(latitude, longitude),
        mapsforgeZoom.coerceIn(0.0, Byte.MAX_VALUE.toDouble()),
        rotation,
    )
}
