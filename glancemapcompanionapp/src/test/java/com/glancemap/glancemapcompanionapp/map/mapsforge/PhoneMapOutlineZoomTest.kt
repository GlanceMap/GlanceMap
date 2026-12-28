package com.glancemap.glancemapcompanionapp.map.mapsforge

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.mapsforge.core.model.Tile
import org.mapsforge.core.util.MercatorProjection
import org.mapsforge.map.reader.MapFile
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.File

class PhoneMapOutlineZoomTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    @Test
    fun aMapWhoseLandStartsLaterShowsItAtEveryFartherLevel() {
        val file = mapFile(4 to "natural=nosea", 6 to "highway=motorway")

        assertEquals(4, readPhoneMapOutlineZoom(file).toInt())
        assertEquals(emptyList<String>(), tagsDrawnAt(file, zoom = 3, withOutline = false))
        (0..4).forEach { zoom -> assertEquals(listOf("natural=nosea"), tagsDrawnAt(file, zoom)) }
    }

    @Test
    fun levelsFromTheOutlineOnAreReadAsBefore() {
        val file = mapFile(4 to "natural=sea", 6 to "highway=motorway")

        (4..7).forEach { zoom ->
            assertEquals(tagsDrawnAt(file, zoom, withOutline = false), tagsDrawnAt(file, zoom))
        }
        assertEquals(listOf("natural=sea", "highway=motorway"), tagsDrawnAt(file, zoom = 6))
    }

    @Test
    fun aMapWithDataFromTheFirstLevelIsReadAsBefore() {
        listOf("natural=nosea", "natural=coastline").forEach { tag ->
            val file = mapFile(0 to tag, 5 to "highway=motorway")

            assertEquals(0, readPhoneMapOutlineZoom(file).toInt())
            (0..7).forEach { zoom ->
                assertEquals(tagsDrawnAt(file, zoom, withOutline = false), tagsDrawnAt(file, zoom))
            }
        }
    }

    @Test
    fun aMapWithoutAnyShapeStaysEmptyWithoutFailing() {
        val file = mapFile()

        assertEquals(0, readPhoneMapOutlineZoom(file).toInt())
        (0..7).forEach { zoom -> assertEquals(emptyList<String>(), tagsDrawnAt(file, zoom)) }
    }

    @Test
    fun landIsPreferredToOtherShapesThatAThemeMayNotDraw() {
        assertEquals(5, readPhoneMapOutlineZoom(mapFile(2 to "boundary=administrative", 5 to "natural=nosea")).toInt())
    }

    @Test
    fun aMapWithoutLandOrSeaUsesItsFirstShapes() {
        assertEquals(3, readPhoneMapOutlineZoom(mapFile(3 to "highway=motorway")).toInt())
    }

    @Test
    fun theSearchRunsOnceAndOnlyForFarOutTiles() {
        var searches = 0
        val outline =
            PhoneMapOutlineZoom {
                searches += 1
                4
            }

        (7..21).forEach { zoom -> assertEquals(zoom, outline.getQueryZoomLevel(zoom.toByte()).toInt()) }
        assertEquals(0, searches)
        assertEquals(listOf(4, 4, 4, 4, 4, 5, 6), (0..6).map { outline.getQueryZoomLevel(it.toByte()).toInt() })
        assertEquals(1, searches)
    }

    @Test
    fun aFailedSearchReadsTheLevelAsAskedAndIsTriedAgain() {
        var readable = false
        val outline = PhoneMapOutlineZoom { if (readable) 4 else error("interrupted") }

        assertEquals(2, outline.getQueryZoomLevel(2).toInt())
        readable = true
        assertEquals(4, outline.getQueryZoomLevel(2).toInt())
    }

    @Test
    fun onlyTheBlankLevelsOfAnExistingBucketAreRemovedAndOnlyOnce() {
        val bucket = bucketWithTilesAt(1, 3, 4, 5, 12)

        deletePhoneMapTilesWithoutOutline(bucket) { 4 }
        assertEquals(listOf("12", "4", "5"), savedLevels(bucket))

        saveTile(bucket, zoom = 3)
        deletePhoneMapTilesWithoutOutline(bucket) { error("Searched again") }
        assertEquals(listOf("12", "3", "4", "5"), savedLevels(bucket))
    }

    @Test
    fun aBucketWithoutFarOutTilesNeedsNoSearch() {
        val bucket = bucketWithTilesAt(9, 12)

        deletePhoneMapTilesWithoutOutline(bucket) { error("Searched") }

        assertEquals(listOf("12", "9"), savedLevels(bucket))
    }

    @Test
    fun anUnreadableMapLeavesTheBucketForTheNextOpening() {
        val bucket = bucketWithTilesAt(2, 12)

        deletePhoneMapTilesWithoutOutline(bucket) { null }
        assertEquals(listOf("12", "2"), savedLevels(bucket))

        deletePhoneMapTilesWithoutOutline(bucket) { 4 }
        assertEquals(listOf("12"), savedLevels(bucket))
    }

    @Test
    fun aNewBucketKeepsItsFarOutTiles() {
        val bucket = temporaryFolder.newFolder("bucket")
        markPhoneMapTilesWithOutline(bucket)
        saveTile(bucket, zoom = 2)

        deletePhoneMapTilesWithoutOutline(bucket) { 4 }

        assertEquals(listOf("2"), savedLevels(bucket))
        val missing = File(temporaryFolder.root, "missing")
        markPhoneMapTilesWithOutline(missing)
        assertFalse(missing.exists())
    }

    @Test
    fun aReadCutOffByAnInterruptedThreadOrAClosedMapIsReportedOnce() {
        val map = PhoneMapsforgeTileMapFile(mapFile(0 to "natural=nosea"))
        val tile = Tile(0, 0, 0, TILE_SIZE_PX)
        assertEquals(1, map.readMapData(tile)?.ways?.size)
        assertFalse(map.takeReadFailure())

        Thread.currentThread().interrupt()
        val interruptedRead = map.readMapData(tile)
        Thread.interrupted()
        assertNull(interruptedRead)
        assertTrue(map.takeReadFailure())
        assertFalse(map.takeReadFailure())

        map.close()
        assertNull(map.readMapData(tile))
        assertTrue(map.takeReadFailure())
    }

    /** Tags of the shapes Mapsforge reads for the tile over them, as the tile renderer asks for them. */
    private fun tagsDrawnAt(
        file: File,
        zoom: Int,
        withOutline: Boolean = true,
    ): List<String> {
        val map = if (withOutline) PhoneMapsforgeTileMapFile(file) else MapFile(file)
        try {
            val level = zoom.toByte()
            val tile =
                Tile(
                    MercatorProjection.longitudeToTileX(SHAPE_LONGITUDE, level),
                    MercatorProjection.latitudeToTileY(SHAPE_LATITUDE, level),
                    level,
                    TILE_SIZE_PX,
                )
            return map.readMapData(tile).ways.flatMap { way -> way.tags.map { "${it.key}=${it.value}" } }
        } finally {
            map.close()
        }
    }

    /** A map of one small area with one square per entry, each stored from its own level on. */
    private fun mapFile(vararg shapes: Pair<Int, String>): File {
        val tags = shapes.map { it.second }.distinct()
        val block = mapBlock(shapes.toList(), tags)
        // The index holds one 5-byte offset to the only block, counted from the start of this part.
        val index = byteArrayOf(0, 0, 0, 0, INDEX_BYTES.toByte())
        val part = index + block

        fun header(
            partStart: Long,
            fileSize: Long,
        ): ByteArray {
            val fields =
                binary {
                    writeInt(FILE_VERSION)
                    writeLong(fileSize)
                    writeLong(MAP_DATE_MS)
                    listOf(MIN_LATITUDE, MIN_LONGITUDE, MAX_LATITUDE, MAX_LONGITUDE).forEach { writeInt(it) }
                    writeShort(TILE_SIZE_PX)
                    writeText("Mercator")
                    writeByte(0) // No optional fields.
                    writeShort(0) // No point tags.
                    writeShort(tags.size)
                    tags.forEach { writeText(it) }
                    writeByte(1) // One part, with levels 0 to 7 stored in level-5 blocks.
                    writeByte(BASE_ZOOM)
                    writeByte(0)
                    writeByte(PART_ZOOM_MAX)
                    writeLong(partStart)
                    writeLong(part.size.toLong())
                }
            return binary {
                writeBytes("mapsforge binary OSM")
                writeInt(fields.size)
                write(fields)
            }
        }
        val headerSize = header(partStart = 0L, fileSize = 0L).size
        return temporaryFolder.newFile().apply {
            writeBytes(header(headerSize.toLong(), (headerSize + part.size).toLong()) + part)
        }
    }

    private fun mapBlock(
        shapes: List<Pair<Int, String>>,
        tags: List<String>,
    ): ByteArray =
        binary {
            (0..PART_ZOOM_MAX).forEach { zoom ->
                writeByte(0) // Points at this level.
                writeByte(shapes.count { it.first == zoom })
            }
            writeByte(0) // No point data before the first way.
            shapes.sortedBy { it.first }.forEach { (_, tag) ->
                val way =
                    binary {
                        writeShort(ALL_SUB_TILES)
                        writeByte(1) // One tag.
                        writeByte(tags.indexOf(tag))
                        writeByte(0) // No name, reference or label position.
                        writeByte(1) // One ring of five points, each stored as the step from the one before.
                        writeByte(5)
                        listOf(-1, 1, 0, 9, -9, 0, 0, -9, 9, 0).forEach { writeSignedStep(it) }
                    }
                writeByte(way.size)
                write(way)
            }
        }

    private fun binary(write: DataOutputStream.() -> Unit): ByteArray {
        val bytes = ByteArrayOutputStream()
        DataOutputStream(bytes).write()
        return bytes.toByteArray()
    }

    private fun DataOutputStream.writeText(text: String) {
        writeByte(text.length)
        writeBytes(text)
    }

    /** One byte of Mapsforge's signed format: six bits of value and a sign bit. */
    private fun DataOutputStream.writeSignedStep(value: Int) {
        writeByte(if (value < 0) SIGN_BIT or -value else value)
    }

    private fun bucketWithTilesAt(vararg zooms: Int): File {
        val bucket = temporaryFolder.newFolder("bucket")
        zooms.forEach { saveTile(bucket, it) }
        return bucket
    }

    private fun saveTile(
        bucket: File,
        zoom: Int,
    ) {
        val column = File(bucket, "$zoom/1")
        assertTrue(column.mkdirs())
        File(column, "1.tile").writeText("tile")
    }

    private fun savedLevels(bucket: File): List<String> =
        bucket
            .listFiles { file -> file.isDirectory }!!
            .map { it.name }
            .sorted()

    private companion object {
        const val FILE_VERSION = 3
        const val MAP_DATE_MS = 1_800_000_000_000L
        const val MIN_LATITUDE = 48_500_000
        const val MIN_LONGITUDE = 10_000
        const val MAX_LATITUDE = 48_900_000
        const val MAX_LONGITUDE = 300_000

        // The squares lie at the north-west corner of the map's only level-5 block.
        const val SHAPE_LATITUDE = 48.9224
        const val SHAPE_LONGITUDE = 0.00001
        const val TILE_SIZE_PX = 256
        const val BASE_ZOOM = 5
        const val PART_ZOOM_MAX = 7
        const val INDEX_BYTES = 5
        const val ALL_SUB_TILES = 0xFFFF
        const val SIGN_BIT = 0x40
    }
}
