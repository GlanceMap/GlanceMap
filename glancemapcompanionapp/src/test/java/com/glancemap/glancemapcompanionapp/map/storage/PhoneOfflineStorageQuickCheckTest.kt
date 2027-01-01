package com.glancemap.glancemapcompanionapp.map.storage

import com.glancemap.glancemapcompanionapp.routes.TripPlanRepository
import com.glancemap.glancemapcompanionapp.routes.TripUpdate
import com.glancemap.glancemapcompanionapp.testsupport.englishCompanionText
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.io.path.createTempDirectory

/** The check reads a target file only when its checksum decides something. */
class PhoneOfflineStorageQuickCheckTest {
    @Test
    fun targetFilesAreReadOnlyWhenTheSourceHasTheSamePathAndSizeOrTheyAreMergedData() =
        withRoots { source, target, _ ->
            write(source, "maps/same.map", "valid same")
            write(source, "maps/resized.map", "valid source longer")
            write(target, "maps/same.map", "valid SAME")
            write(target, "maps/resized.map", "valid short")
            write(target, "maps/target-only.map", "valid target only")
            write(target, "route-library/routes.json", "{}")
            write(target, "migration-conflicts/trip-plan/x/trip-plan.json", "{}")
            val progress = PhoneOfflineStorageCheckProgress.of(source, target)

            val (_, targetFiles) =
                PhoneOfflineStorageMigrationTree.checkedTrees(source, target, mutableMapOf(), {}, progress)

            val hashed = targetFiles.filter { it.isHashed }.map { it.relativePath }.toSet()
            assertEquals(
                setOf("maps/same.map", "route-library/routes.json", "migration-conflicts/trip-plan/x/trip-plan.json"),
                hashed,
            )
            val targetOnly = targetFiles.single { it.relativePath == "maps/target-only.map" }
            assertEquals(File(target, "maps/target-only.map").lastModified(), targetOnly.modifiedMillis)
            assertEquals(progress.totalFiles, progress.checkedFiles)
            assertEquals(progress.totalBytes, progress.checkedBytes)
        }

    @Test
    fun aFileTheCheckDidNotReadMatchesByItsSizeAndModificationTime() =
        withRoots { _, target, _ ->
            write(target, "maps/alps.map", "valid map")
            val file = File(target, "maps/alps.map")
            val entry = PhoneOfflineStorageMigrationFileEntry("maps/alps.map", file.length(), "", file.lastModified())

            assertTrue(PhoneOfflineStorageMigrationTree.matches(file, entry))
            assertTrue(PhoneOfflineStorageMigrationTree.matchesRoot(target, listOf(entry)))
            file.setLastModified(file.lastModified() - 10_000L)
            assertFalse(PhoneOfflineStorageMigrationTree.matches(file, entry))
            assertFalse(PhoneOfflineStorageMigrationTree.matchesRoot(target, listOf(entry)))
            assertFalse(PhoneOfflineStorageMigrationTree.matches(file, entry.copy(modifiedMillis = null)))
        }

    @Test
    fun theManifestKeepsTheModificationTimeOfAFileTheCheckDidNotRead() =
        withRoots { _, _, journal ->
            val entries =
                listOf(
                    PhoneOfflineStorageMigrationFileEntry("elevation/a.hgt", 1L, "aa"),
                    PhoneOfflineStorageMigrationFileEntry("maps/b.map", 2L, "", 1_700_000_000_123L),
                )

            PhoneOfflineStorageMigrationJournalStore.writeManifest(journal, entries)

            assertEquals(entries, PhoneOfflineStorageMigrationJournalStore.readManifest(journal))
        }

    @Test
    fun aMoveOntoATargetThatHasTheMapsAdoptsThemWithoutReadingThem() =
        withRoots { source, target, journal ->
            write(source, "maps/new.map", "valid new")
            write(target, "maps/alps.map", "valid alps")
            write(target, "elevation/N47E008.hgt", "valid dem")

            val result = migration(source, target, journal).move(PhoneOfflineStorageLocation.EXTERNAL) {}

            assertTrue(result is PhoneOfflineStorageMigrationResult.Success)
            assertEquals("valid new", File(target, "maps/new.map").readText())
            assertEquals("valid alps", File(target, "maps/alps.map").readText())
            assertEquals("valid dem", File(target, "elevation/N47E008.hgt").readText())
            assertFalse(File(source, "maps").exists())
            assertFalse(journal.exists())
        }

    @Test
    fun theDecisionSummaryCountsEveryDecisionOnOneLine() {
        val files =
            listOf(
                PhoneOfflineStorageReconciliationDecision.KEEP_TARGET_ONLY,
                PhoneOfflineStorageReconciliationDecision.KEEP_TARGET_ONLY,
                PhoneOfflineStorageReconciliationDecision.COPY_SOURCE,
            ).mapIndexed { index, decision ->
                PhoneOfflineStorageMigrationPlannedFile(
                    entry = PhoneOfflineStorageMigrationFileEntry("maps/$index.map", 1L, "aa"),
                    source = null,
                    bytes = ByteArray(1),
                    decision = decision,
                )
            }

        assertEquals("decisions files=3 copy_source=1 keep_target_only=2", phoneOfflineStorageDecisionSummary(files))
    }

    @Test
    fun aMoveCarriesTheTripPlanTheTripRepositoryWrites() =
        withRoots { source, target, journal ->
            val update = TripUpdate("Alps", "2026-07-01", "2026-07-03", people = 2, notes = null)
            TripPlanRepository(File(source, "trip-plan"), "Legacy").saveTrip(null, update)

            val result = migration(source, target, journal).move(PhoneOfflineStorageLocation.EXTERNAL) {}

            assertTrue(result is PhoneOfflineStorageMigrationResult.Success)
            val moved = TripPlanRepository(File(target, "trip-plan"), "Legacy").load()
            assertEquals(listOf("Alps"), moved.trips.map { it.name })
        }

    private fun withRoots(block: suspend (File, File, File) -> Unit) =
        runBlocking {
            val root = createTempDirectory(prefix = "phone-storage-quick-check-").toFile()
            try {
                block(File(root, "source"), File(root, "target/GlanceMap"), File(root, "migration.properties"))
            } finally {
                root.deleteRecursively()
            }
        }

    private fun migration(
        source: File,
        target: File,
        journal: File,
    ): PhoneOfflineStorageMigration =
        PhoneOfflineStorageMigration(
            text = ::englishCompanionText,
            sourceRoot = source,
            targetRoot = target,
            journalFile = journal,
            reconciler =
                PhoneOfflineStorageReconciler { _, file -> file.isFile && file.readText().startsWith("valid") },
        )

    private fun write(
        root: File,
        relativePath: String,
        text: String,
    ) {
        File(root, relativePath).apply {
            parentFile!!.mkdirs()
            writeText(text)
        }
    }
}
