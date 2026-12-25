package com.glancemap.glancemapwearos.presentation.features.maps

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.mapsforge.core.graphics.GraphicFactory
import org.mapsforge.core.graphics.HillshadingBitmap
import org.mapsforge.core.model.Tile
import org.mapsforge.core.util.MercatorProjection
import org.mapsforge.map.datastore.MultiMapDataStore
import org.mapsforge.map.layer.cache.TileCache
import org.mapsforge.map.layer.hills.HillsRenderConfig
import org.mapsforge.map.layer.hills.ShadeTileSource
import org.mapsforge.map.layer.queue.Job
import org.mapsforge.map.model.DisplayModel
import org.mapsforge.map.model.MapViewPosition
import java.io.ByteArrayOutputStream
import java.io.File
import java.lang.reflect.Proxy
import java.nio.ByteBuffer
import java.util.zip.GZIPOutputStream
import java.lang.reflect.Array as ArrayValue

/** Draws tiles of one elevation tile, N47E011, the way Mapsforge does. */
class WearHillshadeTileCacheTest {
    @get:Rule
    val folder = TemporaryFolder()

    private var now = 0L
    private val failures = WearHillshadeFailures { now }
    private val saved = mutableSetOf<String>()
    private val cache = WearHillshadeTileCache(savedTiles(), failures)
    private lateinit var config: WearHillsRenderConfig
    private var stopsWhileShading = false

    @Before
    fun setUp() {
        writeElevation()
        config =
            WearHillsRenderConfig(
                MapsforgeHillshadeDemFolder(listOf(folder.root), setOf("N47E011")),
                fake<GraphicFactory> { method, _ ->
                    if (stopsWhileShading && method == "createMonoBitmap") {
                        config.interruptAndDestroy()
                        error("stopped")
                    }
                    null
                },
                failures,
            )
    }

    @Test
    fun aTileIsSavedOnceItsShadingWorksAgain() {
        writeElevation(readable = false)
        assertNull(draw(TILE))
        assertTrue(saved.isEmpty())

        // Left alone for a while, so that a broken file is not read again at every frame.
        writeElevation()
        assertTrue(cache.containsKey(TILE))
        assertNull(draw(NEXT_TILE))
        assertTrue(saved.isEmpty())

        now += WEAR_HILLSHADE_RETRY_NANOS
        assertFalse(cache.containsKey(TILE))
        assertNotNull(draw(TILE))
        assertNotNull(draw(NEXT_TILE))
        assertEquals(setOf(TILE.key, NEXT_TILE.key), saved)
    }

    @Test
    fun aFileThatStaysUnreadableIsTriedLessAndLessOften() {
        writeElevation(readable = false)
        draw(TILE)
        now += WEAR_HILLSHADE_RETRY_NANOS
        draw(TILE)

        now += 2 * WEAR_HILLSHADE_RETRY_NANOS - 1
        assertTrue(cache.containsKey(TILE))
        now += 1
        assertFalse(cache.containsKey(TILE))

        repeat(100) { draw(TILE).also { now += 64 * WEAR_HILLSHADE_RETRY_NANOS } }
        assertFalse(cache.containsKey(TILE))
        assertTrue(saved.isEmpty())
    }

    @Test
    fun aTileInterruptedByTheRemovalOfTheLayerIsNotSaved() {
        cache.onTileStarted(TILE.tile)
        val layer = layer(onInterrupted = { cache.put(TILE, fake()) })

        layer.javaClass.getDeclaredMethod("onRemove").invoke(layer)

        assertTrue(saved.isEmpty())
    }

    @Test
    fun theNextLayerIsShadedAtOnceAfterTheLastOneWasStopped() {
        stopsWhileShading = true
        cache.stopSaving()
        assertNull(draw(TILE))
        assertTrue(saved.isEmpty())

        stopsWhileShading = false
        assertNotNull(draw(TILE, WearHillshadeTileCache(savedTiles(), failures)))
        assertEquals(setOf(TILE.key), saved)
    }

    @Test
    fun aTileWithoutElevationIsSavedUnshadedAndNotDrawnAgain() {
        val sea = job(latitude = 43.5, longitude = 8.5)

        assertNull(draw(sea))
        assertEquals(setOf(sea.key), saved)
        assertTrue(cache.containsKey(sea))
    }

    private fun draw(
        job: Job,
        cache: WearHillshadeTileCache = this.cache,
    ): HillshadingBitmap? {
        cache.onTileStarted(job.tile)
        val box = job.tile.boundingBox
        val shading =
            runCatching {
                config.getShadingTile(
                    box.minLatitude.toInt(),
                    box.minLongitude.toInt(),
                    ZOOM.toInt(),
                    PIXELS_PER_DEGREE,
                    PIXELS_PER_DEGREE,
                    0,
                )
            }.getOrNull()
        cache.put(job, fake())
        return shading
    }

    private fun layer(onInterrupted: () -> Unit): FirstVisibleHillshadeTileRendererLayer {
        val displayModel = DisplayModel()
        val source =
            fake<ShadeTileSource> { method, _ ->
                if (method == "interruptAndDestroy") onInterrupted()
                null
            }
        return FirstVisibleHillshadeTileRendererLayer(
            hillshadeTileCache = cache,
            mapDataStore = MultiMapDataStore(),
            mapViewPosition = MapViewPosition(displayModel),
            graphicFactory = fake(),
            hillsRenderConfig = HillsRenderConfig(source),
            callbacks =
                HillshadeLayerCallbacks(
                    onWorkStarted = { _, _, _, _ -> },
                    onWorkPaused = { _, _ -> },
                    resolveVisibleTerrainCoverage = { error("not drawn") },
                    onTerrainUnavailable = { _, _, _ -> },
                    onFirstVisibleTile = {},
                ),
        ).also { it.displayModel = displayModel }
    }

    private fun savedTiles(): TileCache =
        fake { method, arguments ->
            val key = (arguments?.firstOrNull() as? Job)?.key
            when (method) {
                "put" -> saved.add(requireNotNull(key))
                "containsKey" -> key in saved
                else -> null
            }
        }

    /** An unreadable file keeps its size, so that Mapsforge still lists it. */
    private fun writeElevation(readable: Boolean = true) {
        val samples = ByteBuffer.allocate(SAMPLES * SAMPLES * 2)
        repeat(SAMPLES * SAMPLES) { samples.putShort((it % SAMPLES).toShort()) }
        val zipped = ByteArrayOutputStream()
        GZIPOutputStream(zipped).use { it.write(samples.array()) }
        val bytes = zipped.toByteArray()
        if (!readable) bytes.fill(-1, fromIndex = 10, toIndex = bytes.size - 8)
        File(folder.root, "N47/N47E011.hgt.gz").apply { parentFile?.mkdirs() }.writeBytes(bytes)
    }

    private companion object {
        const val ZOOM: Byte = 14
        const val SAMPLES = 121
        const val PIXELS_PER_DEGREE = 20_000.0
        val TILE = job(latitude = 47.5, longitude = 11.5)
        val NEXT_TILE = job(latitude = 47.6, longitude = 11.6)

        fun job(
            latitude: Double,
            longitude: Double,
        ) = Job(
            Tile(
                MercatorProjection.longitudeToTileX(longitude, ZOOM),
                MercatorProjection.latitudeToTileY(latitude, ZOOM),
                ZOOM,
                256,
            ),
            true,
        )

        inline fun <reified T : Any> fake(
            noinline answer: (String, Array<Any?>?) -> Any? = { _, _ -> null },
        ): T = fake(T::class.java, answer) as T

        /** Everything [answer] leaves out gives 0, false or null, except where a shading bitmap is created. */
        fun fake(
            type: Class<*>,
            answer: (String, Array<Any?>?) -> Any?,
        ): Any =
            Proxy.newProxyInstance(type.classLoader, arrayOf(type)) { _, method, arguments ->
                val returned = method.returnType
                answer(method.name, arguments) ?: when {
                    returned == HillshadingBitmap::class.java -> fake(returned, answer)
                    returned == Void.TYPE || !returned.isPrimitive -> null
                    else -> ArrayValue.get(ArrayValue.newInstance(returned, 1), 0)
                }
            }
    }
}
