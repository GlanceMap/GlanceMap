package com.glancemap.glancemapcompanionapp.map.mapsforge

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.mapsforge.core.graphics.GraphicFactory
import org.mapsforge.core.graphics.HillshadingBitmap
import org.mapsforge.core.model.Tile
import org.mapsforge.core.util.MercatorProjection
import org.mapsforge.map.layer.cache.TileCache
import org.mapsforge.map.layer.hills.DemFile
import org.mapsforge.map.layer.hills.DemFolder
import org.mapsforge.map.layer.queue.Job
import java.io.ByteArrayInputStream
import java.io.IOException
import java.io.InputStream
import java.lang.reflect.Proxy
import java.lang.reflect.Array as ArrayValue

/** Draws tiles of one elevation tile, N47E011, the way Mapsforge does. */
class PhoneHillshadeTileCacheTest {
    @get:Rule
    val folder = TemporaryFolder()

    private var now = 0L
    private var broken = false
    private var reads = 0
    private val failures = PhoneHillshadeFailures { now }
    private val source = PhoneHillshadeTileSource(demFolder(), setOf("N47E011"), failures, fake<GraphicFactory>())
    private val saved = mutableSetOf<String>()
    private val cache = PhoneHillshadeTileCache(savedTiles(), failures, { now }) { source.isStopped }

    @Test
    fun aTileIsSavedOnceItsShadingWorksAgain() {
        broken = true
        assertNull(draw(TILE))
        assertFalse(TILE.key in saved)

        // Left alone for a while, so that a broken file is not read again at every frame.
        broken = false
        assertTrue(cache.containsKey(TILE))
        assertNull(draw(NEXT_TILE))
        assertEquals(1, reads)

        now += PHONE_HILLSHADE_RETRY_NANOS
        assertFalse(cache.containsKey(TILE))
        assertNotNull(draw(TILE))
        assertNotNull(draw(NEXT_TILE))
        assertEquals(setOf(TILE.key, NEXT_TILE.key), saved)
        assertEquals(2, reads)
    }

    @Test
    fun aTileInterruptedByTheEndOfTheLayerIsNotSaved() {
        cache.onTileStarted(TILE.tile)
        source.interruptAndDestroy()
        cache.put(TILE, fake())

        assertTrue(saved.isEmpty())
    }

    @Test
    fun aTileWithoutElevationIsSavedUnshadedAndNotDrawnAgain() {
        val sea = job(latitude = 43.5, longitude = 8.5)

        assertNull(draw(sea))
        assertEquals(setOf(sea.key), saved)
        assertTrue(cache.containsKey(sea))
    }

    @Test
    fun tilesOfAnEarlierVersionAreOutdated() {
        val old = folder.newFolder("phone-hillshade-0a1b2c")
        folder.newFolder("${PHONE_HILLSHADE_BUCKET_PREFIX}0a1b2c")
        folder.newFolder("phone-mapsforge-0a1b2c")

        assertEquals(listOf(old), outdatedPhoneHillshadeBuckets(folder.root))
        assertTrue(outdatedPhoneHillshadeBuckets(null).isEmpty())
    }

    private fun draw(job: Job): HillshadingBitmap? {
        cache.onTileStarted(job.tile)
        val box = job.tile.boundingBox
        val shading =
            runCatching {
                source.getHillshadingBitmap(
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

    private fun savedTiles(): TileCache =
        fake { method, arguments ->
            val key = (arguments?.firstOrNull() as? Job)?.key
            when (method) {
                "put" -> saved.add(requireNotNull(key)).let { null }
                "containsKey" -> key in saved
                else -> null
            }
        }

    private fun demFolder() =
        object : DemFolder {
            override fun files(): Iterable<DemFile> = listOf(TestDemFile())

            override fun subs(): Iterable<DemFolder> = emptyList()
        }

    private inner class TestDemFile : DemFile {
        override fun getName(): String = "N47E011.hgt"

        override fun getSize(): Long = SAMPLES * SAMPLES * 2L

        override fun openInputStream(bufferSize: Int): InputStream {
            reads += 1
            if (broken) throw IOException("card removed")
            return ByteArrayInputStream(ByteArray(size.toInt()))
        }

        override fun asStream(): InputStream = openInputStream(0)

        override fun asRawStream(): InputStream = openInputStream(0)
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
                512,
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
