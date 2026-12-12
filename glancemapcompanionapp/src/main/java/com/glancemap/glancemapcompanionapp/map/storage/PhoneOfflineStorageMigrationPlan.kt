package com.glancemap.glancemapcompanionapp.map.storage

import com.glancemap.glancemapcompanionapp.diagnostics.PhoneDownloadDiagnostics
import com.glancemap.glancemapcompanionapp.diagnostics.captureFileRef
import java.io.File
import java.security.MessageDigest

private const val PHONE_OFFLINE_MIGRATION_TEMPORARY_OVERHEAD_BYTES = 1L shl 20

private val REUSED_TARGET_DECISIONS =
    setOf(
        PhoneOfflineStorageReconciliationDecision.KEEP_TARGET_ONLY,
        PhoneOfflineStorageReconciliationDecision.REUSE_TARGET_IDENTICAL,
        PhoneOfflineStorageReconciliationDecision.KEEP_TARGET_VALID,
        PhoneOfflineStorageReconciliationDecision.KEEP_TARGET_INVALID,
        PhoneOfflineStorageReconciliationDecision.KEEP_LARGER_ROUTING_PARTIAL,
        PhoneOfflineStorageReconciliationDecision.PRESERVE_TARGET_CONFLICT,
    )

private val COPIED_SOURCE_DECISIONS =
    setOf(
        PhoneOfflineStorageReconciliationDecision.COPY_SOURCE,
        PhoneOfflineStorageReconciliationDecision.REPLACE_INVALID_TARGET,
    )

/** One file of the final tree: its manifest entry and where its content comes from. */
internal data class PhoneOfflineStorageMigrationPlannedFile(
    val entry: PhoneOfflineStorageMigrationFileEntry,
    val source: PhoneOfflineStorageFile?,
    val bytes: ByteArray? = null,
    val decision: PhoneOfflineStorageReconciliationDecision,
) {
    init {
        require(source != null || bytes != null)
    }
}

internal data class PhoneOfflineStorageMigrationDecisionCounts(
    val reusedFiles: Int,
    val copiedFiles: Int,
    val replacedFiles: Int,
)

/**
 * The final tree of a move, sorted by path, and which of its files are already on the target.
 * Adopted files stay where they are; only [copyPlan] is written to staging.
 */
internal data class PhoneOfflineStorageMigrationPlan(
    val files: List<PhoneOfflineStorageMigrationPlannedFile>,
    val adoptedPaths: Set<String>,
) {
    val expectedFiles: List<PhoneOfflineStorageMigrationFileEntry> = files.map { file -> file.entry }
    val copyPlan: List<PhoneOfflineStorageMigrationPlannedFile> =
        files.filterNot { file -> file.entry.relativePath in adoptedPaths }
    val copyEntries: List<PhoneOfflineStorageMigrationFileEntry> = copyPlan.map { file -> file.entry }
    val adoptedBytes: Long
        get() = expectedFiles.filter { it.relativePath in adoptedPaths }.sumOf { entry -> entry.sizeBytes }
    val decisionCounts: PhoneOfflineStorageMigrationDecisionCounts
        get() = phoneOfflineStorageMigrationDecisionCounts(files.map { file -> file.decision })
}

internal fun phoneOfflineStorageMigrationDecisionCounts(
    decisions: List<PhoneOfflineStorageReconciliationDecision>,
): PhoneOfflineStorageMigrationDecisionCounts =
    PhoneOfflineStorageMigrationDecisionCounts(
        reusedFiles = decisions.count { decision -> decision in REUSED_TARGET_DECISIONS },
        copiedFiles = decisions.count { decision -> decision in COPIED_SOURCE_DECISIONS },
        replacedFiles =
            decisions.count { decision ->
                decision == PhoneOfflineStorageReconciliationDecision.REPLACE_INVALID_TARGET
            },
    )

/**
 * Combines the file-by-file reconciliation with the merged route library and trip plan into
 * the final tree, and marks the files the target already holds unchanged as adopted.
 */
internal fun phoneOfflineStorageMigrationPlan(
    reconciledFiles: List<PhoneOfflineStorageMigrationPlannedFile>,
    semanticFiles: List<PhoneOfflineStorageSemanticFile>,
    targetFiles: List<PhoneOfflineStorageMigrationFileEntry>,
): PhoneOfflineStorageMigrationPlan {
    val files =
        (
            reconciledFiles +
                semanticFiles.map { semanticFile ->
                    PhoneOfflineStorageMigrationPlannedFile(
                        entry =
                            PhoneOfflineStorageMigrationFileEntry(
                                relativePath = semanticFile.relativePath,
                                sizeBytes =
                                    semanticFile.bytes?.size?.toLong()
                                        ?: checkNotNull(semanticFile.source).sizeBytes,
                                sha256 =
                                    semanticFile.bytes?.let(::phoneOfflineStorageMigrationSha256)
                                        ?: checkNotNull(semanticFile.source).sha256,
                            ),
                        source = semanticFile.source,
                        bytes = semanticFile.bytes,
                        decision = semanticFile.decision,
                    )
                }
        ).sortedBy { file -> file.entry.relativePath }
    // Files already on the target with the same content are adopted at the switch (moved out of
    // the backup of the old target) instead of being copied into staging a second time.
    return PhoneOfflineStorageMigrationPlan(
        files = files,
        adoptedPaths = phoneOfflineStorageAdoptedPaths(files.map { file -> file.entry }, targetFiles),
    )
}

internal fun phoneOfflineStorageMigrationSpaceRequirement(
    expectedFiles: List<PhoneOfflineStorageMigrationFileEntry>,
    stagedFiles: List<PhoneOfflineStorageMigrationFileEntry>,
    temporaryOverheadBytes: Long = PHONE_OFFLINE_MIGRATION_TEMPORARY_OVERHEAD_BYTES,
): PhoneOfflineStorageMigrationSpaceRequirement {
    val stagedByPath = stagedFiles.associateBy(PhoneOfflineStorageMigrationFileEntry::relativePath)
    val matchingExpected = expectedFiles.filter { expected -> stagedByPath[expected.relativePath] == expected }
    val stagedBytes = matchingExpected.sumOf(PhoneOfflineStorageMigrationFileEntry::sizeBytes)
    val remainingBytes =
        expectedFiles
            .filterNot { expected -> stagedByPath[expected.relativePath] == expected }
            .sumOf(PhoneOfflineStorageMigrationFileEntry::sizeBytes)
    return PhoneOfflineStorageMigrationSpaceRequirement(
        totalBytes = expectedFiles.sumOf(PhoneOfflineStorageMigrationFileEntry::sizeBytes),
        stagedBytes = stagedBytes,
        remainingBytes = remainingBytes,
        temporaryOverheadBytes = temporaryOverheadBytes.coerceAtLeast(0L).coerceAtMost(remainingBytes),
    )
}

/**
 * Manifest paths whose file already sits on the target with the same size and checksum. These are
 * kept in place (adopted at the switch) rather than copied into staging a second time.
 */
internal fun phoneOfflineStorageAdoptedPaths(
    expectedFiles: List<PhoneOfflineStorageMigrationFileEntry>,
    targetFiles: List<PhoneOfflineStorageMigrationFileEntry>,
): Set<String> {
    val targetByPath = targetFiles.associateBy(PhoneOfflineStorageMigrationFileEntry::relativePath)
    return expectedFiles
        .filter { expected -> targetByPath[expected.relativePath] == expected }
        .mapTo(hashSetOf(), PhoneOfflineStorageMigrationFileEntry::relativePath)
}

/** Staging is ready when it holds the whole copy plan and nothing outside the manifest. */
internal fun phoneOfflineStorageStagingHoldsCopyPlan(
    staged: List<PhoneOfflineStorageMigrationFileEntry>,
    copyEntries: List<PhoneOfflineStorageMigrationFileEntry>,
    expectedFiles: List<PhoneOfflineStorageMigrationFileEntry>,
): Boolean {
    val expected = expectedFiles.toHashSet()
    val stagedSet = staged.toHashSet()
    return staged.all { entry -> entry in expected } && copyEntries.all { entry -> entry in stagedSet }
}

internal fun phoneOfflineStorageMigrationSha256(bytes: ByteArray): String =
    MessageDigest
        .getInstance("SHA-256")
        .digest(bytes)
        .joinToString("") { byte -> "%02x".format(byte) }

/**
 * Reconciles the immutable managed files of both trees path by path. A routing partial is dropped
 * when a valid final file for it exists on either side; a source file that loses a conflict is kept
 * under the conflict directory for recovery.
 */
@Suppress("LongMethod") // Reconciliation must be assembled in one deterministic relative-path pass.
internal fun reconcilePhoneOfflineStorageMigrationFiles(
    sourceFiles: List<PhoneOfflineStorageFile>,
    targetFiles: List<PhoneOfflineStorageMigrationFileEntry>,
    targetRoot: File,
    reconciler: PhoneOfflineStorageReconciler,
): List<PhoneOfflineStorageMigrationPlannedFile> {
    val sourceByPath = sourceFiles.associateBy(PhoneOfflineStorageFile::relativePath)
    val targetByPath =
        targetFiles.associate { entry ->
            entry.relativePath to
                PhoneOfflineStorageFile(
                    relativePath = entry.relativePath,
                    file = File(targetRoot, entry.relativePath),
                    sizeBytes = entry.sizeBytes,
                    sha256 = entry.sha256,
                    modifiedMillis = entry.modifiedMillis,
                )
        }
    val routingFiles =
        (sourceFiles + targetByPath.values).filter { file ->
            phoneOfflineStorageAssetKind(file.relativePath) == PhoneOfflineStorageAssetKind.ROUTING
        }
    val validRoutingFinalPaths =
        routingFiles
            .filter { file ->
                reconciler.isValid(PhoneOfflineStorageAssetKind.ROUTING, file.file)
            }.mapTo(mutableSetOf(), PhoneOfflineStorageFile::relativePath)
    val reconciled = mutableListOf<PhoneOfflineStorageMigrationPlannedFile>()
    (sourceByPath.keys + targetByPath.keys)
        .sorted()
        .filterNot { path ->
            phoneOfflineStorageAssetKind(path) == PhoneOfflineStorageAssetKind.ROUTING_PARTIAL &&
                routingFinalPathForPartial(path) in validRoutingFinalPaths
        }.forEach { path ->
            val source = sourceByPath[path]
            val target = targetByPath[path]
            val result = reconciler.reconcile(source, target)
            if (result.decision !in UNREMARKABLE_DECISIONS) {
                PhoneDownloadDiagnostics.log(
                    "StorageMigration",
                    "decision=${result.decision.name.lowercase()} " +
                        "preserveSourceConflict=${result.preserveSourceConflict} file=${captureFileRef(path)}",
                )
            }
            reconciled +=
                PhoneOfflineStorageMigrationPlannedFile(
                    entry =
                        PhoneOfflineStorageMigrationFileEntry(
                            result.selected.relativePath,
                            result.selected.sizeBytes,
                            result.selected.sha256,
                            result.selected.modifiedMillis,
                        ),
                    source = result.selected,
                    decision = result.decision,
                )
            if (result.preserveSourceConflict && source != null) {
                reconciled +=
                    PhoneOfflineStorageMigrationPlannedFile(
                        entry =
                            PhoneOfflineStorageMigrationFileEntry(
                                relativePath =
                                    "$PHONE_OFFLINE_MIGRATION_CONFLICT_DIRECTORY_NAME/" +
                                        "${source.relativePath}.source-${source.sha256.take(12)}",
                                sizeBytes = source.sizeBytes,
                                sha256 = source.sha256,
                            ),
                        source = source,
                        decision = PhoneOfflineStorageReconciliationDecision.COPY_SOURCE,
                    )
            }
        }
    PhoneDownloadDiagnostics.log("StorageMigration", phoneOfflineStorageDecisionSummary(reconciled))
    return reconciled.sortedBy { file -> file.entry.relativePath }
}

/** Kept target files need no line each; the summary counts them. */
private val UNREMARKABLE_DECISIONS =
    setOf(
        PhoneOfflineStorageReconciliationDecision.KEEP_TARGET_ONLY,
        PhoneOfflineStorageReconciliationDecision.REUSE_TARGET_IDENTICAL,
    )

/** `decisions files=N keep_target_only=… copy_source=…`, every decision with at least one file. */
internal fun phoneOfflineStorageDecisionSummary(files: List<PhoneOfflineStorageMigrationPlannedFile>): String =
    "decisions files=${files.size} " +
        files
            .groupingBy { file -> file.decision }
            .eachCount()
            .toSortedMap()
            .entries
            .joinToString(" ") { (decision, count) -> "${decision.name.lowercase()}=$count" }

private fun routingFinalPathForPartial(path: String): String? =
    when {
        path.endsWith(".rd5.tmp", ignoreCase = true) -> path.removeSuffix(".tmp")
        path.endsWith(".rd5.import.part", ignoreCase = true) -> path.removeSuffix(".import.part")
        else -> null
    }
