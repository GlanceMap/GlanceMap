package com.glancemap.glancemapcompanionapp.map.offline

import android.content.Context
import android.graphics.BitmapFactory
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.nio.file.Files

@RunWith(AndroidJUnit4::class)
class PhoneMbtilesRasterReaderTest {
    private lateinit var directory: File

    @Before
    fun createDirectory() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        directory = Files.createTempDirectory(context.cacheDir.toPath(), "mbtiles-3d-test").toFile()
    }

    @After
    fun deleteDirectory() {
        directory.deleteRecursively()
    }

    @Test
    fun readsTilesByXyzWithTheTmsRowFlipped() {
        val north = testTileImage()
        val south = testTileImage(size = 512)
        // At zoom 1 the northern row is XYZ row 0, stored as TMS row 1.
        val file =
            writeTestMbtiles(
                File(directory, "raster.mbtiles"),
                mapOf("format" to "png", "minzoom" to "1", "maxzoom" to "1", "attribution" to "<b>© Maker</b>"),
                listOf(MbtilesTestTile(1, 0, 1, north), MbtilesTestTile(1, 0, 0, south)),
            )

        val tiles = requireNotNull(PhoneMbtilesRasterTiles.open(file))
        tiles.use {
            assertEquals(1..1, it.info.zooms)
            assertEquals("© Maker", it.info.credit)
            assertArrayEquals(north, it.tile(1, 0, 0))
            assertArrayEquals(south, it.tile(1, 0, 1))
            assertNull(it.tile(1, 1, 0))
            assertNull(it.tile(2, 0, 0))
            val bytes = requireNotNull(it.tile(1, 0, 1))
            assertEquals(512, BitmapFactory.decodeByteArray(bytes, 0, bytes.size).width)
        }
        assertNull(tiles.tile(1, 0, 0))
        assertEquals(PhoneMbtilesKind.RASTER, PhoneMbtilesKinds.read(file))
    }

    @Test
    fun takesTheZoomsAndBoundsFromTheTilesAndMetadata() {
        val file =
            writeTestMbtiles(
                File(directory, "sparse.mbtiles"),
                mapOf("format" to "jpg", "bounds" to "6,45.5,8,46.5"),
                listOf(MbtilesTestTile(3, 4, 5, testTileImage()), MbtilesTestTile(5, 16, 21, testTileImage())),
                indexed = false,
            )

        PhoneMbtilesRasterTiles.open(file).use { tiles ->
            assertNotNull(tiles)
            assertEquals(3..5, tiles?.info?.zooms)
            assertEquals(MbtilesBounds(6.0, 45.5, 8.0, 46.5), tiles?.info?.bounds)
            assertNotNull(tiles?.tile(5, 16, phoneMbtilesTmsRow(5, 21)))
        }
        assertEquals(MbtilesBounds(6.0, 45.5, 8.0, 46.5), readPhoneMbtilesDeclaredBounds(file))
    }

    @Test
    fun vectorAndDamagedFilesAreNotOpenedFor3d() {
        val vector =
            writeTestMbtiles(
                File(directory, "vector.mbtiles"),
                mapOf("format" to "pbf", "json" to testVectorLayersJson("water")),
                listOf(MbtilesTestTile(0, 0, 0, testVectorTile("water"))),
            )
        val damaged = File(directory, "damaged.mbtiles").apply { writeText("not a database") }

        assertNull(PhoneMbtilesRasterTiles.open(vector))
        assertEquals(PhoneMbtilesKind.PLAIN_VECTOR, PhoneMbtilesKinds.read(vector))
        assertNull(PhoneMbtilesRasterTiles.open(damaged))
        assertEquals(PhoneMbtilesKind.INVALID, PhoneMbtilesKinds.read(damaged))
        assertEquals("not a database", damaged.readText())
    }
}
