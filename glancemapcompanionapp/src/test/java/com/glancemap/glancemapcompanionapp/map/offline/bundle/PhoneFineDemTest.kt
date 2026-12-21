package com.glancemap.glancemapcompanionapp.map.offline.bundle

import com.glancemap.glancemapcompanionapp.library.PhoneOfflineDataCheckCache
import com.glancemap.glancemapcompanionapp.testing.InMemorySharedPreferences
import com.glancemap.trailcore.dem.HgtResolution
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class PhoneFineDemTest {
    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun fineKeepsZoom12TilesInOneMbtilesFileAndAlsoWritesStandard() {
        val fine = PhoneOfflineDemSource.FINE
        assertEquals("N45E006.mbtiles", fine.remoteFileName("n45e006"))
        assertEquals(12, fine.mapterhornZoom)
        assertEquals(HgtResolution.STANDARD, fine.resolution)
        assertTrue(fine.writesStandardToo)
        assertFalse(PhoneOfflineDemSource.STANDARD.writesStandardToo)
        assertFalse(PhoneOfflineDemSource.DETAILED.writesStandardToo)
        assertEquals(fine, PhoneOfflineDemSource.fromId("mapterhorn_fine"))
        assertEquals(
            File(File(File(folder.root, "mapterhorn_fine"), "N45"), "N45E006.mbtiles"),
            phoneOfflineDemFile(folder.root, fine, "N45E006"),
        )
    }

    @Test
    fun fineFilesAreCheckedAsSqliteAndCountAsCurrent() {
        val file = folder.newFile("N45E006.mbtiles")
        file.writeBytes("SQLite format 3\u0000".toByteArray(Charsets.US_ASCII) + ByteArray(84))
        assertTrue(isUsablePhoneDemFile(file))
        val partial = folder.newFile(".N45E006.mbtiles.part").apply { writeBytes(file.readBytes()) }
        assertTrue(isUsablePhoneDemFile(partial, "N45E006.mbtiles"))
        val broken = folder.newFile("N45E007.mbtiles").apply { writeText("not a database") }
        assertFalse(isUsablePhoneDemFile(broken))
        assertTrue(isCurrentPhoneMapterhornDem(file))
        assertEquals(PhoneMapDataFileStatus.CURRENT, phoneMapDataElevationStatus(file))
    }

    @Test
    fun onlyAFineBuildAsksForTheStandardFile() =
        runBlocking {
            val builds = mutableListOf<PhoneOfflineDemBuild>()
            val downloader =
                PhoneOfflineBundleDemDownloader(
                    elevationDirectory = { folder.root },
                    transfer = { build, _ ->
                        builds += build
                        build.temporary.writeText(USABLE)
                    },
                    checks = PhoneOfflineDataCheckCache(folder.root.resolve("checks.json")),
                    unavailableTiles = PhoneOfflineUnavailableTiles(InMemorySharedPreferences()),
                    isUsable = { file, _ -> file.readText() == USABLE },
                )
            listOf(PhoneOfflineDemSource.FINE, PhoneOfflineDemSource.DETAILED).forEach { source ->
                val request = PhoneOfflineDemRequest(listOf("N45E006"), source, available = emptyList())
                downloader.downloadDem(request, {}) { _, _, _ -> }
            }
            assertEquals(
                phoneOfflineDemFile(folder.root, PhoneOfflineDemSource.STANDARD, "N45E006"),
                builds[0].standardTarget,
            )
            assertEquals("N45E006.mbtiles", builds[0].target.name)
            assertNull(builds[1].standardTarget)
            assertTrue(phoneOfflineDemFile(folder.root, PhoneOfflineDemSource.FINE, "N45E006").isFile)
        }

    private companion object {
        const val USABLE = "usable tile"
    }
}
