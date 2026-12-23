package com.glancemap.glancemapcompanionapp.discovery.bavaria

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.CancellationException

class BavariaConverterTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val everywhere = GridBox(0, 0, 9_000_000, 9_000_000)
    private val walk = TestPiece("7", "weiß auf rot W2 (Achrundweg)", planar(0 to 0, 500 to 1, 1000 to 0))

    @Test
    fun theFileKeepsNamesLengthsAndLinesAndIsSearchedByArea() {
        val far = TestPiece("8", "642", planar(90_000 to 90_000, 90_000 to 91_000))
        val long = TestPiece("9", "König-Ludwig-Weg", planar(0 to 50, 80_000 to 50))
        val file = converted(longDistance = listOf(long), regional = listOf(far), local = listOf(walk))

        assertEquals(3, file.trailCount)
        assertEquals(PUBLISHED, file.publishedAt)
        val near = file.trailsNear(GridBox(600_100, 5_299_990, 600_200, 5_300_010)).single()
        assertEquals("weiß auf rot W2 (Achrundweg)", near.name)
        assertEquals("Gemeinde Beispiel", near.region)
        assertFalse(near.longDistance)
        assertEquals(1000, near.lengthMeters)
        // One metre off the straight way is nothing to keep.
        assertEquals(
            listOf(600_000.0, 601_000.0),
            near.lines
                .single()
                .easts
                .toList(),
        )

        val whole = file.trail(9)!!
        assertTrue(whole.longDistance)
        assertEquals("", whole.region)
        assertNull(file.trail(10))
    }

    @Test
    fun piecesOfOneTrailAreFoundWhereverTheyStandAndNetworksAreLeftOut() {
        val rest = TestPiece("7", walk.name, planar(1000 to 0, 1000 to 1000))
        val network = TestPiece("5", "Wegenetz der Gemeinde", planar(0 to 0, 9 to 9))
        val other = TestPiece("6", "Rundweg", planar(0 to 0, 100 to 0))
        val file = converted(local = listOf(walk, network, other, rest))
        assertEquals(setOf(6, 7), file.trailsNear(everywhere).map { it.id }.toSet())
        assertEquals(2000, file.trail(7)!!.lengthMeters)
        assertEquals(1, file.trail(7)!!.lines.size)
    }

    @Test
    fun manyTrailsAreSpreadOverBlocksAndAllFound() {
        val many =
            (1..3000).map {
                TestPiece("$it", "Weg Nummer $it", planar(it * 50 to it * 20, it * 50 + 40 to it * 20 + 30))
            }
        val file = converted(local = many)
        assertEquals((1..3000).toSet(), file.trailsNear(everywhere).map { it.id }.toSet())
        assertEquals("Weg Nummer 1234", file.trail(1234)!!.name)
    }

    @Test
    fun aFileThatIsNotAsExpectedIsRefused() {
        refused { name, bytes -> bytes.takeUnless { name.endsWith("Wanderwege.shp") } }
        refused { name, bytes -> if (name.endsWith(".prj")) "PROJCS[\"Other\"]".toByteArray() else bytes }
        refused { name, bytes -> if (name.endsWith(".cpg")) "1252".toByteArray() else bytes }
        // Cut short, and counts that promise more than there is.
        refused { name, bytes -> if (name == LOCAL_SHAPES) bytes.copyOf(bytes.size - 8) else bytes }
        refused { name, bytes -> if (name == LOCAL_SHAPES) bytes.with(108 + 40, Int.MAX_VALUE) else bytes }
        refused { name, bytes -> if (name == LOCAL_SHAPES) bytes.with(108 + 36, -1) else bytes }
        refused { name, bytes -> if (name == LOCAL_SHAPES) bytes.with(104, -1) else bytes }
        refused { name, bytes -> if (name == LOCAL_TABLE) bytes.with(4, Int.MAX_VALUE) else bytes }
        // A point outside Bavaria, or no number at all.
        refused { name, bytes -> if (name == LOCAL_SHAPES) bytes.with(108 + 48 + 4, 0x7FF80000) else bytes }
    }

    @Test
    fun aDamagedOrUnfinishedFileIsNotOpened() {
        converted(local = listOf(walk))
        val bytes = target().readBytes()
        target().writeBytes(bytes.copyOf(bytes.size - 1))
        assertNull(BavariaTrailFile.open(target()))
        target().writeBytes(bytes.also { it[20] = 99 })
        assertNull(BavariaTrailFile.open(target()))
        target().delete()
        assertNull(BavariaTrailFile.open(target()))
    }

    @Test
    fun itReportsItsProgressAndStopsWhenAsked() {
        val shares = mutableListOf<Float>()
        val pieces = List(200) { TestPiece("$it", "Weg", planar(0 to 0, 9 to 9)) }
        val archive = bavariaArchive(folder.newFile(), local = pieces)
        BavariaConverter { shares += it }.convert(archive, target(), PUBLISHED)
        assertEquals(shares.sorted(), shares)
        assertTrue(shares.all { it in 0f..1f })

        target().delete()
        val stopping = BavariaConverter { throw CancellationException() }
        val stopped = runCatching { stopping.convert(archive, target(), PUBLISHED) }
        assertTrue(stopped.exceptionOrNull() is CancellationException)
        assertFalse(target().exists())
    }

    private fun converted(
        longDistance: List<TestPiece> = emptyList(),
        regional: List<TestPiece> = emptyList(),
        local: List<TestPiece> = emptyList(),
    ): BavariaTrailFile {
        val archive = bavariaArchive(folder.newFile(), longDistance, regional, local)
        BavariaConverter {}.convert(archive, target(), PUBLISHED)
        return BavariaTrailFile.open(target())!!
    }

    private fun refused(change: (name: String, bytes: ByteArray) -> ByteArray?) {
        val archive = bavariaArchive(folder.newFile(), local = listOf(walk), change = change)
        val result = runCatching { BavariaConverter {}.convert(archive, target(), PUBLISHED) }
        assertTrue("$result", result.exceptionOrNull() is BavariaFileException)
        assertFalse(target().exists())
    }

    private fun ByteArray.with(
        at: Int,
        value: Int,
    ) = copyOf().also {
        val order = if (at == 104) ByteOrder.BIG_ENDIAN else ByteOrder.LITTLE_ENDIAN
        ByteBuffer.wrap(it).order(order).putInt(at, value)
    }

    private fun target() = folder.root.resolve("trails.bin")

    private companion object {
        const val PUBLISHED = 1_764_557_280_000L
        const val LOCAL_SHAPES = "Oertliche_Wanderwege/Oertliche_Wanderwege.shp"
        const val LOCAL_TABLE = "Oertliche_Wanderwege/Oertliche_Wanderwege.dbf"
    }
}
