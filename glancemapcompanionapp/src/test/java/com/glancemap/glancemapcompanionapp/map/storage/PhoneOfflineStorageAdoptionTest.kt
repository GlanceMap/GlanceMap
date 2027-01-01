package com.glancemap.glancemapcompanionapp.map.storage

import com.glancemap.glancemapcompanionapp.testsupport.englishCompanionText
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Properties
import kotlin.io.path.createTempDirectory

/** Files already on the target are kept in place instead of being copied into staging again. */
class PhoneOfflineStorageAdoptionTest {
    @Test
    fun adoptedPathsAreOnlyTargetFilesWithTheSameContent() {
        val same = entry("elevation/N47E008.hgt", 10, "aa")
        val changed = entry("maps/alps.map", 5, "bb")
        val newFile = entry("maps/new.map", 3, "cc")

        val adopted =
            phoneOfflineStorageAdoptedPaths(
                expectedFiles = listOf(same, changed, newFile),
                targetFiles = listOf(same, changed.copy(sha256 = "old"), entry("routing/E5_N45.rd5", 1, "dd")),
            )

        assertEquals(setOf("elevation/N47E008.hgt"), adopted)
    }

    @Test
    fun moveCopiesOnlySourceFilesAndKeepsExistingTargetData() =
        withRoots { source, target, journal ->
            write(source, "maps/source.map", "valid source")
            write(target, "elevation/N47E008.hgt", "valid target elevation")
            write(target, "routing-segments/E5_N45.rd5", "valid target routing")
            val progress = mutableListOf<PhoneOfflineStorageMigrationProgress>()

            val result =
                migration(
                    source,
                    target,
                    journal,
                ).move(PhoneOfflineStorageLocation.EXTERNAL) { progress += it }

            assertTrue(result is PhoneOfflineStorageMigrationResult.Success)
            val copying = progress.filter { it.phase == PhoneOfflineStorageMigrationPhase.COPYING }
            assertEquals(setOf(1), copying.map { it.totalFiles }.toSet())
            assertEquals(setOf("valid source".length.toLong()), copying.map { it.totalBytes }.toSet())
            assertEquals("valid source", File(target, "maps/source.map").readText())
            assertEquals("valid target elevation", File(target, "elevation/N47E008.hgt").readText())
            assertEquals("valid target routing", File(target, "routing-segments/E5_N45.rd5").readText())
            assertFalse(File(source, "maps").exists())
            assertFalse(journal.exists())
            assertEquals(listOf("GlanceMap"), target.parentFile!!.list()!!.toList())
        }

    @Test
    fun cleanInstallOntoExistingTargetCopiesNothing() =
        withRoots { source, target, journal ->
            source.mkdirs()
            write(target, "elevation/N47E008.hgt", "valid target elevation")
            write(target, "maps/alps.map", "valid target map")
            val progress = mutableListOf<PhoneOfflineStorageMigrationProgress>()

            val result =
                migration(
                    source,
                    target,
                    journal,
                ).move(PhoneOfflineStorageLocation.EXTERNAL) { progress += it }

            assertTrue(result is PhoneOfflineStorageMigrationResult.Success)
            assertTrue(
                progress
                    .filter { it.phase == PhoneOfflineStorageMigrationPhase.COPYING }
                    .all { it.totalBytes == 0L },
            )
            assertEquals("valid target elevation", File(target, "elevation/N47E008.hgt").readText())
            assertEquals("valid target map", File(target, "maps/alps.map").readText())
        }

    @Test
    fun finalCheckOfAMoveChecksTheLayoutHashedBeforeTheSwitch() =
        withRoots { source, target, journal ->
            write(source, "maps/source.map", "valid source")
            write(target, "maps/adopted.map", "valid adopted")

            val result =
                migration(source, target, journal).move(PhoneOfflineStorageLocation.EXTERNAL) { progress ->
                    if (progress.phase == PhoneOfflineStorageMigrationPhase.CLEANUP) {
                        // Same size, new bytes: only a second full hash of the switched tree would notice.
                        File(target, "maps/adopted.map").writeText("VALID ADOPTED")
                    }
                }

            assertTrue(result is PhoneOfflineStorageMigrationResult.Success)
            assertFalse(journal.exists())
        }

    @Test
    fun finalCheckOfAMoveRejectsAFileOutsideTheManifest() =
        withRoots { source, target, journal ->
            write(source, "maps/source.map", "valid source")
            write(target, "maps/adopted.map", "valid adopted")

            val result =
                migration(source, target, journal).move(PhoneOfflineStorageLocation.EXTERNAL) { progress ->
                    if (progress.phase == PhoneOfflineStorageMigrationPhase.CLEANUP) {
                        write(target, "maps/unexpected.map", "unexpected")
                    }
                }

            assertTrue(result is PhoneOfflineStorageMigrationResult.Failure)
            assertEquals("valid source", File(source, "maps/source.map").readText())
            assertEquals(PhoneOfflineStorageMigrationPhase.CLEANUP.name, journalPhase(journal))
        }

    @Test
    fun switchInterruptedBeforeRenamingTargetPromotesCopyOnlyStaging() =
        withRoots { source, target, journal ->
            val root = journal.parentFile!!
            val staging = File(root, "staging")
            val backup = File(root, "backup")
            write(source, "maps/source.map", "valid source")
            write(target, "maps/target-only.map", "valid target-only")
            write(staging, "maps/source.map", "valid source")
            writeSwitchJournal(source, target, staging, backup, journal, manifest(source, target))

            val result = migration(source, target, journal).move(PhoneOfflineStorageLocation.EXTERNAL)

            assertTrue(result is PhoneOfflineStorageMigrationResult.Success)
            assertEquals("valid source", File(target, "maps/source.map").readText())
            assertEquals("valid target-only", File(target, "maps/target-only.map").readText())
            assertFalse(staging.exists())
            assertFalse(backup.exists())
        }

    @Test
    fun switchInterruptedWhileAdoptingFinishesFromTheBackup() =
        withRoots { source, target, journal ->
            val root = journal.parentFile!!
            val staging = File(root, "staging")
            val backup = File(root, "backup")
            write(source, "maps/source.map", "valid source")
            write(target, "maps/adopted.map", "valid adopted")
            write(target, "maps/not-yet-adopted.map", "valid not yet adopted")
            val entries = manifest(source, target)
            // Crash state: the old target is the backup, staging was promoted, one file was adopted.
            assertTrue(target.renameTo(backup))
            write(target, "maps/source.map", "valid source")
            File(target, "maps/adopted.map").also { assertTrue(File(backup, "maps/adopted.map").renameTo(it)) }
            writeSwitchJournal(source, target, staging, backup, journal, entries)

            val result = migration(source, target, journal).move(PhoneOfflineStorageLocation.EXTERNAL)

            assertTrue(result is PhoneOfflineStorageMigrationResult.Success)
            assertEquals("valid adopted", File(target, "maps/adopted.map").readText())
            assertEquals("valid not yet adopted", File(target, "maps/not-yet-adopted.map").readText())
            assertEquals("valid source", File(target, "maps/source.map").readText())
            assertFalse(backup.exists())
            assertFalse(journal.exists())
        }

    @Test
    fun adoptionThatCannotFinishKeepsTheBackupForTheNextAttempt() =
        withRoots { source, target, journal ->
            val root = journal.parentFile!!
            val staging = File(root, "staging")
            val backup = File(root, "backup")
            write(source, "maps/source.map", "valid source")
            write(target, "maps/kept.map", "valid kept")
            val entries = manifest(source, target)
            assertTrue(target.renameTo(backup))
            write(target, "maps/source.map", "valid source")
            File(backup, "maps/kept.map").writeText("valid changed after the plan")
            writeSwitchJournal(source, target, staging, backup, journal, entries)

            val result = migration(source, target, journal).move(PhoneOfflineStorageLocation.EXTERNAL)

            assertTrue(result is PhoneOfflineStorageMigrationResult.Failure)
            assertTrue(backup.exists())
            assertTrue(File(source, "maps/source.map").exists())
            assertEquals(PhoneOfflineStorageMigrationPhase.SWITCHING.name, journalPhase(journal))
        }

    private fun withRoots(block: suspend (File, File, File) -> Unit) =
        runBlocking {
            val root = createTempDirectory(prefix = "phone-storage-adoption-").toFile()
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
                PhoneOfflineStorageReconciler { _, file ->
                    file.isFile && file.readText().startsWith("valid")
                },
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

    /** The expected tree of a move: target files plus source files (no conflicts in these tests). */
    private fun manifest(
        source: File,
        target: File,
    ): List<PhoneOfflineStorageMigrationFileEntry> =
        (entries(source) + entries(target))
            .sortedBy(PhoneOfflineStorageMigrationFileEntry::relativePath)

    private fun entries(root: File): List<PhoneOfflineStorageMigrationFileEntry> =
        root
            .walkTopDown()
            .filter(File::isFile)
            .map { file ->
                PhoneOfflineStorageMigrationFileEntry(
                    relativePath = file.relativeTo(root).invariantSeparatorsPath,
                    sizeBytes = file.length(),
                    sha256 =
                        java.security.MessageDigest
                            .getInstance("SHA-256")
                            .digest(file.readBytes())
                            .joinToString("") { byte -> "%02x".format(byte) },
                )
            }.toList()

    private fun entry(
        path: String,
        size: Long,
        sha256: String,
    ) = PhoneOfflineStorageMigrationFileEntry(relativePath = path, sizeBytes = size, sha256 = sha256)

    @Suppress("LongParameterList")
    private fun writeSwitchJournal(
        source: File,
        target: File,
        staging: File,
        backup: File,
        journal: File,
        entries: List<PhoneOfflineStorageMigrationFileEntry>,
    ) {
        val manifest = File(journal.parentFile, "migration.manifest")
        Properties()
            .apply {
                setProperty("count", entries.size.toString())
                entries.forEachIndexed { index, entry ->
                    setProperty("entry.$index.path", entry.relativePath)
                    setProperty("entry.$index.size", entry.sizeBytes.toString())
                    setProperty("entry.$index.sha256", entry.sha256)
                }
            }.let { properties -> manifest.outputStream().use { output -> properties.store(output, "test") } }
        Properties()
            .apply {
                setProperty("source", PhoneOfflineStorageLocation.INTERNAL.name)
                setProperty("target", PhoneOfflineStorageLocation.EXTERNAL.name)
                setProperty("sourceRoot", source.absolutePath)
                setProperty("targetRoot", target.absolutePath)
                setProperty("stagingRoot", staging.absolutePath)
                setProperty("backupRoot", backup.absolutePath)
                setProperty("phase", PhoneOfflineStorageMigrationPhase.SWITCHING.name)
                setProperty("manifestPath", manifest.absolutePath)
            }.let { properties -> journal.outputStream().use { output -> properties.store(output, "test") } }
    }

    private fun journalPhase(journal: File): String? =
        Properties()
            .apply { journal.inputStream().use(::load) }
            .getProperty("phase")
}
