package com.glancemap.trailcore.dem

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

class MapterhornHgtStagingTest {
    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun gzipArchiveCarriesTheMarkerAndReadsBackWithStandardGzip() {
        val file = File(folder.root, "N45E006.hgt.gz")
        val body = ByteArray(1201 * 1201 * 2) { (it % 251).toByte() }
        openHgtArchive(file.outputStream(), file.name, mapterhornHgtMarker(11)).use { it.write(body) }

        assertArrayEquals(body, GZIPInputStream(file.inputStream()).use { it.readBytes() })
        assertEquals("glancemap-dem source=mapterhorn version=1 zoom=11", readHgtMarker(file))
        assertTrue(isCurrentMapterhornHgt(file))
    }

    @Test
    fun zipArchiveHasOneHgtEntryAndTheMarker() {
        val file = File(folder.root, "N45E006.hgt.zip")
        val body = ByteArray(1201 * 1201 * 2) { (it % 7).toByte() }
        openHgtArchive(file.outputStream(), file.name, mapterhornHgtMarker(10)).use { it.write(body) }

        ZipFile(file).use { zip ->
            val entries = zip.entries().toList()
            assertEquals(listOf("N45E006.hgt"), entries.map { it.name })
            assertEquals(body.size.toLong(), entries.single().size)
            assertArrayEquals(body, zip.getInputStream(entries.single()).use { it.readBytes() })
        }
        assertTrue(isCurrentMapterhornHgt(file))
    }

    @Test
    fun olderDownloadsCarryNoMarker() {
        val gzip = File(folder.root, "N45E006.hgt.gz")
        GZIPOutputStream(gzip.outputStream()).use { it.write(ByteArray(16)) }
        val zip = File(folder.root, "N45E006.hgt.zip")
        ZipOutputStream(zip.outputStream()).use { out ->
            out.putNextEntry(java.util.zip.ZipEntry("N45E006.hgt"))
            out.write(ByteArray(16))
        }
        val plain = File(folder.root, "N45E006.hgt").apply { writeBytes(ByteArray(16)) }
        val broken = File(folder.root, "N46E006.hgt.gz").apply { writeBytes(byteArrayOf(1, 2, 3)) }

        listOf(gzip, zip, plain, broken).forEach { file ->
            assertNull(file.name, readHgtMarker(file))
            assertFalse(file.name, isCurrentMapterhornHgt(file))
        }
    }

    @Test
    fun stagingResumesWithTheMissingTilesAndConverts() {
        val target = File(folder.newFolder("dem", "N45"), "N45E006.hgt.zip")
        val plan = MapterhornHgtPlan(HgtTileId(45, 6), HgtResolution.STANDARD)
        val staging = MapterhornHgtStaging(target, plan)
        staging.prepare()
        val first = plan.tiles.first()
        staging.partFile(first).writeBytes(byteArrayOf(1))
        staging.complete(first)
        staging.markNotFound(plan.tiles[1])

        assertEquals(plan.tiles.drop(2), staging.pending())
        assertFalse(staging.allNotFound())
        plan.tiles.drop(2).forEach { id ->
            staging.partFile(id).writeBytes(byteArrayOf(1))
            staging.complete(id)
        }

        val output = File(target.parentFile, ".N45E006.hgt.zip.part")
        val stats = staging.convert(output) { FloatArray(MAPTERHORN_TILE_SIZE * MAPTERHORN_TILE_SIZE) { 812f } }

        assertTrue(stats.hasLand)
        ZipFile(output).use { zip ->
            assertEquals(
                1201L * 1201L * 2L,
                zip
                    .entries()
                    .toList()
                    .single()
                    .size,
            )
        }
        assertTrue(isCurrentMapterhornHgt(File(target.parentFile, "copy.hgt.zip").also(output::copyTo)))
        staging.clear()
        assertFalse(staging.directory.exists())
    }

    @Test
    fun fineTilesAlsoBuildTheStandardFileUnderItsOwnName() {
        val target = File(folder.newFolder("mapterhorn_fine", "N45"), "N45E006.mbtiles")
        val plan = MapterhornHgtPlan(HgtTileId(45, 6), HgtResolution.STANDARD, MAPTERHORN_FINE_ZOOM)
        assertEquals(MAPTERHORN_FINE_ZOOM, plan.zoom)
        assertEquals(1201, plan.samplesPerSide)
        // Four times the zoom-10 tiles across, plus the bilinear border.
        assertEquals(2116..2127, plan.tileXRange)
        val staging = MapterhornHgtStaging(target, plan)
        staging.prepare()
        plan.tiles.forEach { id ->
            staging.partFile(id).writeBytes(byteArrayOf(1))
            staging.complete(id)
        }
        val output = File(staging.directory, "standard.part")
        val stats =
            staging.convert(output, "N45E006.hgt.zip") {
                FloatArray(MAPTERHORN_TILE_SIZE * MAPTERHORN_TILE_SIZE) { 812f }
            }
        assertTrue(stats.hasLand)
        ZipFile(output).use { zip ->
            val entry = zip.entries().toList().single()
            assertEquals("N45E006.hgt", entry.name)
            assertEquals(1201L * 1201L * 2L, entry.size)
            assertEquals(mapterhornHgtMarker(MAPTERHORN_FINE_ZOOM), zip.comment)
        }
    }

    @Test
    fun undecodableTileIsDeletedSoTheNextAttemptFetchesIt() {
        val target = File(folder.newFolder("dem1"), "N45E006.hgt.gz")
        val plan = MapterhornHgtPlan(HgtTileId(45, 6), HgtResolution.STANDARD)
        val staging = MapterhornHgtStaging(target, plan)
        staging.prepare()
        plan.tiles.forEach { id ->
            staging.partFile(id).writeBytes(byteArrayOf(1))
            staging.complete(id)
        }

        val failure = runCatching { staging.convert(File(folder.root, "out.part")) { null } }.exceptionOrNull()

        assertTrue(failure is IOException)
        assertEquals(listOf(plan.tiles.first()), staging.pending())
    }

    @Test
    fun everyTileMissingMeansNoData() {
        val target = File(folder.newFolder("sea"), "N40W030.hgt.zip")
        val staging = MapterhornHgtStaging(target, MapterhornHgtPlan(HgtTileId(40, -30), HgtResolution.STANDARD))
        staging.prepare()
        staging.plan.tiles.forEach(staging::markNotFound)

        assertTrue(staging.allNotFound())
        assertTrue(staging.pending().isEmpty())
    }
}
