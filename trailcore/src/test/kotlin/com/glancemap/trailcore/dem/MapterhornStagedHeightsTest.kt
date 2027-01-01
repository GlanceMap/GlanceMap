package com.glancemap.trailcore.dem

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.DataInputStream
import java.io.File
import java.util.zip.ZipFile
import kotlin.math.abs

class MapterhornStagedHeightsTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val plan = MapterhornHgtPlan(HgtTileId(45, 6), HgtResolution.STANDARD)
    private val target by lazy { File(folder.root, "N45/N45E006.hgt.zip") }
    private var decoded = 0

    @Test
    fun oneTileGivesTheHeightThatTheFinishedFileHas() {
        val staging = MapterhornHgtStaging(target, plan)
        staging.prepare()
        // Rows and columns of the HGT grid, 1200 to a degree.
        val points = listOf(100 to 130, 411 to 777, 1000 to 1033)
        val heights = MapterhornStagedHeights(::decode)
        val early =
            points.map { (row, column) ->
                val latitude = 46.0 - row / 1200.0
                val longitude = 6.0 + column / 1200.0
                assertNull(heights.heightAt(target, plan.zoom, latitude, longitude))
                download(staging, mapterhornTileAt(latitude, longitude, plan.zoom))
                heights.heightAt(target, plan.zoom, latitude, longitude)!!
            }

        staging.pending().forEach { download(staging, it) }
        val output = File(folder.root, "out")
        staging.convert(output, decode = ::decode)
        val finished = ZipFile(output).use { it.getInputStream(it.entries().nextElement()).readBytes() }
        points.zip(early).forEach { (point, height) ->
            val at = (point.first * 1201 + point.second) * 2L
            val expected = DataInputStream(finished.inputStream()).apply { skipBytes(at.toInt()) }.readShort()
            assertTrue("$height instead of $expected at $point", abs(height - expected) <= 1)
        }
    }

    @Test
    fun theLatestTileIsReadOnceAndForgottenWhenCleared() {
        val staging = MapterhornHgtStaging(target, plan)
        staging.prepare()
        download(staging, mapterhornTileAt(45.92, 6.87, plan.zoom))
        val heights = MapterhornStagedHeights(::decode)

        heights.heightAt(target, plan.zoom, 45.92, 6.87)
        heights.heightAt(target, plan.zoom, 45.921, 6.871)
        assertEquals(1, decoded)

        heights.clear()
        staging.directory.deleteRecursively()
        assertNull(heights.heightAt(target, plan.zoom, 45.92, 6.87))
    }

    private fun download(
        staging: MapterhornHgtStaging,
        id: MapterhornTileId,
    ) = staging.tileFile(id).writeText("${id.x}-${id.y}")

    /** A slope over all tiles, so that a wrong tile or pixel gives another height. */
    private fun decode(file: File): FloatArray {
        decoded++
        val (x, y) = file.readText().split("-").map { it.toInt() }
        val size = MAPTERHORN_TILE_SIZE
        return FloatArray(size * size) {
            ((x - plan.tileXRange.first) * size + it % size) * 0.5f +
                ((y - plan.tileYRange.first) * size + it / size) * 0.7f
        }
    }
}
