package com.glancemap.glancemapcompanionapp.map.storage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.io.path.createTempDirectory

class PhoneOfflineStorageMigrationPlanTest {
    @Test
    fun decisionCountsSplitReusedCopiedAndReplacedFiles() {
        val counts =
            phoneOfflineStorageMigrationDecisionCounts(
                listOf(
                    PhoneOfflineStorageReconciliationDecision.KEEP_TARGET_ONLY,
                    PhoneOfflineStorageReconciliationDecision.REUSE_TARGET_IDENTICAL,
                    PhoneOfflineStorageReconciliationDecision.KEEP_TARGET_VALID,
                    PhoneOfflineStorageReconciliationDecision.KEEP_TARGET_INVALID,
                    PhoneOfflineStorageReconciliationDecision.KEEP_LARGER_ROUTING_PARTIAL,
                    PhoneOfflineStorageReconciliationDecision.PRESERVE_TARGET_CONFLICT,
                    PhoneOfflineStorageReconciliationDecision.COPY_SOURCE,
                    PhoneOfflineStorageReconciliationDecision.REPLACE_INVALID_TARGET,
                    PhoneOfflineStorageReconciliationDecision.REPLACE_INVALID_TARGET,
                ),
            )

        assertEquals(
            PhoneOfflineStorageMigrationDecisionCounts(reusedFiles = 6, copiedFiles = 3, replacedFiles = 2),
            counts,
        )
    }

    @Test
    fun planSortsFilesAndCopiesOnlyWhatTheTargetDoesNotHoldUnchanged() {
        val adopted = planned("maps/alps.map", "aa", PhoneOfflineStorageReconciliationDecision.REUSE_TARGET_IDENTICAL)
        val copied = planned("elevation/N47E008.hgt", "bb", PhoneOfflineStorageReconciliationDecision.COPY_SOURCE)
        val routeIndex = "route-library/index.json".toByteArray()

        val plan =
            phoneOfflineStorageMigrationPlan(
                reconciledFiles = listOf(adopted, copied),
                semanticFiles =
                    listOf(
                        PhoneOfflineStorageSemanticFile(
                            relativePath = "route-library/index.json",
                            bytes = routeIndex,
                            decision = PhoneOfflineStorageReconciliationDecision.COPY_SOURCE,
                        ),
                    ),
                targetFiles = listOf(adopted.entry, entry("elevation/N47E008.hgt", "changed")),
            )

        assertEquals(
            listOf("elevation/N47E008.hgt", "maps/alps.map", "route-library/index.json"),
            plan.expectedFiles.map(PhoneOfflineStorageMigrationFileEntry::relativePath),
        )
        assertEquals(setOf("maps/alps.map"), plan.adoptedPaths)
        assertEquals(
            listOf("elevation/N47E008.hgt", "route-library/index.json"),
            plan.copyEntries.map(PhoneOfflineStorageMigrationFileEntry::relativePath),
        )
        assertEquals(adopted.entry.sizeBytes, plan.adoptedBytes)
        val semanticEntry = plan.expectedFiles.single { it.relativePath == "route-library/index.json" }
        assertEquals(routeIndex.size.toLong(), semanticEntry.sizeBytes)
        assertEquals(phoneOfflineStorageMigrationSha256(routeIndex), semanticEntry.sha256)
        assertEquals(PhoneOfflineStorageMigrationDecisionCounts(1, 2, 0), plan.decisionCounts)
    }

    @Test
    fun stagingHoldsCopyPlanRejectsMissingCopiesAndFilesOutsideTheManifest() {
        val copied = entry("maps/new.map", "aa")
        val adopted = entry("maps/alps.map", "bb")
        val expected = listOf(adopted, copied)

        assertTrue(phoneOfflineStorageStagingHoldsCopyPlan(listOf(copied), listOf(copied), expected))
        assertTrue(phoneOfflineStorageStagingHoldsCopyPlan(listOf(copied, adopted), listOf(copied), expected))
        assertFalse(phoneOfflineStorageStagingHoldsCopyPlan(emptyList(), listOf(copied), expected))
        assertFalse(
            phoneOfflineStorageStagingHoldsCopyPlan(
                listOf(copied, entry("maps/stray.map", "cc")),
                listOf(copied),
                expected,
            ),
        )
        val changedCopy = entry("maps/new.map", "changed")
        assertFalse(phoneOfflineStorageStagingHoldsCopyPlan(listOf(changedCopy), listOf(copied), expected))
    }

    @Test
    fun reconciliationPreservesTheLosingSourceUnderTheConflictDirectory() {
        val root = createTempDirectory(prefix = "phone-storage-plan-").toFile()
        try {
            val source = storageFile(root, "source", "maps/alps.map", "valid source")
            val target = entry("maps/alps.map", "target-sha", size = 12)
            File(root, "target/maps").mkdirs()
            File(root, "target/maps/alps.map").writeText("valid target")

            val files =
                reconcilePhoneOfflineStorageMigrationFiles(
                    sourceFiles = listOf(source),
                    targetFiles = listOf(target),
                    targetRoot = File(root, "target"),
                    reconciler = PhoneOfflineStorageReconciler { _, file -> file.readText().startsWith("valid") },
                )

            assertEquals(
                listOf(
                    "maps/alps.map",
                    "$PHONE_OFFLINE_MIGRATION_CONFLICT_DIRECTORY_NAME/maps/alps.map.source-${source.sha256.take(12)}",
                ),
                files.map { it.entry.relativePath },
            )
            assertEquals(target, files.first().entry)
            assertEquals(source.sha256, files.last().entry.sha256)
            assertEquals(PhoneOfflineStorageReconciliationDecision.COPY_SOURCE, files.last().decision)
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun reconciliationDropsARoutingPartialWhenAValidFinalFileExists() {
        val root = createTempDirectory(prefix = "phone-storage-plan-").toFile()
        try {
            val partial = storageFile(root, "source", "routing-segments/E5_N45.rd5.tmp", "partial")
            val final = storageFile(root, "source", "routing-segments/E5_N45.rd5", "valid final")

            val files =
                reconcilePhoneOfflineStorageMigrationFiles(
                    sourceFiles = listOf(partial, final),
                    targetFiles = emptyList(),
                    targetRoot = File(root, "target"),
                    reconciler = PhoneOfflineStorageReconciler { _, file -> file.readText().startsWith("valid") },
                )

            assertEquals(listOf("routing-segments/E5_N45.rd5"), files.map { it.entry.relativePath })
        } finally {
            root.deleteRecursively()
        }
    }

    private fun storageFile(
        root: File,
        side: String,
        relativePath: String,
        content: String,
    ): PhoneOfflineStorageFile {
        val file = File(root, "$side/$relativePath")
        file.parentFile?.mkdirs()
        file.writeText(content)
        return PhoneOfflineStorageFile(
            relativePath = relativePath,
            file = file,
            sizeBytes = file.length(),
            sha256 = phoneOfflineStorageMigrationSha256(content.toByteArray()),
        )
    }

    private fun planned(
        path: String,
        sha256: String,
        decision: PhoneOfflineStorageReconciliationDecision,
    ): PhoneOfflineStorageMigrationPlannedFile =
        PhoneOfflineStorageMigrationPlannedFile(
            entry = entry(path, sha256),
            source = PhoneOfflineStorageFile(path, File(path), 4L, sha256),
            decision = decision,
        )

    private fun entry(
        path: String,
        sha256: String,
        size: Long = 4L,
    ): PhoneOfflineStorageMigrationFileEntry = PhoneOfflineStorageMigrationFileEntry(path, size, sha256)
}
