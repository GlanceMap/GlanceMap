package com.glancemap.glancemapcompanionapp.map.offline

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.graphics.Bitmap
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.nio.file.Files

@RunWith(AndroidJUnit4::class)
class MbtilesMetadataTest {
    private lateinit var directory: File

    @Before
    fun createDirectory() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        directory = Files.createTempDirectory(context.cacheDir.toPath(), "mbtiles-test").toFile()
    }

    @After
    fun deleteDirectory() {
        directory.deleteRecursively()
    }

    @Suppress("DEPRECATION") // WEBP_LOSSY needs Android 11; the app supports Android 8.
    @Test
    fun readsEveryImageFormatAndTileSize() {
        val formats =
            mapOf(
                "png" to Bitmap.CompressFormat.PNG,
                "jpg" to Bitmap.CompressFormat.JPEG,
                "webp" to Bitmap.CompressFormat.WEBP,
            )
        formats.forEach { (name, format) ->
            listOf(256, 512).forEach { size ->
                val file = write("$name-$size", mapOf("format" to name), testTileImage(size, format))
                val content = readMbtiles(file) as MbtilesContent.Raster
                assertEquals(size, content.metadata.tileSize)
                assertNull(mbtilesError(file))
            }
        }
    }

    @Test
    fun readsVectorFilesThatListTheirLayers() {
        val layers = testVectorLayersJson("water", "landcover", "transportation", "place")
        val metadata = mapOf("format" to "pbf", "json" to layers, "minzoom" to "0", "maxzoom" to "14")
        val vector = readMbtiles(write("vector", metadata, testVectorTile("water"))) as MbtilesContent.Vector
        assertEquals(MbtilesVectorScheme.OPEN_MAP_TILES, vector.scheme)
        assertEquals(512, vector.metadata.tileSize)
        assertEquals(0.0, vector.metadata.minCameraZoom, 0.0)
        val otherMetadata = mapOf("format" to "pbf", "json" to testVectorLayersJson("roads"))
        val other = write("other", otherMetadata, testVectorTile("roads"))
        assertEquals(MbtilesVectorScheme.OTHER, (readMbtiles(other) as MbtilesContent.Vector).scheme)
        assertNull(mbtilesError(other))
    }

    @Test
    fun refusesVectorFilesWithoutLayersAndDamagedFiles() {
        val vector = write("vector", mapOf("format" to "pbf"), byteArrayOf(0x1a, 0))
        assertEquals(PhoneOfflineMapError.INVALID, mbtilesError(vector))
        val noTiles =
            writeTestMbtiles(
                File(directory, "no-tiles.mbtiles"),
                mapOf("format" to "pbf", "json" to testVectorLayersJson("water")),
                emptyList(),
            )
        assertEquals(PhoneOfflineMapError.INVALID, mbtilesError(noTiles))
        val brokenTile = write("broken", mapOf("format" to "png"), byteArrayOf(1))
        assertEquals(PhoneOfflineMapError.INVALID, mbtilesError(brokenTile))
        val empty = writeTestMbtiles(File(directory, "empty.mbtiles"), mapOf("format" to "png"), emptyList())
        assertEquals(PhoneOfflineMapError.INVALID, mbtilesError(empty))
        val largeTile = write("large", mapOf("format" to "png"), testTileImage(1024))
        assertEquals(PhoneOfflineMapError.INVALID, mbtilesError(largeTile))
    }

    @Test
    fun aCorruptFileIsRefusedButNotDeleted() {
        val notADatabase = File(directory, "text.mbtiles").apply { writeText("not a map") }
        val damaged = write("damaged", mapOf("format" to "png"), testTileImage())
        damaged.writeBytes(damaged.readBytes().also { it.fill(0x55, fromIndex = 100) })
        listOf(notADatabase, damaged).forEach { file ->
            assertEquals(PhoneOfflineMapError.INVALID, mbtilesError(file))
            assertNull(readMbtilesStartBounds(file))
            assertTrue(file.exists())
        }
    }

    @Test
    fun missingZoomsAreReadFromTheTiles() {
        val file = write("zooms", mapOf("format" to "png"), testTileImage(), zoom = 12)
        assertEquals(12, (readMbtiles(file) as MbtilesContent.Raster).metadata.minZoom)
        SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READWRITE).use { db ->
            db.execSQL("UPDATE tiles SET zoom_level = 31")
        }
        assertEquals(PhoneOfflineMapError.INVALID, mbtilesError(file))
    }

    @Test
    fun missingBoundsComeFromTheTiles() {
        listOf(true, false).forEach { indexed ->
            val tiles = (2125..2128).map { MbtilesTestTile(12, it, 2637, testTileImage()) }
            val world = MbtilesTestTile(0, 0, 0, testTileImage())
            val file = File(directory, "bounds-$indexed.mbtiles")
            writeTestMbtiles(file, mapOf("format" to "png"), tiles + world, indexed)
            val bounds = requireNotNull(readMbtilesStartBounds(file))
            assertTrue(6.87 in bounds.west..bounds.east)
            assertTrue(45.92 in bounds.south..bounds.north)
            assertTrue(bounds.east - bounds.west < 0.5)
        }
        val declared = write("declared", mapOf("format" to "png", "bounds" to "6,45,7,46"), testTileImage())
        assertEquals(MbtilesBounds(6.0, 45.0, 7.0, 46.0), readMbtilesStartBounds(declared))
    }

    @Test
    fun coverageAsksTheTilesWhenTheWholeWorldIsDeclared() {
        val world = mapOf("format" to "png", "bounds" to "-180,-85.0511,180,85.0511")
        val local = File(directory, "local.mbtiles")
        writeTestMbtiles(local, world, listOf(MbtilesTestTile(12, 2125, 2637, testTileImage())), indexed = true)
        val bounds = requireNotNull(readMbtilesCoverage(local))
        assertTrue(bounds.east - bounds.west < 0.5)

        assertNull(readMbtilesCoverage(write("world", world, testTileImage())))
        val declared = write("declared-area", mapOf("format" to "png", "bounds" to "6,45,7,46"), testTileImage())
        assertEquals(MbtilesBounds(6.0, 45.0, 7.0, 46.0), readMbtilesCoverage(declared))
    }

    private fun write(
        name: String,
        metadata: Map<String, String>,
        tile: ByteArray,
        zoom: Int = 0,
    ): File = writeTestMbtiles(File(directory, "$name.mbtiles"), metadata, listOf(MbtilesTestTile(zoom, 0, 0, tile)))
}
