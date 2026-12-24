package com.glancemap.glancemapcompanionapp.map.mapsforge

import com.glancemap.glancemapcompanionapp.map.terrain.phoneDemTileId
import com.glancemap.glancemapcompanionapp.map.terrain.phoneDemTileIdsForBounds
import org.mapsforge.core.graphics.GraphicFactory
import org.mapsforge.core.graphics.HillshadingBitmap
import org.mapsforge.core.model.Tile
import org.mapsforge.map.layer.hills.AClasyHillShading
import org.mapsforge.map.layer.hills.AdaptiveClasyHillShading
import org.mapsforge.map.layer.hills.DemFolder
import org.mapsforge.map.layer.hills.HgtFileInfo
import org.mapsforge.map.layer.hills.HillShadingUtils
import org.mapsforge.map.layer.hills.MemoryCachingHgtReaderTileSource
import java.io.InputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/** How long a shading that failed is left alone before it is tried again. */
internal const val PHONE_HILLSHADE_RETRY_NANOS = 10_000_000_000L

/** Shadings that could not be made although their elevation is there, per elevation tile and zoom. */
internal class PhoneHillshadeFailures(
    private val nowNanos: () -> Long = System::nanoTime,
) {
    private val counts = ConcurrentHashMap<Pair<String, Int>, Int>()
    private val retryAt = ConcurrentHashMap<Pair<String, Int>, Long>()

    fun record(
        demTileId: String,
        zoom: Int,
    ) {
        val key = demTileId to zoom
        counts.merge(key, 1, Int::plus)
        if (!isWaiting(demTileId, zoom)) retryAt[key] = nowNanos() + PHONE_HILLSHADE_RETRY_NANOS
    }

    fun isWaiting(
        demTileId: String,
        zoom: Int,
    ): Boolean = retryAt[demTileId to zoom]?.let { it - nowNanos() > 0L } ?: false

    fun count(
        demTileId: String,
        zoom: Int,
    ): Int = counts[demTileId to zoom] ?: 0

    fun count(tile: Tile): Int =
        if (counts.isEmpty()) {
            0
        } else {
            phoneDemTileIdsForBounds(tile.boundingBox).sumOf { count(it, tile.zoomLevel.toInt()) }
        }
}

/**
 * Mapsforge's shading, except that one cut short is an error. The library hands back what it had
 * so far, often nothing, as if it were finished.
 */
internal class PhoneHillshadeAlgorithm(
    params: ClasyParams,
    private val failures: PhoneHillshadeFailures,
) : AdaptiveClasyHillShading(params, false) {
    private val cutShort = AtomicInteger()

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
        val demTileId = phoneDemTileId(hgtFileInfo.minLatitude.toInt(), hgtFileInfo.minLongitude.toInt())
        val tag = super.getCacheTag(hgtFileInfo, padding, zoomLevel, pxPerLat, pxPerLon)
        return 31L * tag + failures.count(demTileId, zoomLevel)
    }

    override fun interruptAndDestroy() {
        cutShort.incrementAndGet()
        super.interruptAndDestroy()
    }
}

/** Notes every shading missing for one of [demTileIds]; elsewhere there is no elevation to shade. */
internal class PhoneHillshadeTileSource(
    demFolder: DemFolder,
    private val demTileIds: Set<String>,
    private val failures: PhoneHillshadeFailures,
    graphicFactory: GraphicFactory,
) : MemoryCachingHgtReaderTileSource(demFolder, phoneHillshadeAlgorithm(failures), graphicFactory) {
    /** Set before Mapsforge interrupts the tiles being drawn, which it still hands to the cache. */
    @Volatile
    var isStopped = false
        private set

    override fun getHillshadingBitmap(
        latitudeOfSouthWestCorner: Int,
        longitudeOfSouthWestCorner: Int,
        zoomLevel: Int,
        pxPerLat: Double,
        pxPerLon: Double,
        color: Int,
    ): HillshadingBitmap? {
        val demTileId = phoneDemTileId(latitudeOfSouthWestCorner, longitudeOfSouthWestCorner)
        val expected =
            demTileId in demTileIds &&
                isZoomLevelSupported(zoomLevel, latitudeOfSouthWestCorner, longitudeOfSouthWestCorner)
        var shading: HillshadingBitmap? = null
        try {
            if (!expected || !failures.isWaiting(demTileId, zoomLevel)) {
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
            if (expected && shading == null) failures.record(demTileId, zoomLevel)
        }
        return shading
    }

    override fun interruptAndDestroy() {
        isStopped = true
        super.interruptAndDestroy()
    }
}

/**
 * How much less Mapsforge darkens slopes that face the light (north-west). Its default of 0.5 still
 * gives them half the shade, a grey veil over sunlit ground; 1 leaves them clear.
 */
internal const val PHONE_HILLSHADE_ASYMMETRY = 1.0

internal fun phoneHillshadeAlgorithm(
    failures: PhoneHillshadeFailures = PhoneHillshadeFailures(),
): PhoneHillshadeAlgorithm =
    PhoneHillshadeAlgorithm(
        AClasyHillShading
            .ClasyParams()
            .setAsymmetryFactor(PHONE_HILLSHADE_ASYMMETRY)
            .setReadingThreadsCount(1)
            .setComputingThreadsCount(1)
            .setPreprocess(false),
        failures,
    ).apply {
        setAdaptiveZoomEnabled(true)
        setCustomQualityScale(0.5)
        setZoomMinOverride(10)
    }
