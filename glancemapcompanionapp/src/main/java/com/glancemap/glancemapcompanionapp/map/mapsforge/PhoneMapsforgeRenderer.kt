package com.glancemap.glancemapcompanionapp.map.mapsforge

import android.content.Context
import android.graphics.Bitmap
import com.glancemap.glancemapcompanionapp.BuildConfig
import com.glancemap.glancemapcompanionapp.map.layers.PhoneMapLayerMutationCoordinator
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapCameraSnapshot
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMap
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMapError
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMapRendererDiagnostics
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMapRendererRole
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMapRendererStage
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMapRendererTrace
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineRenderTheme
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineThemeCatalog
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineThemeConfig
import com.glancemap.glancemapcompanionapp.map.offline.isPhoneOfflineMapCandidate
import com.glancemap.glancemapcompanionapp.map.offline.opaqueDiagnosticId
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapSettings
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
import org.mapsforge.core.model.BoundingBox
import org.mapsforge.core.model.LatLong
import org.mapsforge.core.model.MapPosition
import org.mapsforge.map.android.graphics.AndroidGraphicFactory
import org.mapsforge.map.android.view.MapView
import org.mapsforge.map.layer.Layer
import org.mapsforge.map.layer.Layers
import org.mapsforge.map.layer.cache.TileCache
import org.mapsforge.map.layer.labels.LabelLayer
import org.mapsforge.map.layer.renderer.TileRendererLayer
import org.mapsforge.map.reader.MapFile
import java.io.File
import kotlinx.coroutines.Job as CoroutineJob

/** Owns only the current Mapsforge base layer and its map-file/cache resources. */
@Suppress(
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
    private val terrain = PhoneMapsforgeTerrainLayers(context, mapView, rendererId)
    private val blankBase = PhoneMapsforgeBlankBase(mapView)
    private var destroyed = false

    val mapBounds: BoundingBox?
        get() = currentBase?.bounds ?: blankBase.bounds

    val currentBaseLayer: TileRendererLayer?
        get() = currentBase?.layer

    /** The layer GPX tracks go above: the map's upright-name layer or tile layer, or No map's empty layer. */
    val overlayBaseLayer: Layer?
        get() = currentBase?.let { it.labelLayer ?: it.layer } ?: blankBase.layer

    /** Tells the base layer the map stopped rendering, so its fill timing does not span the pause. */
    fun onRenderPaused() {
        currentBase?.layer?.onRenderPaused()
    }

    val isBaseLayerReady: Boolean
        get() = (currentBase != null || blankBase.isAttached) && currentIdentity == requestedIdentity

    val isPreparingBaseLayer: Boolean
        get() = baseLayerPreparation?.isActive == true

    val mapZoomLevelMin: Byte?
        get() = currentBase?.mapFile?.mapFileInfo?.zoomLevelMin ?: blankBase.zoomMin

    val mapZoomLevelMax: Byte?
        get() = currentBase?.mapFile?.mapFileInfo?.zoomLevelMax ?: blankBase.zoomMax

    /** A null [map] is No map: an empty base on black, attached through the same queue as a map swap. */
    fun updateBaseLayer(
        map: PhoneOfflineMap?,
        themeConfig: PhoneOfflineThemeConfig,
        initialCamera: PhoneMapCameraSnapshot,
    ) {
        if (destroyed) return
        val resolvedTheme = PhoneOfflineThemeCatalog.resolve(themeConfig)
        val desired =
            map?.let { PhoneMapsforgeBaseLayerIdentity(it.rendererIdentity, resolvedTheme) }
                ?: PHONE_MAPSFORGE_NO_MAP_IDENTITY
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
                        if (map != null) {
                            prepareAndSwapBaseLayer(map, desired, initialCamera, change, tileSizePx)
                        } else {
                            mutateBaseLayerWhenIdle { layers ->
                                clearCurrentBaseLayer(layers, reason = "no_map")
                                blankBase.attach(layers, initialCamera)
                                currentIdentity = desired
                                onMapBoundsChanged(blankBase.bounds)
                                forceRedraw()
                            }
                        }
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
        terrain.request(settings, dataVersion, dataAvailable)
        val base =
            currentBase?.let { PhoneMapsforgeTerrainBase(it.sourceFile, it.bounds, it.layer) }
                ?: blankBase.terrainBase
                ?: return
        if (terrain.isApplied(base.sourceFile)) return
        PhoneMapLayerMutationCoordinator.mutateLayers(mapView, TERRAIN_LAYER_MUTATION_KEY) { layers ->
            if (!destroyed && (currentBase?.layer ?: blankBase.layer) === base.baseLayer) terrain.apply(layers, base)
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
                val labelPlacement = phoneMapsforgeLabelPlacement(identity.themeConfig)
                val layer = createTileLayer(resources, identity.themeConfig, labelPlacement, trace)
                val base =
                    PhoneMapsforgePreparedBaseLayer(
                        resources.sourceFile,
                        resources.mapFile,
                        resources.cache,
                        resources.cacheId,
                        layer,
                        camera.bounds,
                        phoneMapsforgeLabelLayer(layer, labelPlacement),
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
        val mapFile = PhoneMapsforgeTileMapFile(map.file)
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
            cache = createTileCache(cacheId, tileSizePx, mapFile)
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
        labelPlacement: PhoneMapsforgeLabelPlacement,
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
            labelPlacement = labelPlacement,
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
                        "cache=${prepared.cacheId} uprightLabels=${prepared.labelLayer != null}",
            )
            // Before attaching, so no frame shows the new map at full strength.
            prepared.layer.alpha = baseLayerOpacity()
            layers.add(0, prepared.layer)
            layers.addPhoneMapsforgeLabelLayer(prepared.layer, prepared.labelLayer)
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
            prepared.labelLayer?.let(layers::remove)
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
        mapFile: PhoneMapsforgeTileMapFile? = null,
    ): TileCache {
        val bytesPerPixel =
            if (AndroidGraphicFactory.INSTANCE.nonTransparentBitmapConfig == Bitmap.Config.RGB_565) 2 else 4
        val config =
            phoneMapsforgeTileCacheConfig(
                tileSize = tileSizePx,
                bytesPerPixel = bytesPerPixel,
                memory = context.phoneMapsforgeDeviceMemory(),
                tilesPerScreen = context.displayTilesPerScreen(tileSizePx),
            )
        val appContext = context.applicationContext
        val cacheRoots = listOfNotNull(appContext.externalCacheDir, appContext.cacheDir)
        // Persistent buckets let a recreated surface reuse rendered tiles instead of re-rendering them.
        val (cache, bucketDir) =
            openRetainedTwoLevelTileCache(appContext, cacheId, config, cacheRoots) { mapFile?.outline?.outlineZoom() }
        var memoryPressure: PhoneMapsforgeTileCacheMemoryPressure? = null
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
                        onReleased = {
                            memoryPressure?.unregister()
                            PhoneMapsforgeTileCacheRetention.release(cacheId)
                        },
                        takeReadFailure = { mapFile?.takeReadFailure() == true },
                    ),
            )
        memoryPressure =
            drawableCache.shrinkOnMemoryPressure(appContext, config.pressureFirstLevelTiles) { from, to, reason ->
                PhoneOfflineMapRendererDiagnostics.recordLifecycleEvent(
                    event = "tile_cache_shrunk",
                    detail = "renderer=$rendererId cache=$cacheId fromTiles=$from toTiles=$to reason=$reason",
                )
            }
        PhoneOfflineMapRendererDiagnostics.recordLifecycleEvent(
            event = "tile_cache_created",
            detail =
                "renderer=$rendererId cache=$cacheId tiles=${drawableCache.capacityFirstLevel} " +
                    "tilesPerScreen=${config.tilesPerScreen} pressureTiles=${config.pressureFirstLevelTiles} " +
                    "totalRamMb=${config.totalRamBytes / (1024L * 1024L)} " +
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
        terrain.clear(layers, reason)
        blankBase.detach(layers)
        val previousBase = currentBase
        if (previousBase != null) {
            previousBase.labelLayer?.let(layers::remove)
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
    /** Only with the experimental upright names; it shares [layer]'s label store. */
    val labelLayer: LabelLayer? = null,
) {
    private val releaseOnce = PhoneMapsforgeReleaseOnce()

    fun release() {
        releaseOnce.release {
            labelLayer?.let { runCatching { it.onDestroy() } }
            val layerDestroyed = runCatching { layer.onDestroy() }.isSuccess
            if (!layerDestroyed) runCatching { mapFile.close() }
            runCatching { cache.destroy() }
        }
    }
}
