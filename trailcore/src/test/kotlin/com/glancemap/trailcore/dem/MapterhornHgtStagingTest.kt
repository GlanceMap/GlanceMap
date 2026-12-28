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

    @Test
    fun neighbouringAreasDownloadTheirCommonTilesOnceAndGetTheSameElevation() {
        val run = Run("run", listOf("N45E002", "N45E003"))
        val alone = Run("alone", listOf("N45E003"))

        run.build("N45E002")
        // Only the five tiles of the shared column wait for the area to come.
        assertEquals(5, run.sharedFiles().size)
        run.build("N45E003")
        alone.build("N45E003")

        assertEquals(35, run.requested.size)
        assertEquals(35, run.requested.toSet().size)
        assertEquals(20, alone.requested.size)
        assertArrayEquals(alone.elevationOf("N45E003"), run.elevationOf("N45E003"))
        assertTrue(run.leftovers().isEmpty())
    }

    @Test
    fun aRunOfTenAreasAsksForEachTileOnceAndLeavesNothing() {
        val areas = (45..46).flatMap { latitude -> (2..6).map { HgtTileId(latitude, it).name } }
        val run = Run("ten", areas, convert = false)

        areas.forEach { area ->
            run.build(area)
            // Never more than the edges of the areas still to come.
            assertTrue(run.sharedFiles().size <= 17)
        }

        val plans = areas.map { run.staging(it).plan }
        assertEquals(190, plans.sumOf { it.tiles.size })
        assertEquals(135, run.requested.size)
        assertEquals(135, run.requested.toSet().size)
        assertTrue(run.leftovers().isEmpty())
    }

    @Test
    fun anInterruptedRunResumesWithTheTilesItShared() {
        val areas = listOf("N45E002", "N45E003", "N46E002")
        val run = Run("interrupted", areas, convert = false)
        run.build("N45E002")
        val second = run.staging("N45E003")
        second.prepare()
        val pending = second.pending()
        assertEquals(15, pending.size)
        pending.take(4).forEach { run.download(second, it) }
        second.partFile(pending[4]).writeBytes(byteArrayOf(1))
        val waiting = run.sharedFiles()
        assertTrue(waiting.isNotEmpty())

        // The app starts again: nothing but the files is known.
        val resumed = Run("interrupted", areas, convert = false)
        assertEquals(waiting, resumed.sharedFiles())
        resumed.build("N45E003")
        assertEquals(pending.drop(4), resumed.requested)
        resumed.build("N46E002")

        val all = run.requested + resumed.requested
        assertEquals(all.size, all.toSet().size)
        assertTrue(resumed.leftovers().isEmpty())
    }

    @Test
    fun anUnreadableSharedTileIsDownloadedAgainAndNotHandedOn() {
        val run = Run("unreadable", listOf("N45E002", "N45E003", "N46E003"))
        run.build("N45E002")
        // Waiting for both: the north-west corner tile of N45E003.
        val second = run.staging("N45E003").plan
        val corner = second.tiles.first()
        val cornerName = run.staging("N45E003").tileFile(corner).name
        val shared = run.sharedFiles().single { it.name == cornerName }
        shared.writeText("damaged")
        run.requested.clear()

        assertTrue(runCatching { run.build("N45E003") }.exceptionOrNull() is IOException)

        assertEquals(listOf(corner), run.staging("N45E003").pending())
        assertFalse(shared.exists())
        run.requested.clear()
        run.build("N45E003")
        assertEquals(listOf(corner), run.requested)
        assertEquals("10-${corner.x}-${corner.y}", shared.readText())
        run.build("N46E003")
        assertTrue(run.leftovers().isEmpty())
    }

    @Test
    fun aClearedFolderMeansFreshTiles() {
        val run = Run("forced", listOf("N45E002", "N45E003"), convert = false)
        run.build("N45E002")
        run.requested.clear()

        run.shared().clear()
        run.build("N45E003")

        assertEquals(run.staging("N45E003").plan.tiles, run.requested)
        assertTrue(run.leftovers().isEmpty())
    }

    @Test
    fun tilesTheServerDoesNotHaveAreAskedForOnce() {
        val run = Run("sea", listOf("N40W030", "N40W029"), convert = false, serverHasTiles = false)

        run.build("N40W030")
        assertTrue(run.sharedFiles().isNotEmpty())
        assertTrue(run.sharedFiles().all { it.extension == "404" })
        run.build("N40W029")

        assertEquals(run.requested.size, run.requested.toSet().size)
        assertTrue(run.leftovers().isEmpty())
    }

    @Test
    fun aSharedTileCountsMoreThanAnOldNoteThatThereWasNone() {
        val run = Run("note", listOf("N45E002", "N45E003"), convert = false)
        run.build("N45E002")
        val tile = run.sharedFiles().first()
        File(tile.parentFile, "${tile.nameWithoutExtension}.404").createNewFile()

        val second = run.staging("N45E003")
        second.prepare()

        assertTrue(File(second.directory, tile.name).isFile)
        assertFalse(File(second.directory, "${tile.nameWithoutExtension}.404").exists())
        run.build("N45E003")
        assertTrue(run.leftovers().isEmpty())
    }

    @Test
    fun jobsRunningTogetherKeepTheirTilesApart() {
        val root = folder.newFolder("jobs")
        val bundle = Run("bundle", listOf("N45E002", "N45E003"), convert = false, root = root)
        val online = Run("online", listOf("N46E006"), convert = false, root = root)
        bundle.build("N45E002")
        val waiting = bundle.sharedFiles()

        online.build("N46E006")
        online.shared().clear()

        assertEquals(waiting, bundle.sharedFiles())
        bundle.build("N45E003")
        assertEquals(35, bundle.requested.size)
    }

    @Test
    fun stagedFilesAreRecognisedInBothKindsOfFolder() {
        val target = File(folder.root, "N45/N45E006.hgt.zip")
        val staging = MapterhornHgtStaging(target, MapterhornHgtPlan(HgtTileId(45, 6), HgtResolution.STANDARD))
        val name = staging.tileFile(staging.plan.tiles.first())

        assertTrue(isStagedMapterhornFile(name))
        assertTrue(isStagedMapterhornFile(File(MapterhornSharedTiles(folder.root, "online").directory, name.name)))
        assertFalse(isStagedMapterhornFile(target))
    }

    /** Builds areas one after the other as the apps do, from tiles whose content and heights follow their number. */
    private inner class Run(
        private val job: String,
        private val areas: List<String>,
        private val convert: Boolean = true,
        private val serverHasTiles: Boolean = true,
        private val root: File = File(folder.root, job),
    ) {
        val requested = mutableListOf<MapterhornTileId>()

        fun shared(area: String? = null) = MapterhornSharedTiles(root, job, areas.drop(areas.indexOf(area) + 1))

        fun sharedFiles(): List<File> {
            val files = shared().directory.listFiles() ?: return emptyList()
            return files.sorted()
        }

        fun staging(area: String): MapterhornHgtStaging {
            val plan = MapterhornHgtPlan.of(area, HgtResolution.STANDARD)!!
            return MapterhornHgtStaging(File(root, "${area.take(3)}/$area.hgt.zip"), plan, shared(area))
        }

        fun build(area: String) {
            val staging = staging(area)
            staging.prepare()
            staging.pending().forEach { download(staging, it) }
            if (convert) staging.convert(staging.target, decode = ::decode)
            staging.clear()
        }

        fun download(
            staging: MapterhornHgtStaging,
            id: MapterhornTileId,
        ) {
            requested += id
            if (!serverHasTiles) return staging.markNotFound(id)
            staging.partFile(id).writeText("${id.zoom}-${id.x}-${id.y}")
            staging.complete(id)
        }

        fun elevationOf(area: String): ByteArray {
            val built = ZipFile(staging(area).target)
            return built.use { zip -> zip.getInputStream(zip.entries().nextElement()).readBytes() }
        }

        /** Staged tiles and folders that a finished run should not leave. */
        fun leftovers(): List<File> = root.walkTopDown().filter { it.name.endsWith(".tiles") }.toList()

        private fun decode(file: File): FloatArray? {
            val parts = file.readText().split("-")
            if (parts.size != 3) return null
            val (_, x, y) = parts
            return FloatArray(MAPTERHORN_TILE_SIZE * MAPTERHORN_TILE_SIZE) { x.toInt() + y.toInt() + it % 97f }
        }
    }
}
