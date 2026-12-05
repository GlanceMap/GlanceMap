package com.glancemap.glancemapcompanionapp.map.storage

import com.glancemap.glancemapcompanionapp.testsupport.englishCompanionText
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.io.path.createTempDirectory

class PhoneOfflineStorageCheckProgressTest {
    @Test
    fun countsSourceManagedFilesAndTheWholeTargetAndEndsAtTheTotals() =
        withRoots { source, target, _ ->
            write(source, "maps/alps.map", 3)
            write(source, "refuges-poi/places.poi", 2)
            write(source, "not-managed/ignored.txt", 50)
            write(target, "maps/existing.map", 4)
            write(target, "custom/note.txt", 1)

            val progress = PhoneOfflineStorageCheckProgress.of(source, target)
            PhoneOfflineStorageMigrationTree.managedFiles(source, progress = progress)
            PhoneOfflineStorageMigrationTree.allFiles(target, progress = progress)

            assertEquals(4, progress.totalFiles)
            assertEquals(10L, progress.totalBytes)
            assertEquals(4, progress.checkedFiles)
            assertEquals(10L, progress.checkedBytes)
        }

    @Test
    fun aMoveReportsTheCheckBeforeAnyCopyProgressAndEndsComplete() =
        withRoots { source, target, journal ->
            write(source, "maps/source.map", 5)
            write(target, "maps/already-there.map", 7)
            val events = mutableListOf<String>()
            val checks = mutableListOf<Pair<Int, Long>>()

            val result =
                runBlocking {
                    PhoneOfflineStorageMigration(source, target, journal, ::englishCompanionText).move(
                        PhoneOfflineStorageLocation.EXTERNAL,
                        onCheckProgress = { progress ->
                            assertEquals(2, progress.totalFiles)
                            assertEquals(12L, progress.totalBytes)
                            checks += progress.checkedFiles to progress.checkedBytes
                            events += "check"
                        },
                        onProgress = { events += "copy" },
                    )
                }

            assertTrue(result is PhoneOfflineStorageMigrationResult.Success)
            assertTrue(events.isNotEmpty() && events.first() == "check")
            assertTrue(events.dropWhile { it == "check" }.none { it == "check" })
            assertEquals(0 to 0L, checks.first())
            assertEquals(2 to 12L, checks.last())
            assertEquals(checks.sortedBy { it.second }, checks)
        }

    private fun withRoots(block: (source: File, target: File, journal: File) -> Unit) {
        val root = createTempDirectory(prefix = "phone-storage-check-").toFile()
        try {
            block(File(root, "source").apply { mkdirs() }, File(root, "target/GlanceMap"), File(root, "journal"))
        } finally {
            root.deleteRecursively()
        }
    }

    private fun write(
        root: File,
        path: String,
        size: Int,
    ) {
        File(root, path).apply {
            parentFile!!.mkdirs()
            writeBytes(ByteArray(size) { 1 })
        }
    }
}
