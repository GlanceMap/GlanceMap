package com.glancemap.glancemapcompanionapp.map.mapsforge

import android.content.Context
import com.glancemap.glancemapcompanionapp.map.layers.PhoneMapLayerMutationCoordinator
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMapRendererDiagnostics
import com.glancemap.glancemapcompanionapp.map.settings.PHONE_RELIEF_OVERLAY_OPACITY_PERCENT
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapSettings
import com.glancemap.glancemapcompanionapp.map.terrain.PHONE_DEM_UNPACKED_DIRECTORY
import com.glancemap.glancemapcompanionapp.map.terrain.PhoneElevationRepository
import com.glancemap.glancemapcompanionapp.map.terrain.PhoneElevationStore
import com.glancemap.glancemapcompanionapp.map.terrain.PhoneReliefOverlayLayer
import com.glancemap.glancemapcompanionapp.map.terrain.phoneDemTileIdsForBounds
import org.mapsforge.core.model.BoundingBox
import org.mapsforge.map.android.graphics.AndroidGraphicFactory
import org.mapsforge.map.android.util.AndroidUtil
import org.mapsforge.map.android.view.MapView
import org.mapsforge.map.layer.Layer
import org.mapsforge.map.layer.Layers
import org.mapsforge.map.layer.cache.TileCache
import org.mapsforge.map.layer.hills.AClasyHillShading
import org.mapsforge.map.layer.hills.AdaptiveClasyHillShading
import org.mapsforge.map.layer.hills.DemFile
import org.mapsforge.map.layer.hills.HillsRenderConfig
import org.mapsforge.map.layer.hills.MemoryCachingHgtReaderTileSource
import org.mapsforge.map.layer.renderer.TileRendererLayer
import org.mapsforge.map.model.MapViewPosition
import org.mapsforge.map.reader.MapFile
import org.mapsforge.map.rendertheme.internal.MapsforgeThemes
import java.io.File

/**
 * How much less Mapsforge darkens slopes that face the light (north-west). Its default of 0.5 still
 * gives them half the shade, a grey veil over sunlit ground; 1 leaves them clear.
 */
private const val PHONE_HILLSHADE_ASYMMETRY = 1.0

/** Part of the saved tile cache id: raise it when the same DEM files are read differently. */
private const val PHONE_HILLSHADE_INPUT_VERSION = 2

/** The base layer the terrain layers are drawn over; No map has no [sourceFile], so it gets no hillshade. */
internal data class PhoneMapsforgeTerrainBase(
    val sourceFile: File?,
    val bounds: BoundingBox,
    val baseLayer: Layer,
)

internal fun phoneMapsforgeTerrainKey(
    sourceFile: File?,
    settings: PhoneMapSettings,
    dataVersion: Long,
    dataAvailable: Boolean,
): String =
    "${sourceFile?.absolutePath ?: "no-map"}|$dataVersion|$dataAvailable|" +
        "${settings.hillShadingEnabled}|${settings.reliefOverlayEnabled}|" +
        PHONE_RELIEF_OVERLAY_OPACITY_PERCENT

/**
 * Owns the hillshade and relief overlay layers drawn over one renderer's base layer. Terrain is
 * independent from the base layer and can be toggled without reopening the map.
 */
internal class PhoneMapsforgeTerrainLayers(
    private val context: Context,
    private val mapView: MapView,
    private val rendererId: Long,
) {
    private var requestedSettings = PhoneMapSettings()
    private var requestedDataVersion: Long = 0L
    private var requestedDataAvailable = false
    private var activeKey: String? = null
    private var hillshadeLayer: TileRendererLayer? = null
    private var hillshadeTileCache: TileCache? = null
    private var hillshadeMapFile: MapFile? = null
    private var hillsRenderConfig: HillsRenderConfig? = null
    private var reliefOverlayLayer: PhoneReliefOverlayLayer? = null
    private val elevationRepository = PhoneElevationRepository(context, includeFine = true)

    fun request(
        settings: PhoneMapSettings,
        dataVersion: Long,
        dataAvailable: Boolean,
    ) {
        requestedSettings = settings
        requestedDataAvailable = dataAvailable
        if (requestedDataVersion != dataVersion) {
            requestedDataVersion = dataVersion
            elevationRepository.invalidate()
        }
    }

    /** True when the requested terrain is already attached over [sourceFile]. */
    fun isApplied(sourceFile: File?): Boolean = activeKey == requestedKey(sourceFile)

    private fun requestedKey(sourceFile: File?): String =
        phoneMapsforgeTerrainKey(
            sourceFile = sourceFile,
            settings = requestedSettings,
            dataVersion = requestedDataVersion,
            dataAvailable = requestedDataAvailable,
        )

    @Suppress("ReturnCount") // Terrain updates exit early when nothing is to be attached.
    fun apply(
        layers: Layers,
        base: PhoneMapsforgeTerrainBase,
    ) {
        val desiredKey = requestedKey(base.sourceFile)
        if (activeKey == desiredKey) return
        clear(layers, reason = "replace")
        activeKey = desiredKey
        if (!requestedSettings.hillShadingEnabled && !requestedSettings.reliefOverlayEnabled) return
        if (!requestedDataAvailable) {
            PhoneOfflineMapRendererDiagnostics.recordLifecycleEvent(
                event = "terrain_unavailable",
                detail = "renderer=$rendererId reason=missing_dem",
            )
            return
        }
        // A map without DEM tiles skips the relief overlay and the redraw as well.
        val hillshadeSource = base.sourceFile.takeIf { requestedSettings.hillShadingEnabled }
        if (hillshadeSource != null && !attachHillshadeLayer(layers, base, hillshadeSource)) return
        if (requestedSettings.reliefOverlayEnabled) attachReliefOverlay(layers, base.baseLayer)
        PhoneMapLayerMutationCoordinator.redrawLayersSafely(mapView)
    }

    fun clear(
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
        if (activeKey != null) {
            PhoneOfflineMapRendererDiagnostics.recordLifecycleEvent(
                event = "terrain_layers_removed",
                detail = "renderer=$rendererId reason=$reason",
            )
        }
        activeKey = null
    }

    /** Returns false when the map has no DEM tiles; a failure to attach still returns true. */
    @Suppress("TooGenericExceptionCaught") // Release partially opened Mapsforge resources on any failure.
    private fun attachHillshadeLayer(
        layers: Layers,
        base: PhoneMapsforgeTerrainBase,
        sourceFile: File,
    ): Boolean {
        var terrainMapFile: MapFile? = null
        var terrainCache: TileCache? = null
        var terrainConfig: HillsRenderConfig? = null
        try {
            val (demFolder, availableDemFiles) = indexHillshadeDem(base.bounds)
            if (availableDemFiles.isEmpty()) {
                PhoneOfflineMapRendererDiagnostics.recordLifecycleEvent(
                    event = "hillshade_unavailable",
                    detail = "renderer=$rendererId reason=no_dem_for_map",
                )
                return false
            }
            terrainConfig = phoneHillshadeRenderConfig(demFolder)
            terrainMapFile = MapFile(sourceFile)
            terrainCache =
                AndroidUtil.createExternalStorageTileCache(
                    context,
                    hillshadeCacheId(sourceFile, availableDemFiles),
                    16,
                    mapView.model.displayModel.tileSize,
                    true,
                )
            val layer =
                phoneHillshadeTileLayer(terrainCache, terrainMapFile, mapView.model.mapViewPosition, terrainConfig)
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
        return true
    }

    /** The DEM tiles covering [bounds], and those of them found on the phone. */
    private fun indexHillshadeDem(bounds: BoundingBox): Pair<PhoneMapsforgeDemFolder, List<DemFile>> {
        val demRoots = PhoneElevationStore(context).readDirectories()
        val requiredDemTileIds = phoneDemTileIdsForBounds(bounds).toSet()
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
        return demFolder to availableDemFiles
    }

    private fun hillshadeCacheId(
        sourceFile: File,
        demFiles: List<DemFile>,
    ): String =
        "phone-hillshade-${phoneMapsforgeIdentityHash(
            "${sourceFile.absolutePath}|${requestedSettings.demSource.id}|" +
                "$requestedDataVersion|${demFiles.joinToString { it.name }}|" +
                "asymmetry=$PHONE_HILLSHADE_ASYMMETRY|input=$PHONE_HILLSHADE_INPUT_VERSION",
        )}"

    private fun attachReliefOverlay(
        layers: Layers,
        baseLayer: Layer,
    ) {
        runCatching {
            PhoneReliefOverlayLayer(
                elevation = elevationRepository,
                opacityPercent = PHONE_RELIEF_OVERLAY_OPACITY_PERCENT,
            ).also { layer ->
                val terrainIndex =
                    hillshadeLayer?.let(layers::indexOf)
                        ?: layers.indexOf(baseLayer)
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
}

internal fun phoneHillshadeAlgorithm(): AdaptiveClasyHillShading =
    AdaptiveClasyHillShading(
        AClasyHillShading
            .ClasyParams()
            .setAsymmetryFactor(PHONE_HILLSHADE_ASYMMETRY)
            .setReadingThreadsCount(1)
            .setComputingThreadsCount(1)
            .setPreprocess(false),
        false,
    ).setAdaptiveZoomEnabled(true)
        .setCustomQualityScale(0.5)
        .setZoomMinOverride(10)

private fun phoneHillshadeRenderConfig(demFolder: PhoneMapsforgeDemFolder): HillsRenderConfig =
    HillsRenderConfig(
        MemoryCachingHgtReaderTileSource(
            demFolder,
            phoneHillshadeAlgorithm(),
            AndroidGraphicFactory.INSTANCE,
        ),
    ).setMagnitudeScaleFactor(1f).setExternal(true).indexOnThread()

private fun phoneHillshadeTileLayer(
    cache: TileCache,
    mapFile: MapFile,
    mapViewPosition: MapViewPosition,
    config: HillsRenderConfig,
): TileRendererLayer =
    TileRendererLayer(
        cache,
        mapFile,
        mapViewPosition,
        true,
        false,
        false,
        AndroidGraphicFactory.INSTANCE,
        config,
    ).apply {
        setXmlRenderTheme(MapsforgeThemes.HILLSHADING)
        setCacheZoomPlus(0)
        setCacheZoomMinus(0)
        setCacheTileMargin(0)
    }
