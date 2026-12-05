package com.glancemap.glancemapcompanionapp.map.storage

import com.glancemap.glancemapcompanionapp.testsupport.englishCompanionText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Properties
import kotlin.io.path.createTempDirectory

@Suppress("LargeClass") // The migration test keeps the crash-state matrix together.
class PhoneOfflineStorageMigrationTest {
    @Test
    fun copiesManagedDataVerifiesItAndDeletesTheOldTree() =
        runBlocking {
            val root = createTempDirectory(prefix = "phone-storage-move-").toFile()
            try {
                val source = File(root, "source").apply { mkdirs() }
                val target = File(root, "target/GlanceMap")
                File(source, "maps/alps.map").apply {
                    parentFile!!.mkdirs()
                    writeBytes(byteArrayOf(1, 2, 3))
                }
                File(source, "refuges-poi/my-places.poi").apply {
                    parentFile!!.mkdirs()
                    writeText("poi")
                }
                File(source, "route-library/routes.json").apply {
                    parentFile!!.mkdirs()
                    writeText("routes")
                }
                File(source, "mission-plan/mission-plan.json").apply {
                    parentFile!!.mkdirs()
                    writeText("mission")
                }
                File(source, "weather-forecasts/snapshots-v2.json").apply {
                    parentFile!!.mkdirs()
                    writeText("weather")
                }
                File(source, "watch-gpx-exports/from-watch.gpx").apply {
                    parentFile!!.mkdirs()
                    writeText("gpx")
                }
                val journal = File(root, "migration.properties")

                val result =
                    PhoneOfflineStorageMigration(source, target, journal, text = ::englishCompanionText)
                        .move(PhoneOfflineStorageLocation.EXTERNAL)

                assertEquals(PhoneOfflineStorageMigrationResult.Success::class, result::class)
                assertEquals(
                    byteArrayOf(1, 2, 3).toList(),
                    File(target, "maps/alps.map").readBytes().toList(),
                )
                assertEquals("poi", File(target, "refuges-poi/my-places.poi").readText())
                assertEquals("routes", File(target, "route-library/routes.json").readText())
                assertEquals("mission", File(target, "mission-plan/mission-plan.json").readText())
                assertEquals("weather", File(target, "weather-forecasts/snapshots-v2.json").readText())
                assertEquals("gpx", File(target, "watch-gpx-exports/from-watch.gpx").readText())
                assertFalse(File(source, "maps").exists())
                assertFalse(File(source, "refuges-poi").exists())
                assertFalse(File(source, "mission-plan").exists())
                assertFalse(File(source, "weather-forecasts").exists())
                assertFalse(File(source, "watch-gpx-exports").exists())
                assertFalse(journal.exists())
            } finally {
                root.deleteRecursively()
            }
        }

    @Test
    fun interruptedCopyLeavesJournalAndCanResume() =
        runBlocking {
            val root = createTempDirectory(prefix = "phone-storage-resume-").toFile()
            try {
                val source = File(root, "source").apply { mkdirs() }
                val target = File(root, "target/GlanceMap")
                repeat(2) { index ->
                    File(source, "maps/map-$index.map").apply {
                        parentFile!!.mkdirs()
                        writeBytes(ByteArray(index + 2) { index.toByte() })
                    }
                }
                val journal = File(root, "migration.properties")
                var cancelled = false

                try {
                    PhoneOfflineStorageMigration(
                        source,
                        target,
                        journal,
                        text = ::englishCompanionText,
                    ).move(PhoneOfflineStorageLocation.EXTERNAL) {
                        if (!cancelled) {
                            cancelled = true
                            throw CancellationException("test interruption")
                        }
                    }
                } catch (_: CancellationException) {
                    // The journal is the recovery contract.
                }
                assertTrue(journal.isFile)
                assertEquals(
                    PhoneOfflineStorageMigrationPhase.COPYING,
                    PhoneOfflineStorageMigration(
                        source,
                        target,
                        journal,
                        text = ::englishCompanionText,
                    ).pending()!!.phase,
                )

                val result =
                    PhoneOfflineStorageMigration(source, target, journal, text = ::englishCompanionText)
                        .move(PhoneOfflineStorageLocation.EXTERNAL)

                assertTrue(result is PhoneOfflineStorageMigrationResult.Success)
                assertTrue(File(target, "maps/map-0.map").isFile)
                assertTrue(File(target, "maps/map-1.map").isFile)
                assertFalse(journal.exists())
            } finally {
                root.deleteRecursively()
            }
        }

    @Test
    fun interruptedSwitchAfterTargetActivationCanResumeCleanup() =
        runBlocking {
            val root = createTempDirectory(prefix = "phone-storage-switch-resume-").toFile()
            try {
                val source = File(root, "source").apply { mkdirs() }
                val target = File(root, "target/GlanceMap")
                val staging = File(target.parentFile, ".GlanceMap-migration-test")
                val backup = File(target.parentFile, ".GlanceMap-backup-test")
                File(source, "maps/source.map").apply {
                    parentFile!!.mkdirs()
                    writeText("source")
                }
                File(target, "maps/existing.map").apply {
                    parentFile!!.mkdirs()
                    writeText("existing")
                }
                File(staging, "maps/source.map").apply {
                    parentFile!!.mkdirs()
                    writeText("source")
                }
                assertTrue(target.renameTo(backup))
                assertTrue(staging.renameTo(target))
                val journal = File(root, "migration.properties")
                val properties =
                    Properties().apply {
                        setProperty("source", PhoneOfflineStorageLocation.INTERNAL.name)
                        setProperty("target", PhoneOfflineStorageLocation.EXTERNAL.name)
                        setProperty("sourceRoot", source.absolutePath)
                        setProperty("targetRoot", target.absolutePath)
                        setProperty("stagingRoot", staging.absolutePath)
                        setProperty("backupRoot", backup.absolutePath)
                        setProperty("phase", PhoneOfflineStorageMigrationPhase.SWITCHING.name)
                    }
                journal.outputStream().use { properties.store(it, "test") }

                val result =
                    PhoneOfflineStorageMigration(source, target, journal, text = ::englishCompanionText)
                        .move(PhoneOfflineStorageLocation.EXTERNAL)

                assertTrue(result is PhoneOfflineStorageMigrationResult.Success)
                assertEquals("source", File(target, "maps/source.map").readText())
                assertFalse(File(source, "maps").exists())
                assertFalse(File(backup, "maps").exists())
                assertFalse(journal.exists())
            } finally {
                root.deleteRecursively()
            }
        }

    @Test
    fun cleanupJournalWithoutManifestFinishesAnAlreadyPromotedTarget() =
        runBlocking {
            val root = createTempDirectory(prefix = "phone-storage-legacy-cleanup-").toFile()
            try {
                val source = File(root, "source")
                val target = File(root, "target/GlanceMap")
                val staging = File(root, "staging")
                val backup = File(root, "backup")
                File(source, "maps/source.map").apply {
                    parentFile!!.mkdirs()
                    writeText("valid source")
                }
                File(target, "maps/active.map").apply {
                    parentFile!!.mkdirs()
                    writeText("valid active")
                }
                val journal = File(root, "migration.properties")
                Properties()
                    .apply {
                        setProperty("source", PhoneOfflineStorageLocation.INTERNAL.name)
                        setProperty("target", PhoneOfflineStorageLocation.EXTERNAL.name)
                        setProperty("sourceRoot", source.absolutePath)
                        setProperty("targetRoot", target.absolutePath)
                        setProperty("stagingRoot", staging.absolutePath)
                        setProperty("backupRoot", backup.absolutePath)
                        setProperty("phase", PhoneOfflineStorageMigrationPhase.CLEANUP.name)
                    }.let { properties -> journal.outputStream().use { output -> properties.store(output, "test") } }

                val result = migration(source, target, journal).move(PhoneOfflineStorageLocation.EXTERNAL)

                assertTrue(result is PhoneOfflineStorageMigrationResult.Success)
                assertEquals("valid active", File(target, "maps/active.map").readText())
                assertFalse(File(source, "maps").exists())
                assertFalse(journal.exists())
            } finally {
                root.deleteRecursively()
            }
        }

    @Test
    fun interruptedSwitchBeforeRenamingTargetPromotesVerifiedStaging() =
        runBlocking {
            val root = createTempDirectory(prefix = "phone-storage-switch-before-").toFile()
            try {
                val source = File(root, "source")
                val target = File(root, "target/GlanceMap")
                val staging = File(root, "staging")
                val backup = File(root, "backup")
                File(source, "maps/source.map").apply {
                    parentFile!!.mkdirs()
                    writeText("valid source")
                }
                File(target, "maps/target.map").apply {
                    parentFile!!.mkdirs()
                    writeText("valid target")
                }
                File(staging, "maps/source.map").apply {
                    parentFile!!.mkdirs()
                    writeText("valid source")
                }
                File(staging, "maps/target.map").writeText("valid target")
                val journal = File(root, "migration.properties")
                writeSwitchJournal(source, target, staging, backup, journal, staging)

                val result = migration(source, target, journal).move(PhoneOfflineStorageLocation.EXTERNAL)

                assertTrue(result is PhoneOfflineStorageMigrationResult.Success)
                assertEquals("valid source", File(target, "maps/source.map").readText())
                assertEquals("valid target", File(target, "maps/target.map").readText())
                assertFalse(File(source, "maps").exists())
                assertFalse(backup.exists())
            } finally {
                root.deleteRecursively()
            }
        }

    @Test
    fun interruptedSwitchAfterTargetBackupPromotesStagingWithoutLosingTargetOnlyData() =
        runBlocking {
            val root = createTempDirectory(prefix = "phone-storage-switch-backup-").toFile()
            try {
                val source = File(root, "source")
                val target = File(root, "target/GlanceMap")
                val staging = File(root, "staging")
                val backup = File(root, "backup")
                File(source, "maps/source.map").apply {
                    parentFile!!.mkdirs()
                    writeText("valid source")
                }
                File(target, "maps/target-only.map").apply {
                    parentFile!!.mkdirs()
                    writeText("valid target-only")
                }
                File(staging, "maps/source.map").apply {
                    parentFile!!.mkdirs()
                    writeText("valid source")
                }
                File(staging, "maps/target-only.map").writeText("valid target-only")
                assertTrue(target.renameTo(backup))
                val journal = File(root, "migration.properties")
                writeSwitchJournal(source, target, staging, backup, journal, staging)

                val result = migration(source, target, journal).move(PhoneOfflineStorageLocation.EXTERNAL)

                assertTrue(result is PhoneOfflineStorageMigrationResult.Success)
                assertEquals("valid source", File(target, "maps/source.map").readText())
                assertEquals("valid target-only", File(target, "maps/target-only.map").readText())
                assertFalse(File(source, "maps").exists())
                assertFalse(backup.exists())
            } finally {
                root.deleteRecursively()
            }
        }

    @Test
    fun interruptedSwitchAfterPromotionFinishesCleanupFromManifest() =
        runBlocking {
            val root = createTempDirectory(prefix = "phone-storage-switch-cleanup-").toFile()
            try {
                val source = File(root, "source")
                val target = File(root, "target/GlanceMap")
                val staging = File(root, "staging")
                val backup = File(root, "backup")
                File(source, "maps/source.map").apply {
                    parentFile!!.mkdirs()
                    writeText("valid source")
                }
                File(target, "maps/target-only.map").apply {
                    parentFile!!.mkdirs()
                    writeText("valid target-only")
                }
                File(staging, "maps/source.map").apply {
                    parentFile!!.mkdirs()
                    writeText("valid source")
                }
                File(staging, "maps/target-only.map").writeText("valid target-only")
                assertTrue(target.renameTo(backup))
                assertTrue(staging.renameTo(target))
                val journal = File(root, "migration.properties")
                writeSwitchJournal(source, target, staging, backup, journal, target)

                val result = migration(source, target, journal).move(PhoneOfflineStorageLocation.EXTERNAL)

                assertTrue(result is PhoneOfflineStorageMigrationResult.Success)
                assertEquals("valid target-only", File(target, "maps/target-only.map").readText())
                assertFalse(File(source, "maps").exists())
                assertFalse(backup.exists())
                assertFalse(journal.exists())
            } finally {
                root.deleteRecursively()
            }
        }

    @Test
    fun invalidStagingWithBackupIsRestoredAndRecoveryIsIdempotent() =
        runBlocking {
            val root = createTempDirectory(prefix = "phone-storage-switch-invalid-").toFile()
            try {
                val source = File(root, "source")
                val target = File(root, "target/GlanceMap")
                val staging = File(root, "staging")
                val backup = File(root, "backup")
                File(source, "maps/source.map").apply {
                    parentFile!!.mkdirs()
                    writeText("valid source")
                }
                File(target, "maps/target-only.map").apply {
                    parentFile!!.mkdirs()
                    writeText("valid target-only")
                }
                File(staging, "maps/source.map").apply {
                    parentFile!!.mkdirs()
                    writeText("corrupt staging")
                }
                assertTrue(target.renameTo(backup))
                val journal = File(root, "migration.properties")
                val expected =
                    listOf(
                        PhoneOfflineStorageMigrationFileEntry(
                            relativePath = "maps/source.map",
                            sizeBytes = "valid source".toByteArray().size.toLong(),
                            sha256 = sha256ForTest("valid source".toByteArray()),
                        ),
                    )
                writeSwitchJournal(source, target, staging, backup, journal, expected)

                val first = migration(source, target, journal).move(PhoneOfflineStorageLocation.EXTERNAL)

                assertTrue(first is PhoneOfflineStorageMigrationResult.Failure)
                assertEquals("valid target-only", File(target, "maps/target-only.map").readText())
                assertTrue(journal.isFile)
                assertFalse(staging.exists())
                assertTrue(source.isDirectory)

                val second = migration(source, target, journal).move(PhoneOfflineStorageLocation.EXTERNAL)
                val third = migration(source, target, journal).move(PhoneOfflineStorageLocation.EXTERNAL)

                assertTrue(second is PhoneOfflineStorageMigrationResult.Success)
                assertTrue(third is PhoneOfflineStorageMigrationResult.Success)
                assertEquals("valid source", File(target, "maps/source.map").readText())
                assertEquals("valid target-only", File(target, "maps/target-only.map").readText())
                assertFalse(File(target, PHONE_OFFLINE_MIGRATION_CONFLICT_DIRECTORY_NAME).exists())
            } finally {
                root.deleteRecursively()
            }
        }

    @Test
    fun existingTargetDataIsMergedAndTargetWinsWhenBothMapsAreInvalid() =
        runBlocking {
            val root = createTempDirectory(prefix = "phone-storage-target-").toFile()
            try {
                val source = File(root, "source").apply { mkdirs() }
                val target = File(root, "target/GlanceMap")
                File(source, "maps/source.map").apply {
                    parentFile!!.mkdirs()
                    writeText("source")
                }
                File(source, "maps/shared.map").writeText("source version")
                File(target, "maps/existing.map").apply {
                    parentFile!!.mkdirs()
                    writeText("existing")
                }
                File(target, "maps/shared.map").writeText("old target version")
                File(target, "custom/user-note.txt").apply {
                    parentFile!!.mkdirs()
                    writeText("keep this file")
                }
                val journal = File(root, "migration.properties")
                val progress = mutableListOf<PhoneOfflineStorageMigrationProgress>()

                val result =
                    PhoneOfflineStorageMigration(source, target, journal, text = ::englishCompanionText)
                        .move(PhoneOfflineStorageLocation.EXTERNAL) { progress += it }

                assertTrue(result is PhoneOfflineStorageMigrationResult.Success)
                assertEquals("source", File(target, "maps/source.map").readText())
                assertEquals("existing", File(target, "maps/existing.map").readText())
                assertEquals("old target version", File(target, "maps/shared.map").readText())
                assertEquals("keep this file", File(target, "custom/user-note.txt").readText())
                assertEquals(
                    "source version",
                    File(target, PHONE_OFFLINE_MIGRATION_CONFLICT_DIRECTORY_NAME)
                        .walkTopDown()
                        .first { file -> file.isFile }
                        .readText(),
                )
                assertFalse(File(source, "maps").exists())
                assertEquals(0, progress.first().copiedFiles)
                // Only the new source map and the preserved conflict copy are copied; target files stay in place.
                assertEquals(2, progress.first().totalFiles)
                assertEquals(100, progress.last().copiedFiles * 100 / progress.last().totalFiles)
                assertFalse(journal.exists())
            } finally {
                root.deleteRecursively()
            }
        }

    @Test
    fun migrationStateExposesBoundedPercentage() {
        assertEquals(
            50,
            PhoneOfflineStorageMigrationState(copiedFiles = 1, totalFiles = 2).percent,
        )
        assertEquals(
            100,
            PhoneOfflineStorageMigrationState(copiedFiles = 9, totalFiles = 2).percent,
        )
        assertNull(PhoneOfflineStorageMigrationState(copiedFiles = 0, totalFiles = 0).percent)
    }

    @Test
    fun resumedMigrationRequiresOnlyRemainingStagedBytesPlusSmallOverhead() {
        val entries =
            (0 until 10).map { index ->
                PhoneOfflineStorageMigrationFileEntry(
                    relativePath = "maps/map-$index.map",
                    sizeBytes = 1_000_000_000L,
                    sha256 = index.toString(),
                )
            }
        val requirement =
            phoneOfflineStorageMigrationSpaceRequirement(
                expectedFiles = entries,
                stagedFiles = entries.take(6),
            )

        assertEquals(10_000_000_000L, requirement.totalBytes)
        assertEquals(6_000_000_000L, requirement.stagedBytes)
        assertEquals(4_000_000_000L, requirement.remainingBytes)
        assertTrue(requirement.requiredSpaceBytes <= 5_000_000_000L)
        assertTrue(requirement.requiredSpaceBytes > 3_000_000_000L)
    }

    @Test
    fun validTargetRoutingFileWinsOverInvalidSource() =
        runBlocking {
            val root = createTempDirectory(prefix = "phone-storage-routing-target-").toFile()
            try {
                val source = File(root, "source")
                val target = File(root, "target/GlanceMap")
                File(source, "routing-segments/E10_N45.rd5").apply {
                    parentFile!!.mkdirs()
                    writeText("invalid")
                }
                File(target, "routing-segments/E10_N45.rd5").apply {
                    parentFile!!.mkdirs()
                    writeText("valid target")
                }

                val result =
                    migration(source, target, File(root, "journal.properties"))
                        .move(PhoneOfflineStorageLocation.EXTERNAL)

                assertTrue(result is PhoneOfflineStorageMigrationResult.Success)
                assertEquals("valid target", File(target, "routing-segments/E10_N45.rd5").readText())
            } finally {
                root.deleteRecursively()
            }
        }

    @Test
    fun targetOnlyManagedRoutingDataIsPreserved() =
        runBlocking {
            val root = createTempDirectory(prefix = "phone-storage-target-only-").toFile()
            try {
                val source = File(root, "source").apply { mkdirs() }
                val target = File(root, "target/GlanceMap")
                File(target, "routing-segments/E5_N45.rd5").apply {
                    parentFile!!.mkdirs()
                    writeText("valid target")
                }

                val result =
                    migration(source, target, File(root, "journal.properties"))
                        .move(PhoneOfflineStorageLocation.EXTERNAL)

                assertTrue(result is PhoneOfflineStorageMigrationResult.Success)
                assertEquals("valid target", File(target, "routing-segments/E5_N45.rd5").readText())
            } finally {
                root.deleteRecursively()
            }
        }

    @Test
    fun validSourceRoutingFileReplacesInvalidTarget() =
        runBlocking {
            val root = createTempDirectory(prefix = "phone-storage-routing-source-").toFile()
            try {
                val source = File(root, "source")
                val target = File(root, "target/GlanceMap")
                File(source, "routing-segments/E10_N45.rd5").apply {
                    parentFile!!.mkdirs()
                    writeText("valid source")
                }
                File(target, "routing-segments/E10_N45.rd5").apply {
                    parentFile!!.mkdirs()
                    writeText("invalid")
                }

                val result =
                    migration(source, target, File(root, "journal.properties"))
                        .move(PhoneOfflineStorageLocation.EXTERNAL)

                assertTrue(result is PhoneOfflineStorageMigrationResult.Success)
                assertEquals("valid source", File(target, "routing-segments/E10_N45.rd5").readText())
            } finally {
                root.deleteRecursively()
            }
        }

    @Test
    fun validTargetRoutingFinalSuppressesSourcePartial() =
        runBlocking {
            val root = createTempDirectory(prefix = "phone-storage-routing-partial-").toFile()
            try {
                val source = File(root, "source")
                val target = File(root, "target/GlanceMap")
                File(source, "routing-segments/E10_N45.rd5.tmp").apply {
                    parentFile!!.mkdirs()
                    writeText("larger partial source")
                }
                File(target, "routing-segments/E10_N45.rd5").apply {
                    parentFile!!.mkdirs()
                    writeText("valid target")
                }

                val result =
                    migration(source, target, File(root, "journal.properties"))
                        .move(PhoneOfflineStorageLocation.EXTERNAL)

                assertTrue(result is PhoneOfflineStorageMigrationResult.Success)
                assertEquals("valid target", File(target, "routing-segments/E10_N45.rd5").readText())
                assertFalse(File(target, "routing-segments/E10_N45.rd5.tmp").exists())
            } finally {
                root.deleteRecursively()
            }
        }

    @Test
    fun differentValidFilesKeepTargetAndPreserveTheSourceForRecovery() =
        runBlocking {
            val root = createTempDirectory(prefix = "phone-storage-conflict-").toFile()
            try {
                val source = File(root, "source")
                val target = File(root, "target/GlanceMap")
                File(source, "route-library/weekend.json").apply {
                    parentFile!!.mkdirs()
                    writeText("valid source")
                }
                File(target, "route-library/weekend.json").apply {
                    parentFile!!.mkdirs()
                    writeText("valid target")
                }

                val result =
                    migration(source, target, File(root, "journal.properties"))
                        .move(PhoneOfflineStorageLocation.EXTERNAL)

                assertTrue(result is PhoneOfflineStorageMigrationResult.Success)
                assertEquals("valid target", File(target, "route-library/weekend.json").readText())
                assertEquals(
                    "valid source",
                    File(target, PHONE_OFFLINE_MIGRATION_CONFLICT_DIRECTORY_NAME)
                        .walkTopDown()
                        .first { file -> file.isFile }
                        .readText(),
                )
            } finally {
                root.deleteRecursively()
            }
        }

    @Test
    fun interruptedMigrationResumesWithoutLosingTargetOnlyRoutingData() =
        runBlocking {
            val root = createTempDirectory(prefix = "phone-storage-target-resume-").toFile()
            try {
                val source = File(root, "source")
                val target = File(root, "target/GlanceMap")
                File(source, "route-library/new-route.json").apply {
                    parentFile!!.mkdirs()
                    writeText("new route")
                }
                File(target, "routing-segments/E5_N45.rd5").apply {
                    parentFile!!.mkdirs()
                    writeText("valid target")
                }
                val journal = File(root, "journal.properties")

                try {
                    PhoneOfflineStorageMigration(source, target, journal, text = ::englishCompanionText)
                        .move(PhoneOfflineStorageLocation.EXTERNAL) {
                            throw CancellationException("test interruption")
                        }
                } catch (_: CancellationException) {
                    // The persisted journal keeps the target tree available for resumption.
                }

                val result =
                    migration(source, target, journal).move(PhoneOfflineStorageLocation.EXTERNAL)

                assertTrue(result is PhoneOfflineStorageMigrationResult.Success)
                assertEquals("valid target", File(target, "routing-segments/E5_N45.rd5").readText())
                assertEquals("new route", File(target, "route-library/new-route.json").readText())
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

    @Suppress("LongParameterList")
    private fun writeSwitchJournal(
        source: File,
        target: File,
        staging: File,
        backup: File,
        journal: File,
        manifestRoot: File,
    ) {
        writeSwitchJournal(
            source = source,
            target = target,
            staging = staging,
            backup = backup,
            journal = journal,
            entries = migrationEntries(manifestRoot),
        )
    }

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

    private fun migrationEntries(root: File): List<PhoneOfflineStorageMigrationFileEntry> =
        root
            .walkTopDown()
            .filter(File::isFile)
            .map { file ->
                PhoneOfflineStorageMigrationFileEntry(
                    relativePath = file.relativeTo(root).invariantSeparatorsPath,
                    sizeBytes = file.length(),
                    sha256 = sha256ForTest(file.readBytes()),
                )
            }.sortedBy(PhoneOfflineStorageMigrationFileEntry::relativePath)
            .toList()

    private fun sha256ForTest(bytes: ByteArray): String =
        java.security.MessageDigest
            .getInstance("SHA-256")
            .digest(bytes)
            .joinToString("") { byte -> "%02x".format(byte) }
}
