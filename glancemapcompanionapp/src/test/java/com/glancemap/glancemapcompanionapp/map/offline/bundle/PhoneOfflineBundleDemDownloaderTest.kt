package com.glancemap.glancemapcompanionapp.map.offline.bundle

import com.glancemap.glancemapcompanionapp.library.PhoneOfflineDataCheckCache
import com.glancemap.glancemapcompanionapp.testing.InMemorySharedPreferences
import com.glancemap.trailcore.dem.MapterhornHgtStaging
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.Collections

class PhoneOfflineBundleDemDownloaderTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val source = PhoneOfflineDemSource.STANDARD
    private val present = listOf("N45E006", "N45E007", "N45E008", "N46E006", "N46E007")
    private val missingAtServer = listOf("N40E017", "N40E018")
    private val tiles = present + missingAtServer
    private val checked = Collections.synchronizedList(mutableListOf<String>())
    private val requested = Collections.synchronizedList(mutableListOf<String>())
    private val unavailableTiles = PhoneOfflineUnavailableTiles(InMemorySharedPreferences())

    @Test
    fun aRunChecksEachTileOnceEvenWhenTilesAreUnavailable() =
        runBlocking {
            present.forEach { tile(it).write(USABLE) }
            // Mapterhorn tiles staged by an interrupted attempt are removed once the tile proves unavailable.
            val staged = MapterhornHgtStaging.stagingDirectoryFor(tile(missingAtServer.first())).apply { mkdirs() }
            val downloader = downloader(cache())
            val unavailableReports = mutableListOf<List<String>>()

            val available = downloader.checkTiles(tiles, source) {}
            val result =
                downloader.downloadDem(
                    PhoneOfflineDemRequest(tiles, source, available),
                    onProgress = {},
                ) { _, _, availableSoFar -> unavailableReports += availableSoFar }
            val final = downloader.availableDemFiles(tiles, source)

            assertEquals(present.size, checked.size)
            assertEquals(present.map { source.remoteFileName(it) }.toSet(), checked.toSet())
            assertEquals(missingAtServer, requested)
            assertEquals(present, final)
            assertEquals(listOf(present, present), unavailableReports)
            assertEquals(PhoneOfflineDemDownloadResult(missingAtServer, reused = 5, newlyUnavailable = 2), result)
            assertTrue(!staged.exists())
        }

    @Test
    fun aLaterRunReusesTheCheckCacheAndSkipsRememberedUnavailableTiles() =
        runBlocking {
            present.forEach { tile(it).write(USABLE) }
            val cache = cache()
            run(downloader(cache))
            checked.clear()
            requested.clear()

            // A single local map keeps no bundle record: the shared memory alone says what to skip.
            val result = run(downloader(cache))

            assertTrue(checked.isEmpty())
            assertTrue(requested.isEmpty())
            assertEquals(2, result.knownUnavailable)
            assertEquals(missingAtServer.toSet(), unavailableTiles.dem(source))
            assertTrue(unavailableTiles.dem(PhoneOfflineDemSource.DETAILED).isEmpty())
        }

    @Test
    fun retryingAsksTheServerAgainAndForgetsTilesThatNowExist() =
        runBlocking {
            present.forEach { tile(it).write(USABLE) }
            val cache = cache()
            run(downloader(cache))
            requested.clear()

            val result = run(downloader(cache, serverHas = setOf("N40E017")), retry = true)

            assertEquals(missingAtServer, requested)
            assertEquals(1, result.downloaded)
            assertEquals(setOf("N40E018"), unavailableTiles.dem(source))
        }

    @Test
    fun aDamagedTileIsDownloadedAgainAndCheckedBeforeItIsInstalled() =
        runBlocking {
            present.forEach { tile(it).write(USABLE) }
            tile("N45E007").write("damaged")
            val downloader = downloader(cache(), serverHas = setOf("N45E007"))

            val result = run(downloader)

            assertEquals(listOf("N45E007") + missingAtServer, requested)
            assertEquals(1, result.downloaded)
            assertEquals(USABLE, tile("N45E007").readText())
            // The replacement was checked as a partial file; the installed tile is not decompressed again.
            assertEquals(present.size + 1, checked.size)
            assertEquals(present, downloader.availableDemFiles(tiles, source))
        }

    @Test
    fun aDownloadThatFailsTheCheckIsNotInstalled() =
        runBlocking {
            val downloader = downloader(cache(), serverHas = setOf("N45E006"), serverContent = "broken")

            val failure =
                runCatching {
                    val request = PhoneOfflineDemRequest(listOf("N45E006"), source, emptyList())
                    downloader.downloadDem(request, {}) { _, _, _ -> }
                }.exceptionOrNull()

            assertTrue(failure is PhoneOfflineBundleDownloadException)
            assertTrue(!tile("N45E006").exists())
        }

    @Test
    fun progressKeepsTheTilesPlaceAmongThoseStillToDownload() =
        runBlocking {
            present.forEach { tile(it).write(USABLE) }
            val progress = mutableListOf<PhoneOfflineBundleProgress>()
            val downloader = downloader(cache(), serverHas = missingAtServer.toSet())
            val available = downloader.checkTiles(tiles, source) {}

            downloader.downloadDem(PhoneOfflineDemRequest(tiles, source, available), progress::add) { _, _, _ -> }

            val names = missingAtServer.map { tile(it).name }
            assertEquals(
                listOf("${names[0]} (1/2)", "${names[0]} (1/2)", "${names[1]} (2/2)", "${names[1]} (2/2)"),
                progress.map { it.detail },
            )
            assertEquals(listOf(null, 50, null, 50), progress.map { it.percent })
        }

    private suspend fun run(
        downloader: PhoneOfflineBundleDemDownloader,
        retry: Boolean = false,
    ): PhoneOfflineDemDownloadResult {
        val available = downloader.checkTiles(tiles, source) {}
        val skip =
            phoneOfflineSkippedUnavailable(emptyList(), downloader.knownUnavailable(source), tiles, available, retry)
        val request = PhoneOfflineDemRequest(tiles, source, available, skipUnavailable = skip.toSet())
        return downloader.downloadDem(request, {}) { _, _, _ -> }
    }

    private fun downloader(
        cache: PhoneOfflineDataCheckCache,
        serverHas: Set<String> = emptySet(),
        serverContent: String = USABLE,
    ) = PhoneOfflineBundleDemDownloader(
        elevationDirectory = { folder.root },
        transfer = { build, onProgress ->
            requested += build.tileId
            if (build.tileId !in serverHas) throw PhoneOfflineHttpException(404, build.tileId)
            onProgress(PhoneOfflineBundleProgress(PhoneOfflineBundlePhase.DOWNLOADING_DEM, percent = 50))
            build.temporary.writeText(serverContent)
        },
        checks = cache,
        unavailableTiles = unavailableTiles,
        isUsable = { file, _ ->
            checked += file.name
            file.readText() == USABLE
        },
    )

    private fun cache() = PhoneOfflineDataCheckCache(folder.root.resolve("checks.json"))

    private fun tile(tileId: String): File = phoneOfflineDemFile(folder.root, source, tileId)

    private fun File.write(text: String) {
        parentFile?.mkdirs()
        writeText(text)
    }

    private companion object {
        const val USABLE = "usable tile"
    }
}
