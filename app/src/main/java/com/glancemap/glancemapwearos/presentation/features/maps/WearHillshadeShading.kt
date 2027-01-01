package com.glancemap.glancemapwearos.presentation.features.maps

import com.glancemap.glancemapwearos.core.maps.Dem3CoverageUtils
import org.mapsforge.core.graphics.GraphicFactory
import org.mapsforge.core.graphics.HillshadingBitmap
import org.mapsforge.core.model.Tile
import org.mapsforge.map.layer.hills.AdaptiveClasyHillShading
import org.mapsforge.map.layer.hills.HgtFileInfo
import org.mapsforge.map.layer.hills.HillShadingUtils
import org.mapsforge.map.layer.hills.HillsRenderConfig
import org.mapsforge.map.layer.hills.MemoryCachingHgtReaderTileSource
import java.io.InputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/** How long a shading that failed is left alone. The pause doubles with every new failure. */
internal const val WEAR_HILLSHADE_RETRY_NANOS = 10_000_000_000L

/** Longest pause: 64 times the first one, about 11 minutes. */
private const val WEAR_HILLSHADE_RETRY_MAX_DOUBLINGS = 6

/** Shadings that could not be made although their elevation is there, per elevation tile and zoom. */
internal class WearHillshadeFailures(
    private val nowNanos: () -> Long = System::nanoTime,
) {
    /** [missing] counts every shading a map tile had to do without, [tries] only real attempts. */
    private data class Failure(
        val missing: Int,
        val tries: Int,
        val retryAt: Long,
    )

    private val failures = ConcurrentHashMap<Pair<String, Int>, Failure>()

    fun record(
        demTileId: String,
        zoom: Int,
    ) {
        failures.compute(demTileId to zoom) { _, last ->
            val now = nowNanos()
            if (last != null && last.retryAt - now > 0L) {
                last.copy(missing = last.missing + 1)
            } else {
                val tries = last?.tries ?: 0
                val pause = WEAR_HILLSHADE_RETRY_NANOS shl tries.coerceAtMost(WEAR_HILLSHADE_RETRY_MAX_DOUBLINGS)
                Failure(missing = (last?.missing ?: 0) + 1, tries = tries + 1, retryAt = now + pause)
            }
        }
    }

    fun isWaiting(
        demTileId: String,
        zoom: Int,
    ): Boolean = failures[demTileId to zoom]?.let { it.retryAt - nowNanos() > 0L } ?: false

    fun isWaiting(tile: Tile): Boolean = demTileIds(tile).any { isWaiting(it, tile.zoomLevel.toInt()) }

    fun count(
        demTileId: String,
        zoom: Int,
    ): Int = failures[demTileId to zoom]?.missing ?: 0

    fun count(tile: Tile): Int = demTileIds(tile).sumOf { count(it, tile.zoomLevel.toInt()) }

    private fun demTileIds(tile: Tile): Set<String> {
        if (failures.isEmpty()) return emptySet()
        val box = tile.boundingBox
        return Dem3CoverageUtils.tileIdsForBounds(
            minLat = box.minLatitude,
            minLon = box.minLongitude,
            maxLat = box.maxLatitude,
            maxLon = box.maxLongitude,
        )
    }
}

/**
 * Mapsforge's shading, except that one cut short is an error. The library hands back what it had
 * so far, often nothing, as if it were finished.
 */
internal class WearAdaptiveClasyHillShading(
    params: ClasyParams,
    private val failures: WearHillshadeFailures,
) : AdaptiveClasyHillShading(params, false) {
    private val cutShort = AtomicInteger()

    override fun getQualityFactor(
        hgtFileInfo: HgtFileInfo,
        zoomLevel: Int,
        pxPerLat: Double,
        pxPerLon: Double,
    ): Int =
        resolveWearHillshadeQualityFactor(
            inputAxisLen = getInputAxisLen(hgtFileInfo),
            adaptiveQualityFactor =
                super.getQualityFactor(
                    hgtFileInfo,
                    zoomLevel,
                    pxPerLat,
                    pxPerLon,
                ),
        )

    override fun doTheWork(
        hgtFileInfo: HgtFileInfo,
        isHighQuality: Boolean,
        padding: Int,
        zoomLevel: Int,
        pxPerLat: Double,
        pxPerLon: Double,
    ): ByteArray? {
        val before = cutShort.get()
        val shades = super.doTheWork(hgtFileInfo, isHighQuality, padding, zoomLevel, pxPerLat, pxPerLon)
        check(cutShort.get() == before) { "Shading of ${hgtFileInfo.file.name} was cut short" }
        return shades
    }

    override fun getReadingTask(
        readStream: InputStream?,
        computingTasksCount: Int,
        computingTaskFrom: Int,
        computingTaskTo: Int,
        linesPerComputeTask: Int,
        computingParams: ComputingParams,
    ): HillShadingUtils.SilentFutureTask {
        val reading =
            super.getReadingTask(
                readStream,
                computingTasksCount,
                computingTaskFrom,
                computingTaskTo,
                linesPerComputeTask,
                computingParams,
            )
        return HillShadingUtils.SilentFutureTask {
            reading.run()
            if (readStream == null || reading.get() != true) cutShort.incrementAndGet()
            true
        }
    }

    /** Mapsforge keeps a failed shading; another tag makes it start again. */
    override fun getCacheTag(
        hgtFileInfo: HgtFileInfo,
        padding: Int,
        zoomLevel: Int,
        pxPerLat: Double,
        pxPerLon: Double,
    ): Long {
        val demTileId = Dem3CoverageUtils.tileId(hgtFileInfo.minLatitude.toInt(), hgtFileInfo.minLongitude.toInt())
        val tag = super.getCacheTag(hgtFileInfo, padding, zoomLevel, pxPerLat, pxPerLon)
        return 31L * tag + failures.count(demTileId, zoomLevel)
    }

    override fun interruptAndDestroy() {
        cutShort.incrementAndGet()
        super.interruptAndDestroy()
    }
}

/** Notes every shading missing where [demFolder] has elevation; elsewhere there is nothing to shade. */
internal class WearHillshadeTileSource(
    private val demFolder: MapsforgeHillshadeDemFolder,
    graphicFactory: GraphicFactory,
    private val failures: WearHillshadeFailures,
) : MemoryCachingHgtReaderTileSource(demFolder, createWearHillShadingAlgorithm(failures), graphicFactory) {
    private val stops = AtomicInteger()

    override fun getHillshadingBitmap(
        latitudeOfSouthWestCorner: Int,
        longitudeOfSouthWestCorner: Int,
        zoomLevel: Int,
        pxPerLat: Double,
        pxPerLon: Double,
        color: Int,
    ): HillshadingBitmap? {
        val demTileId = Dem3CoverageUtils.tileId(latitudeOfSouthWestCorner, longitudeOfSouthWestCorner)
        val stopsBefore = stops.get()
        var shading: HillshadingBitmap? = null
        try {
            if (!failures.isWaiting(demTileId, zoomLevel)) {
                shading =
                    super.getHillshadingBitmap(
                        latitudeOfSouthWestCorner,
                        longitudeOfSouthWestCorner,
                        zoomLevel,
                        pxPerLat,
                        pxPerLon,
                        color,
                    )
            }
        } finally {
            // Stopping the layer is no failure: the next layer uses this source again, without a pause.
            if (shading == null && stops.get() == stopsBefore) {
                val expected =
                    demFolder.hasTile(demTileId) &&
                        isZoomLevelSupported(zoomLevel, latitudeOfSouthWestCorner, longitudeOfSouthWestCorner)
                if (expected) failures.record(demTileId, zoomLevel)
            }
        }
        return shading
    }

    /** Mapsforge calls this whenever a layer drawing from this source is removed. */
    override fun interruptAndDestroy() {
        stops.incrementAndGet()
        super.interruptAndDestroy()
    }
}

/** The watch's shading, kept while layers come and go, with the [failures] its tiles are checked against. */
internal class WearHillsRenderConfig(
    demFolder: MapsforgeHillshadeDemFolder,
    graphicFactory: GraphicFactory,
    val failures: WearHillshadeFailures = WearHillshadeFailures(),
) : HillsRenderConfig(WearHillshadeTileSource(demFolder, graphicFactory, failures))
