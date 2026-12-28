package com.glancemap.glancemapcompanionapp.map.offline.bundle

import com.glancemap.glancemapcompanionapp.library.PhoneOfflineDataCheckCache
import com.glancemap.glancemapcompanionapp.testing.InMemorySharedPreferences
import com.glancemap.trailcore.dem.MapterhornHgtPlan
import com.glancemap.trailcore.dem.MapterhornHgtStaging
import com.glancemap.trailcore.dem.MapterhornTileId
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

    @Test
    fun neighbouringAreasOfARunDownloadTheirCommonTilesOnce() =
        runBlocking {
            val areas = listOf("N45E002", "N45E003", "N46E002", "N46E003")

            sharingDownloader().downloadDem(PhoneOfflineDemRequest(areas, source, emptyList()), {}) { _, _, _ -> }

            assertEquals(areas.flatMap { planOf(it).tiles }.toSet().size, mapterhornRequests.size)
            assertEquals(mapterhornRequests.size, mapterhornRequests.toSet().size)
            assertNothingStaged()
        }

    @Test
    fun aRunStoppedInTheSecondAreaResumesWithTheSharedTiles() =
        runBlocking {
            val areas = listOf("N45E002", "N45E003")
            val firstArea = planOf(areas[0]).tiles.size
            val request = PhoneOfflineDemRequest(areas, source, emptyList())

            val failure =
                runCatching {
                    sharingDownloader(stopAfter = firstArea + 3).downloadDem(request, {}) { _, _, _ -> }
                }.exceptionOrNull()
            assertTrue(failure is PhoneOfflineHttpException)
            sharingDownloader().downloadDem(request.copy(available = areas.take(1)), {}) { _, _, _ -> }

            assertEquals(areas.flatMap { planOf(it).tiles }.toSet().size, mapterhornRequests.size)
            assertNothingStaged()
        }

    @Test
    fun aForcedAreaTakesNoSharedTileAndNoneIsKeptForIt() =
        runBlocking {
            val areas = listOf("N45E002", "N45E003", "N45E004")
            val request = PhoneOfflineDemRequest(areas, source, emptyList(), forceTileIds = setOf("N45E003"))

            sharingDownloader().downloadDem(request, {}) { _, _, _ -> }

            val first = planOf("N45E002").tiles
            val forced = planOf("N45E003").tiles
            assertEquals(first + forced, mapterhornRequests.take(first.size + forced.size))
            // What the forced area fetched is fresh, so the area after it may use it.
            assertEquals(planOf("N45E004").tiles - forced.toSet(), mapterhornRequests.drop(first.size + forced.size))
            assertNothingStaged()
        }

    @Test
    fun aRunWithNothingToBuildRemovesWhatAnInterruptedOneLeft() =
        runBlocking {
            present.forEach { tile(it).write(USABLE) }
            folder.root.resolve("${source.id}/.bundle.tiles/10-1-1.webp").write("tile")

            downloader(cache()).downloadDem(PhoneOfflineDemRequest(present, source, present), {}) { _, _, _ -> }

            assertNothingStaged()
        }

    private val mapterhornRequests = mutableListOf<MapterhornTileId>()

    private fun planOf(area: String) = MapterhornHgtPlan.of(area, source.resolution, source.mapterhornZoom)!!

    /** Stages Mapterhorn tiles as the real transfer does, with generated content and no conversion. */
    private fun sharingDownloader(stopAfter: Int = Int.MAX_VALUE) =
        PhoneOfflineBundleDemDownloader(
            elevationDirectory = { folder.root },
            transfer = { build, _ ->
                val staging = MapterhornHgtStaging(build.target, planOf(build.tileId), build.shared)
                staging.prepare()
                staging.pending().forEach { id ->
                    if (mapterhornRequests.size == stopAfter) throw PhoneOfflineHttpException(503, build.tileId)
                    mapterhornRequests += id
                    staging.partFile(id).writeText("tile")
                    staging.complete(id)
                }
                staging.clear()
                build.temporary.writeText(USABLE)
            },
            checks = cache(),
            unavailableTiles = unavailableTiles,
            isUsable = { file, _ -> file.readText() == USABLE },
        )

    private fun assertNothingStaged() {
        val staged = folder.root.walkTopDown().filter { it.name.endsWith(".tiles") }
        assertEquals(emptyList<File>(), staged.toList())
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
