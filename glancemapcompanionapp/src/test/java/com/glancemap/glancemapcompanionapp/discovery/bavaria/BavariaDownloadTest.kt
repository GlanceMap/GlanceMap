package com.glancemap.glancemapcompanionapp.discovery.bavaria

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException

/** The download without a server: what is kept, what is dropped, and that the trails in use are never at risk. */
class BavariaDownloadTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val server = FakeServer()
    private val steps = mutableListOf<BavariaStep>()
    private var free = 1_000_000_000L

    @Before
    fun publish() {
        server.publish(archive("Achrundweg"), at = 1000)
    }

    @Test
    fun aFinishedDownloadLeavesOnlyTheTrails() {
        download()
        assertEquals(1, trails().trailCount)
        assertEquals(1000L, trails().publishedAt)
        assertEquals(listOf("trails.bin"), files())
        assertEquals(BavariaStep.Waiting, steps.first())
        assertEquals(server.bytes.size.toLong(), (steps[1] as BavariaStep.Downloading).total)
        assertTrue(steps.last() is BavariaStep.Converting)
    }

    @Test
    fun aBrokenConnectionGoesOnWhereItStopped() {
        server.stopsAfter = 300
        assertEquals(BavariaProblem.NETWORK, problem())
        assertEquals(300L, subject().partialBytes())
        assertNull(subject().installed())

        server.stopsAfter = null
        download()
        assertEquals(listOf(0L, 300L), server.askedFrom)
        assertEquals(1, trails().trailCount)
    }

    @Test
    fun aFileThatChangedOnTheServerIsFetchedFromItsStart() {
        server.stopsAfter = 300
        problem()
        server.stopsAfter = null
        server.publish(archive("Achrundweg", "Seeweg"), at = 2000)
        download()
        assertEquals(listOf(0L, 0L), server.askedFrom)
        assertEquals(2, trails().trailCount)
        assertEquals(2000L, trails().publishedAt)
    }

    @Test
    fun withoutAnAnswerNothingStarts() {
        server.reachable = false
        assertEquals(BavariaProblem.NETWORK, problem())
        assertTrue(server.askedFrom.isEmpty())
    }

    @Test
    fun aWholeArchiveIsConvertedEvenWithoutANetwork() {
        val stopped = runCatching { download { if (it is BavariaStep.Converting) throw CancellationException() } }
        assertTrue(stopped.isFailure)
        assertTrue(File(folder.root, "download.zip").exists())
        server.reachable = false
        download()
        assertEquals(1, trails().trailCount)
        assertEquals(1, server.askedFrom.size)
    }

    @Test
    fun tooLittleRoomIsSaidBeforeTheDownload() {
        free = 40_000_000
        assertEquals(BavariaProblem.SPACE, problem())
        assertTrue(server.askedFrom.isEmpty())
    }

    @Test
    fun aBadFileIsDroppedAndTheTrailsInUseStay() {
        download()
        val good = File(folder.root, "trails.bin").readBytes()
        server.publish(ByteArray(5000) { 7 }, at = 2000)
        assertEquals(BavariaProblem.FILE, problem())
        assertEquals(listOf("trails.bin"), files())
        assertTrue(good.contentEquals(File(folder.root, "trails.bin").readBytes()))

        // Larger than this file can be: it is not even asked for.
        server.tells = BavariaRemoteFile(5_000_000_000, 3000)
        assertEquals(BavariaProblem.FILE, problem())
        assertEquals(2, server.askedFrom.size)
    }

    @Test
    fun aNewerFileReplacesTheOldOneOnlyWhenItIsReady() {
        assertNull(runBlocking { subject().hasNewer() })
        download()
        assertEquals(false, runBlocking { subject().hasNewer() })
        server.publish(archive("Achrundweg", "Seeweg"), at = 2000)
        assertEquals(true, runBlocking { subject().hasNewer() })

        val during = mutableListOf<Int>()
        download { during += trails().trailCount }
        assertEquals(setOf(1), during.toSet())
        assertEquals(2, trails().trailCount)
        server.reachable = false
        assertNull(runBlocking { subject().hasNewer() })
    }

    @Test
    fun forgettingADownloadKeepsTheTrailsAndDeletingRemovesThem() {
        download()
        server.publish(archive("Seeweg"), at = 2000)
        server.stopsAfter = 300
        problem()
        assertTrue(subject().partialBytes() > 0)
        subject().discard()
        assertEquals(listOf("trails.bin"), files())
        subject().delete()
        assertNull(subject().installed())
        assertTrue(files().isEmpty())
    }

    @Test
    fun aDamagedArchiveIsNoticedByItsChecksum() {
        val bytes = archive("Achrundweg")
        // The ZIP lists its entries at its end, each checksum 30 bytes before the name.
        val at = String(bytes, Charsets.ISO_8859_1).lastIndexOf("Oertliche_Wanderwege/Oertliche_Wanderwege.dbf") - 30
        bytes[at] = (bytes[at] + 1).toByte()
        server.publish(bytes, at = 2000)
        assertEquals(BavariaProblem.FILE, problem())
        assertFalse(File(folder.root, "trails.bin").exists())
    }

    private fun subject() = BavariaDownload(folder.root, server, { free })

    private fun download(onStep: (BavariaStep) -> Unit = { steps += it }) = runBlocking { subject().run(onStep) }

    private fun problem() = (runCatching { download() }.exceptionOrNull() as? BavariaDownloadException)?.problem

    private fun trails() = subject().installed()!!

    private fun files() =
        folder.root
            .list()!!
            .sorted()

    private fun archive(vararg names: String): ByteArray {
        val pieces = names.mapIndexed { index, name -> TestPiece("$index", name, planar(0 to index, 900 to index)) }
        val file = File.createTempFile("bavaria", ".zip")
        return bavariaArchive(file, local = pieces).readBytes().also { file.delete() }
    }
}

private class FakeServer : BavariaTransfer {
    var bytes = ByteArray(0)
    var tells: BavariaRemoteFile? = null
    var reachable = true
    var stopsAfter: Int? = null
    val askedFrom = mutableListOf<Long>()

    fun publish(
        bytes: ByteArray,
        at: Long,
    ) {
        this.bytes = bytes
        tells = BavariaRemoteFile(bytes.size.toLong(), at)
    }

    override suspend fun published() = tells.takeIf { reachable }

    override suspend fun download(
        partial: File,
        onBytes: (Long) -> Unit,
    ) {
        val from = partial.length()
        askedFrom += from
        partial.appendBytes(bytes.copyOfRange(from.toInt(), stopsAfter ?: bytes.size))
        onBytes(partial.length())
        if (stopsAfter != null) throw IOException("fixture")
    }
}
