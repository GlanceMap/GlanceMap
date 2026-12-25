package com.glancemap.glancemapcompanionapp.map.conditions

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.nio.ByteBuffer
import java.time.Instant
import java.time.LocalDate
import java.util.zip.CRC32
import java.util.zip.DeflaterOutputStream

class SnowCoverTest {
    private val day = LocalDate.parse("2026-12-24")

    /** Around the Matterhorn, two pixels wide. */
    private val alps = RadarMapTile(8, 133, 91, size = 2)

    private fun lookBack(
        tile: RadarMapTile,
        vararg days: List<ByteArray>,
    ): SnowLookBack {
        val lookBack = SnowLookBack(tile)
        days.forEachIndexed { back, pictures -> lookBack.add(day.minusDays(back.toLong()), pictures) }
        return lookBack
    }

    private fun cells(vararg cells: Byte): ByteArray = cells

    private fun all(cell: Byte): List<ByteArray> = listOf(ByteArray(4) { cell })

    @Test
    fun snowTurnsDarkWhenTheLastTwoClearDaysAgree() {
        val newest = cells(SNOW_SEEN, SNOW_SEEN, SNOW_NONE, SNOW_UNSEEN)
        val older = cells(SNOW_SEEN, SNOW_NONE, SNOW_SEEN, SNOW_UNSEEN)
        val shown = lookBack(alps, listOf(newest), listOf(older))
        assertArrayEquals(intArrayOf(SNOW_COLOR, MAYBE_SNOW_COLOR, 0, NO_RADAR_COLOR), shown.colors())
        assertFalse(shown.decided)
    }

    @Test
    fun cloudyDaysAreSkippedNotCounted() {
        val seenTwice = lookBack(alps, all(SNOW_UNSEEN), all(SNOW_SEEN), all(SNOW_UNSEEN), all(SNOW_SEEN))
        assertArrayEquals(IntArray(4) { SNOW_COLOR }, seenTwice.colors())
        assertTrue(seenTwice.decided)
        val seenOnce = lookBack(alps, all(SNOW_UNSEEN), all(SNOW_SEEN))
        assertArrayEquals(IntArray(4) { MAYBE_SNOW_COLOR }, seenOnce.colors())
        assertFalse(seenOnce.decided)
    }

    @Test
    fun olderDaysNeverChangeADecidedSpot() {
        assertArrayEquals(IntArray(4), lookBack(alps, all(SNOW_NONE), all(SNOW_SEEN), all(SNOW_SEEN)).colors())
        val melted = lookBack(alps, all(SNOW_SEEN), all(SNOW_NONE), all(SNOW_SEEN))
        assertArrayEquals(IntArray(4) { MAYBE_SNOW_COLOR }, melted.colors())
    }

    @Test
    fun oneSatelliteThatSeesBareGroundOrWaterDecidesTheDay() {
        val pictures =
            listOf(
                cells(SNOW_SEEN, SNOW_SEEN, SNOW_UNSEEN, SNOW_SEEN),
                cells(SNOW_NONE, SNOW_WATER, SNOW_SEEN, SNOW_SEEN),
            )
        val shown = lookBack(alps, pictures, all(SNOW_SEEN))
        assertArrayEquals(intArrayOf(0, 0, SNOW_COLOR, SNOW_COLOR), shown.colors())
    }

    @Test
    fun snowIsNotBelievedWhereTheWinterSunStaysTooLow() {
        val scotland = RadarMapTile(8, 124, 78, size = 2)
        assertFalse(SnowLookBack(scotland).canBeSeenOn(day))
        val pictures = all(SNOW_SEEN)
        assertArrayEquals(IntArray(4) { NO_RADAR_COLOR }, lookBack(scotland, pictures, pictures).colors())
        assertTrue(SnowLookBack(scotland).canBeSeenOn(LocalDate.parse("2026-02-01")))
        assertTrue(SnowLookBack(alps).canBeSeenOn(day))
        // The south has its winter in June.
        assertTrue(snowCanBeSeen(Math.toRadians(-57.0), day))
        assertFalse(snowCanBeSeen(Math.toRadians(-57.0), LocalDate.parse("2026-06-21")))
    }

    @Test
    fun addressesCarryTheDayAndStopAtTheFinestZoom() {
        assertEquals("https://$SNOW_TILE_HOST/2026-12-24/{z}/{x}/{y}.png", snowTileTemplate(day))
        assertEquals(day to RadarMapTile(8, 133, 91), snowTilePath("/2026-12-24/8/133/91.png"))
        listOf("/2026-12-24/9/266/182.png", "/2026-13-24/8/133/91.png", "/8/133/91.png").forEach {
            assertNull(snowTilePath(it))
        }
        assertEquals(
            "https://gibs.earthdata.nasa.gov/wmts/epsg3857/best/VIIRS_NOAA21_NDSI_Snow_Cover/default/" +
                "2026-12-24/GoogleMapsCompatible_Level8/8/91/133.png",
            snowSourceUrl(snowSatellites[1], day, RadarMapTile(8, 133, 91)),
        )
    }

    @Test
    fun anImageIsShownForAWeekAndCreditsNasa() {
        val image = requireNotNull(snowImage(day, Instant.parse("2026-12-24T12:00:00Z")))
        assertEquals(PhoneConditionsLayer.SNOW, image.layer)
        assertEquals(day, image.day)
        assertEquals(8, image.layer.maxZoom)
        assertEquals(Instant.parse("2027-01-01T00:00:00Z"), image.expiresAt)
        assertNotNull(snowImage(day, image.expiresAt.minusMillis(1)))
        assertNull(snowImage(day, image.expiresAt))
        assertNull(snowImage(day, Instant.parse("2026-12-23T23:59:59Z")))
        assertTrue(phoneConditionsAttribution(image).contains("NASA GIBS"))
    }

    /** NOAA-20 over the Bernese Alps and the Swiss Plateau on 23 December 2026, mostly under cloud. */
    @Test
    fun aRealTileKeepsCloudBareGroundAndWaterApart() {
        val png = requireNotNull(javaClass.getResource("/snow/noaa20-2026-12-23-8-133-90.png")).readBytes()
        val counts = readSnowPicture(png).groupBy { it }.mapValues { it.value.size }
        assertEquals(mapOf(SNOW_UNSEEN to 64_003, SNOW_NONE to 1_139, SNOW_SEEN to 330, SNOW_WATER to 64), counts)
    }

    @Test
    fun everyRowFilterIsUndone() {
        val wanted = byteArrayOf(0, 1, 2, 3, 3, 2, 1, 0, 1, 1, 2, 2, 3, 0, 3, 0, 2, 2, 1, 1, 0, 1, 2, 3, 3)
        val meaning = byteArrayOf(SNOW_UNSEEN, SNOW_NONE, SNOW_SEEN, SNOW_WATER)
        val expected = ByteArray(wanted.size) { meaning[wanted[it].toInt()] }
        assertArrayEquals(expected, readSnowPicture(png(wanted, size = 5), size = 5))
    }

    @Test
    fun otherOrDamagedFilesAreRefused() {
        val good = png(ByteArray(25), size = 5)
        listOf(
            ByteArray(0),
            "<html>Service unavailable</html>".toByteArray(),
            good.copyOf(good.size / 2),
            png(ByteArray(25), size = 5, format = byteArrayOf(8, 6, 0, 0, 0)),
            png(ByteArray(25), size = 5, rowsKept = 3),
        ).forEach { bytes -> assertThrows(IOException::class.java) { readSnowPicture(bytes, size = 5) } }
        assertThrows(IOException::class.java) { readSnowPicture(good) }
    }

    /** A palette PNG whose rows use the filters 0 to 4 in turn. */
    private fun png(
        cells: ByteArray,
        size: Int,
        format: ByteArray = byteArrayOf(8, 3, 0, 0, 0),
        rowsKept: Int = size,
    ): ByteArray {
        fun cell(
            row: Int,
            column: Int,
        ) = if (row < 0 || column < 0) 0 else cells[row * size + column].toInt()

        val packed = ByteArrayOutputStream()
        DeflaterOutputStream(packed).use { out ->
            for (row in 0 until rowsKept) {
                out.write(row % 5)
                for (column in 0 until size) {
                    val left = cell(row, column - 1)
                    val up = cell(row - 1, column)
                    val corner = cell(row - 1, column - 1)
                    val guess = left + up - corner
                    val nearest = listOf(left, up, corner).minBy { kotlin.math.abs(guess - it) }
                    out.write(cell(row, column) - listOf(0, left, up, (left + up) / 2, nearest)[row % 5])
                }
            }
        }
        val header =
            ByteBuffer
                .allocate(13)
                .putInt(size)
                .putInt(size)
                .put(format)
                .array()
        // Cloud, bare ground, snow, water.
        val palette = intArrayOf(0, 191, 255, 0, 255, 0, 240, 150, 140, 0, 0, 255).map(Int::toByte).toByteArray()
        val alpha = byteArrayOf(0, 0, -1, 0)
        return ByteArrayOutputStream().use { out ->
            out.write(byteArrayOf(-119, 80, 78, 71, 13, 10, 26, 10))
            out.write(chunk("IHDR", header))
            out.write(chunk("PLTE", palette))
            out.write(chunk("tRNS", alpha))
            out.write(chunk("IDAT", packed.toByteArray()))
            out.write(chunk("IEND", ByteArray(0)))
            out.toByteArray()
        }
    }

    private fun chunk(
        name: String,
        data: ByteArray,
    ): ByteArray {
        val body = name.toByteArray(Charsets.US_ASCII) + data
        val sum = CRC32().apply { update(body) }.value.toInt()
        return ByteBuffer
            .allocate(body.size + 8)
            .putInt(data.size)
            .put(body)
            .putInt(sum)
            .array()
    }
}
