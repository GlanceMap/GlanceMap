package com.glancemap.glancemapcompanionapp.map.conditions

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.time.Instant
import java.util.zip.DeflaterOutputStream

class OperaRadarTest {
    private val now = Instant.parse("2026-12-22T21:19:50Z")

    @Test
    fun theNewestFrameThatIsNotTooOldIsUsed() {
        val list =
            listOf("20261222T2055@0@DBZH", "20261222T2110@0@DBZH", "20261222T2115@0@RATE", "20261222T2125@0@DBZH")
                .joinToString("") { "<Key>2026/12/22/OPERA/COMP/OPERA@$it.tiff</Key>" }
        assertEquals(Instant.parse("2026-12-22T21:10:00Z"), parseOperaFrame(list, now))
        assertNull(parseOperaFrame(list, now.plusSeconds(3_600)))
        assertNull(parseOperaFrame("<Error/>", now))
    }

    @Test
    fun justAfterMidnightTheDayBeforeIsListedToo() {
        assertEquals(1, operaFrameListUrls(now).size)
        val urls = operaFrameListUrls(Instant.parse("2026-12-23T00:04:00Z"))
        val days = urls.map { it.substringAfter("100&").take(18) }
        assertEquals(listOf("prefix=2026/12/23/", "prefix=2026/12/22/"), days)
        assertTrue(urls.all { it.endsWith("OPERA@20261222T2344") })
        assertEquals(
            "https://$OPERA_RADAR_HOST/openradar-24h/2026/12/22/OPERA/COMP/OPERA@20261222T2110@0@DBZH.tiff",
            operaFrameUrl(Instant.parse("2026-12-22T21:10:00Z")),
        )
    }

    @Test
    fun tileAddressesCarryTheFrame() {
        val frame = Instant.parse("2026-12-22T21:10:00Z")
        assertEquals("https://$OPERA_TILE_HOST/20261222T2110/{z}/{x}/{y}.png", operaRadarTileTemplate(frame))
        assertEquals(frame to RadarMapTile(7, 66, 43), operaTilePath("/20261222T2110/7/66/43.png"))
        listOf("/20261222T2110/10/66/43.png", "/20261399T2110/7/66/43.png", "/7/66/43.png").forEach {
            assertNull(operaTilePath(it))
        }
    }

    @Test
    fun theGridIsCentredOnItsOwnOriginAndKeepsNorthUpThere() {
        val (east, south) = at(55.0, 10.0)
        assertEquals(1_950_000.0, east, 0.01)
        assertEquals(2_100_000.0, south, 0.01)
        // One degree of latitude at 55 degrees north is 111.33 km; a hundredth of longitude is 640 m.
        assertEquals(2_100_000.0 - 1_113.3, at(55.01, 10.0).second, 0.5)
        assertEquals(1_950_000.0 + 639.9, at(55.0, 10.01).first, 0.5)
    }

    @Test
    fun tilesUseTheResolutionTheyNeed() {
        val levels = parseOperaRadarLevels(radarFile(8 to 8, 4 to 4, 2 to 2).first)
        assertEquals(8, levels.forPixelsOf(100.0).width)
        assertEquals(4, levels.forPixelsOf(1_000_000.0).width)
        assertEquals(2, levels.forPixelsOf(5_000_000.0).width)
    }

    @Test
    fun blocksAreFoundAndDecoded() {
        val (file, dbz) = radarFile(8 to 8)
        val level = parseOperaRadarLevels(file).single()
        val corners = listOf(0 to 0, 4 to 0, 0 to 4, 7 to 7)
        assertEquals(listOf(0, 1, 2, 3), corners.map { level.blockAt(it.first, it.second) })
        val bytes = requireNotNull(level.bytesOf(3))
        val cells = decodeOperaRadarBlock(file.copyOfRange(bytes.first.toInt(), bytes.last.toInt() + 1), level)
        assertArrayEquals(ByteArray(16) { radarCell(dbz[it % dbz.size]) }, cells)
        assertThrows(IOException::class.java) { decodeOperaRadarBlock(ByteArray(20), level) }
    }

    @Test
    fun anUnknownFileIsRefused() {
        val file = radarFile(8 to 8).first
        listOf(ByteArray(0), "<Error/>".toByteArray(), file.copyOf(60)).forEach {
            assertThrows(IOException::class.java) { parseOperaRadarLevels(it) }
        }
        assertThrows(IOException::class.java) { parseOperaRadarLevels(radarFile(8 to 8, compression = 5).first) }
    }

    @Test
    fun noRadarDryAndRainLookDifferent() {
        assertEquals(NO_RADAR_COLOR, radarColor(radarCell(-9_999_000f)))
        assertEquals(0, radarColor(radarCell(Float.NaN)))
        assertEquals(0, radarColor(radarCell(-31.5f)))
        assertEquals(0, radarColor(radarCell(9.9f)))
        assertEquals(0xFF01A0F6.toInt(), radarColor(radarCell(10f)))
        assertEquals(0xFFFFFF00.toInt(), radarColor(radarCell(36f)))
        assertEquals(0xFFFFFFFF.toInt(), radarColor(radarCell(300f)))
    }

    @Test
    fun aTileOutsideTheGridStaysClear() {
        val level = parseOperaRadarLevels(radarFile(8 to 8).first).single()
        val rain = ByteArray(16) { 30 }
        assertTrue(operaTilePixels(RadarMapTile(5, 5, 12), level) { rain }.all { it == 0 })
        assertTrue(operaTilePixels(RadarMapTile(7, 66, 43), level) { rain }.all { it == radarColor(30) })
        assertTrue(operaTilePixels(RadarMapTile(7, 66, 43), level) { null }.all { it == NO_RADAR_COLOR })
    }

    private fun at(
        latitude: Double,
        longitude: Double,
    ): Pair<Double, Double> =
        OperaRadarGrid
            .Parallel(Math.toRadians(latitude))
            .at(OperaRadarGrid.Meridian(Math.toRadians(longitude)))

    /** A file with the given [sizes], in blocks of 4 by 4 cells that repeat the returned values. */
    private fun radarFile(
        vararg sizes: Pair<Int, Int>,
        compression: Int = 8,
    ): Pair<ByteArray, FloatArray> {
        val dbz = floatArrayOf(-9_999_000f, Float.NaN, 12f, 47.6f)
        val values = ByteBuffer.allocate(4 * 4 * 8).order(ByteOrder.LITTLE_ENDIAN)
        repeat(16) { values.putFloat(dbz[it % dbz.size]).putFloat(1f) }
        val packed = ByteArrayOutputStream()
        DeflaterOutputStream(packed).use { it.write(values.array()) }
        val block = packed.toByteArray()
        val file = ByteBuffer.allocate(4_096 + block.size).order(ByteOrder.LITTLE_ENDIAN)
        file.putShort(0x4949).putShort(42).putInt(8)
        sizes.forEachIndexed { index, (width, height) ->
            val blocks = (width + 3) / 4 * ((height + 3) / 4)
            val lists = 2_048 + index * 256
            val offsets = if (blocks == 1) 4_096 else lists
            val lengths = if (blocks == 1) block.size else lists + 128
            val tags =
                listOf(
                    listOf(256, 3, 1, width),
                    listOf(257, 3, 1, height),
                    listOf(258, 3, 1, 32),
                    listOf(259, 3, 1, compression),
                    listOf(277, 3, 1, 2),
                    listOf(284, 3, 1, 1),
                    listOf(322, 3, 1, 4),
                    listOf(323, 3, 1, 4),
                    listOf(324, 4, blocks, offsets),
                    listOf(325, 4, blocks, lengths),
                    listOf(339, 3, 1, 3),
                )
            file.putShort(tags.size.toShort())
            tags.forEach { tag ->
                file.putShort(tag[0].toShort()).putShort(tag[1].toShort())
                file.putInt(tag[2]).putInt(tag[3])
            }
            file.putInt(if (index == sizes.lastIndex) 0 else file.position() + 4)
            repeat(blocks) { file.putInt(lists + it * 4, 4_096).putInt(lists + 128 + it * 4, block.size) }
        }
        block.forEachIndexed { index, byte -> file.put(4_096 + index, byte) }
        return file.array() to dbz
    }
}
