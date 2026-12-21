package com.glancemap.glancemapcompanionapp.map.offline.bundle

import com.glancemap.glancemapcompanionapp.testing.InMemorySharedPreferences
import com.glancemap.trailcore.dem.mapterhornHgtMarker
import com.glancemap.trailcore.dem.openHgtArchive
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.mapsforge.core.model.BoundingBox

@OptIn(ExperimentalCoroutinesApi::class)
class PhoneMapDataUpdateCheckerTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val source = PhoneOfflineDemSource.STANDARD
    private val records = PhoneOfflineRemoteFileRecords(InMemorySharedPreferences())
    private val server = mutableMapOf<String, PhoneOfflineRemoteFileMetadata?>()

    @Test
    fun filesDownloadedWithARecordAreUpToDateWhileTheServerCopyIsTheSame() =
        runBlocking {
            val tile = installed("N45E006", "tile")
            records.record(tile.local, served(tile, etag = "a", length = 4))

            val result = checker().check(listOf(tile)) { _, _ -> }

            assertEquals(PhoneMapDataUpdateOutcome.UP_TO_DATE, result.outcome)
        }

    @Test
    fun aNewerServerCopyIsReportedAndOnlyThatFileIsDownloaded() =
        runBlocking {
            val same = installed("N45E006", "tile")
            val changed = installed("N45E007", "tile")
            records.record(same.local, served(same, etag = "a", length = 4))
            records.record(changed.local, served(changed, etag = "a", length = 4))
            served(changed, etag = "b", length = 4)

            val result = checker().check(listOf(same, changed)) { _, _ -> }

            assertEquals(PhoneMapDataUpdateOutcome.UPDATES, result.outcome)
            assertEquals(setOf("N45E007"), result.ids(PhoneMapDataFileKind.ROUTING, PhoneMapDataFileStatus.CHANGED))
        }

    @Test
    fun elevationFilesAreJudgedByTheirSourceMarkerWithoutAskingAServer() =
        runBlocking {
            val built = elevation("N45E006")
            built.local.parentFile?.mkdirs()
            openHgtArchive(built.local.outputStream(), built.local.name, mapterhornHgtMarker(10)).use {
                it.write(ByteArray(1201 * 1201 * 2))
            }
            val older = elevation("N45E007").also { it.local.writeText("dem3 download") }
            val unavailable = elevation("N40E017")
            val asked = mutableListOf<String>()

            val result =
                PhoneMapDataUpdateChecker({ request -> null.also { asked += request.url } }, records)
                    .check(listOf(built, older, unavailable)) { _, _ -> }

            assertTrue(asked.isEmpty())
            assertEquals(PhoneMapDataUpdateOutcome.UPDATES, result.outcome)
            assertEquals(setOf("N45E006"), result.ids(PhoneMapDataFileKind.ELEVATION, PhoneMapDataFileStatus.CURRENT))
            assertEquals(setOf("N45E007"), result.ids(PhoneMapDataFileKind.ELEVATION, PhoneMapDataFileStatus.CHANGED))
            assertEquals(
                setOf("N40E017"),
                result.ids(PhoneMapDataFileKind.ELEVATION, PhoneMapDataFileStatus.STILL_UNAVAILABLE),
            )
        }

    @Test
    fun aFileWithoutRecordIsOnlyCurrentWhenSizeAndDatesProveIt() {
        val local = folder.newFile("N45E006.hgt.zip").apply { writeText("tile") }
        val downloadedAt = local.lastModified()

        fun server(
            length: Long?,
            modified: Long?,
        ) = PhoneOfflineRemoteFileMetadata("u", "N45E006.hgt.zip", null, modified, length)

        assertEquals(PhoneMapDataFileStatus.CURRENT, phoneMapDataFileStatus(local, null, server(4, downloadedAt - 1)))
        assertEquals(PhoneMapDataFileStatus.CHANGED, phoneMapDataFileStatus(local, null, server(5, downloadedAt - 1)))
        assertEquals(PhoneMapDataFileStatus.UNKNOWN, phoneMapDataFileStatus(local, null, server(4, downloadedAt + 1)))
        assertEquals(PhoneMapDataFileStatus.UNKNOWN, phoneMapDataFileStatus(local, null, server(4, null)))
        val noLength = server(null, downloadedAt - 1)
        assertEquals(PhoneMapDataFileStatus.UNKNOWN, phoneMapDataFileStatus(local, null, noLength))
    }

    @Test
    fun noConnectionMeansTheCheckCouldNotBeDone() =
        runBlocking {
            val tile = installed("N45E006", "tile")
            server[tile.request.url] = null

            val result = checker().check(listOf(tile)) { _, _ -> }

            assertEquals(PhoneMapDataUpdateOutcome.COULD_NOT_CHECK, result.outcome)
        }

    @Test
    fun tilesTheServerDidNotHaveAreAskedAboutAgain() =
        runBlocking {
            val nowThere = missing("N40E017")
            val stillMissing = missing("N40E018")
            served(nowThere, etag = "a", length = 4)
            server[stillMissing.request.url] =
                phoneOfflineUnavailableRemoteFileMetadata(stillMissing.request.url, "x", 404)

            val result = checker().check(listOf(nowThere, stillMissing)) { _, _ -> }

            assertEquals(PhoneMapDataUpdateOutcome.UPDATES, result.outcome)
            assertEquals(1, result.count(PhoneMapDataFileStatus.NOW_AVAILABLE))
            assertEquals(1, result.count(PhoneMapDataFileStatus.STILL_UNAVAILABLE))
        }

    @Test
    fun aFileSharedByTwoMapsHasOneRecordThatFollowsTheLocalFile() =
        runBlocking {
            val tile = installed("N45E006", "tile")
            records.record(tile.local, served(tile, etag = "a", length = 4))
            // The second map asks about the same tile under the same URL.
            val sameTileOtherMap = tile.copy()

            val otherMap = checker().check(listOf(sameTileOtherMap)) { _, _ -> }
            assertEquals(PhoneMapDataUpdateOutcome.UP_TO_DATE, otherMap.outcome)

            // Replaced by an import: the record no longer describes the file on the phone.
            tile.local.writeText("imported copy")
            assertNull(records.find(tile.request, tile.local))
        }

    @Test
    fun stoppingACheckLeavesNoResult() {
        val scope = TestScope(StandardTestDispatcher())
        val gate = CompletableDeferred<PhoneOfflineRemoteFileMetadata?>()
        var stopped = false
        val tile = installed("N45E006", "tile")
        val updates =
            PhoneMapDataUpdates(
                scope = scope,
                checker = PhoneMapDataUpdateChecker({ gate.await() }, records),
                files = { _, _ -> listOf(tile) },
                stopRequests = { stopped = true },
                io = StandardTestDispatcher(scope.testScheduler),
            )

        updates.check(BoundingBox(45.0, 6.0, 46.0, 7.0), source)
        scope.advanceUntilIdle()
        assertTrue(updates.state.value is PhoneMapDataUpdateState.Checking)
        updates.cancel()
        gate.complete(served(tile, etag = "a", length = 4))
        scope.advanceUntilIdle()

        assertTrue(stopped)
        assertEquals(PhoneMapDataUpdateState.Idle, updates.state.value)
    }

    private fun checker() = PhoneMapDataUpdateChecker({ request -> server[request.url] }, records)

    private fun installed(
        tileId: String,
        text: String,
    ): PhoneMapDataUpdateFile = missing(tileId).also { it.local.apply { parentFile?.mkdirs() }.writeText(text) }

    /** Routing files are the ones still compared with a server copy. */
    private fun missing(name: String): PhoneMapDataUpdateFile =
        PhoneMapDataUpdateFile(
            kind = PhoneMapDataFileKind.ROUTING,
            id = name,
            request = PhoneOfflineRemoteFileRequest("$BROUTER_SEGMENTS_BASE_URL/$name", name),
            local = folder.root.resolve("routing/$name"),
        )

    private fun elevation(tileId: String): PhoneMapDataUpdateFile =
        PhoneMapDataUpdateFile(
            kind = PhoneMapDataFileKind.ELEVATION,
            id = tileId,
            request = PhoneOfflineRemoteFileRequest(source.remoteUrl(tileId), source.remoteFileName(tileId)),
            local = phoneOfflineDemFile(folder.root, source, tileId).apply { parentFile?.mkdirs() },
        )

    private fun served(
        file: PhoneMapDataUpdateFile,
        etag: String,
        length: Long,
    ): PhoneOfflineRemoteFileMetadata =
        PhoneOfflineRemoteFileMetadata(file.request.url, file.request.fileName, etag, null, length).also {
            server[file.request.url] = it
        }
}
