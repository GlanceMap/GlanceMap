package com.glancemap.glancemapcompanionapp.map

import android.content.Context
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.diagnostics.PhoneDownloadDiagnostics
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.Properties
import java.util.UUID

private const val PHONE_OFFLINE_MIGRATION_TEMPORARY_OVERHEAD_BYTES = 1L shl 20
private const val MIGRATION_TELEMETRY_INTERVAL_NANOS = 5_000_000_000L

internal enum class PhoneOfflineStorageMigrationPhase {
    IDLE,
    COPYING,
    VERIFYING,
    SWITCHING,
    CLEANUP,
    COMPLETE,
    FAILED,
    CANCELLED,
}

internal fun phoneOfflineStorageMigrationPercent(
    copiedFiles: Int,
    totalFiles: Int,
    copiedBytes: Long = 0L,
    totalBytes: Long = 0L,
): Int? =
    if (totalBytes > 0L) {
        (copiedBytes.toDouble() * 100.0 / totalBytes.toDouble()).toInt().coerceIn(0, 100)
    } else {
        totalFiles.takeIf { it > 0 }?.let {
            (copiedFiles.toLong().coerceAtLeast(0L) * 100L / it.toLong())
                .toInt()
                .coerceIn(0, 100)
        }
    }

internal data class PhoneOfflineStorageMigrationState(
    val phase: PhoneOfflineStorageMigrationPhase = PhoneOfflineStorageMigrationPhase.IDLE,
    val source: PhoneOfflineStorageLocation? = null,
    val target: PhoneOfflineStorageLocation? = null,
    val copiedFiles: Int = 0,
    val totalFiles: Int = 0,
    val reusedFiles: Int = 0,
    val replacedFiles: Int = 0,
    val requiredSpaceBytes: Long = 0L,
    val availableSpaceBytes: Long = 0L,
    val copiedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val canCancel: Boolean = false,
    val message: String? = null,
    /** True while existing files are compared, before the copy plan and any progress exist. */
    val checking: Boolean = false,
) {
    val percent: Int?
        get() = phoneOfflineStorageMigrationPercent(copiedFiles, totalFiles, copiedBytes, totalBytes)
}

internal data class PhoneOfflineStorageMigrationProgress(
    val phase: PhoneOfflineStorageMigrationPhase,
    val source: PhoneOfflineStorageLocation,
    val target: PhoneOfflineStorageLocation,
    val copiedFiles: Int,
    val totalFiles: Int,
    val requiredSpaceBytes: Long,
    val availableSpaceBytes: Long,
    val copiedBytes: Long = 0L,
    val totalBytes: Long = 0L,
)

internal data class PhoneOfflineStorageMigrationFileEntry(
    val relativePath: String,
    val sizeBytes: Long,
    val sha256: String,
)

private typealias FileEntry = PhoneOfflineStorageMigrationFileEntry

internal data class PhoneOfflineStorageMigrationSpaceRequirement(
    val totalBytes: Long,
    val stagedBytes: Long,
    val remainingBytes: Long,
    val temporaryOverheadBytes: Long,
) {
    val requiredSpaceBytes: Long
        get() = remainingBytes + temporaryOverheadBytes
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

internal enum class PhoneOfflineStorageMigrationError {
    EXTERNAL_UNAVAILABLE,
    MIGRATION_ALREADY_PENDING,
    INSUFFICIENT_SPACE,
    TARGET_NOT_EMPTY,
    COPY_FAILED,
    VERIFY_FAILED,
    SWITCH_FAILED,
    CLEANUP_FAILED,
}

internal sealed interface PhoneOfflineStorageMigrationResult {
    data class Success(
        val source: PhoneOfflineStorageLocation,
        val target: PhoneOfflineStorageLocation,
        val movedFiles: Int,
        val reusedFiles: Int = 0,
        val copiedFiles: Int = movedFiles,
        val replacedFiles: Int = 0,
    ) : PhoneOfflineStorageMigrationResult

    data class Failure(
        val error: PhoneOfflineStorageMigrationError,
        val message: String,
    ) : PhoneOfflineStorageMigrationResult
}

internal data class PhoneOfflineStorageMigrationJournal(
    val source: PhoneOfflineStorageLocation,
    val target: PhoneOfflineStorageLocation,
    val sourceRootPath: String,
    val targetRootPath: String,
    val stagingRootPath: String,
    val backupRootPath: String,
    val phase: PhoneOfflineStorageMigrationPhase,
    val manifestPath: String? = null,
)

/**
 * Moves the shared file tree only after a verified copy is ready.
 * The complete staging tree is intentional: the inactive target can be a different Android
 * storage volume, so root-level adoption would remove the rollback copy before activation was
 * verified. Valid staged entries are reused on every retry to avoid restarting interrupted work.
 * Test-only roots and journal make the transactional boundary independently testable.
 */
@Suppress(
    "LargeClass",
    "LongParameterList",
    "TooManyFunctions",
) // The migration class owns one transactional journal boundary.
internal class PhoneOfflineStorageMigration(
    private val storage: PhoneOfflineStorage?,
    private val fixedSourceRoot: File?,
    private val fixedTargetRoot: File?,
    private val fixedJournalFile: File?,
    private val fixedSourceLocation: PhoneOfflineStorageLocation?,
    private val fixedTargetLocation: PhoneOfflineStorageLocation?,
    private val reconciler: PhoneOfflineStorageReconciler,
    private val text: (Int) -> String,
    private val availableSpace: (File) -> Long = { directory -> directory.usableSpace },
) {
    private val mutex = Mutex()

    constructor(context: Context) :
        this(
            storage = PhoneOfflineStorage(context.applicationContext),
            text = context.applicationContext::getString,
            fixedSourceRoot = null,
            fixedTargetRoot = null,
            fixedJournalFile = null,
            fixedSourceLocation = null,
            fixedTargetLocation = null,
            reconciler = PhoneOfflineStorageReconciler(),
        )

    internal constructor(
        sourceRoot: File,
        targetRoot: File,
        journalFile: File,
        text: (Int) -> String,
        reconciler: PhoneOfflineStorageReconciler = PhoneOfflineStorageReconciler(),
        availableSpace: (File) -> Long = { directory -> directory.usableSpace },
    ) :
        this(
            storage = null,
            text = text,
            fixedSourceRoot = sourceRoot,
            fixedTargetRoot = targetRoot,
            fixedJournalFile = journalFile,
            fixedSourceLocation = PhoneOfflineStorageLocation.INTERNAL,
            fixedTargetLocation = PhoneOfflineStorageLocation.EXTERNAL,
            reconciler = reconciler,
            availableSpace = availableSpace,
        )

    fun pending(): PhoneOfflineStorageMigrationJournal? = readJournal(journalFile())

    suspend fun move(
        target: PhoneOfflineStorageLocation,
        onProgress: suspend (PhoneOfflineStorageMigrationProgress) -> Unit = {},
    ): PhoneOfflineStorageMigrationResult =
        mutex.withLock {
            withContext(Dispatchers.IO) {
                var lastTelemetryAt = 0L
                var lastPhase: PhoneOfflineStorageMigrationPhase? = null
                moveLocked(target) { progress ->
                    val now = System.nanoTime()
                    if (progress.phase != lastPhase || now - lastTelemetryAt >= MIGRATION_TELEMETRY_INTERVAL_NANOS) {
                        PhoneDownloadDiagnostics.log(
                            "StorageMigration",
                            "phase=${progress.phase.name.lowercase()} " +
                                "files=${progress.copiedFiles}/${progress.totalFiles} " +
                                "bytes=${progress.copiedBytes}/${progress.totalBytes}",
                        )
                        lastTelemetryAt = now
                        lastPhase = progress.phase
                    }
                    onProgress(progress)
                }
            }
        }

    @Suppress(
        "ComplexCondition",
        "CyclomaticComplexMethod",
        "LongMethod",
        "NestedBlockDepth",
        "ReturnCount",
        "TooGenericExceptionCaught",
    ) // The copy/verify/switch journal is one auditable transaction boundary.
    private suspend fun moveLocked(
        target: PhoneOfflineStorageLocation,
        onProgress: suspend (PhoneOfflineStorageMigrationProgress) -> Unit,
    ): PhoneOfflineStorageMigrationResult {
        val migrationContext = currentCoroutineContext()
        val checkActive = { migrationContext.ensureActive() }
        val targetRoot =
            (fixedTargetRoot ?: storage?.canonicalRoot(target))
                ?: return PhoneOfflineStorageMigrationResult.Failure(
                    PhoneOfflineStorageMigrationError.EXTERNAL_UNAVAILABLE,
                    text(R.string.storage_migration_the_selected_storage_is_unavailable),
                )
        val pending = readJournal(journalFile())
        if (pending != null && pending.target != target) {
            return PhoneOfflineStorageMigrationResult.Failure(
                PhoneOfflineStorageMigrationError.MIGRATION_ALREADY_PENDING,
                text(
                    R.string.storage_migration_finish_the_pending_move_to_value_first,
                ).format(text(pending.target.labelResource())),
            )
        }
        val sourceLocation = pending?.source ?: fixedSourceLocation ?: checkNotNull(storage).location()
        val sourceRoot = pending?.let(::sourceRoot) ?: fixedSourceRoot ?: checkNotNull(storage).activeRoot()
        if (sourceRoot.absoluteFile == targetRoot.absoluteFile && pending == null) {
            storage?.setLocation(target)
            return PhoneOfflineStorageMigrationResult.Success(sourceLocation, target, 0)
        }

        var journal =
            pending ?: PhoneOfflineStorageMigrationJournal(
                source = sourceLocation,
                target = target,
                sourceRootPath = sourceRoot.absolutePath,
                targetRootPath = targetRoot.absolutePath,
                stagingRootPath = File(targetRoot.parentFile, ".GlanceMap-migration-${UUID.randomUUID()}").absolutePath,
                backupRootPath = File(targetRoot.parentFile, ".GlanceMap-backup-${UUID.randomUUID()}").absolutePath,
                phase = PhoneOfflineStorageMigrationPhase.COPYING,
            )
        val stagingRoot = File(journal.stagingRootPath)
        val finalTargetRoot = File(journal.targetRootPath)
        if (journal.phase == PhoneOfflineStorageMigrationPhase.SWITCHING ||
            journal.phase == PhoneOfflineStorageMigrationPhase.CLEANUP
        ) {
            return try {
                recoverInterruptedSwitch(journal, onProgress)
            } catch (error: kotlinx.coroutines.CancellationException) {
                throw error
            } catch (error: Exception) {
                failure(
                    journal,
                    PhoneOfflineStorageMigrationError.SWITCH_FAILED,
                    error.message ?: text(R.string.storage_migration_the_interrupted_storage_switch_could_not_be),
                )
            }
        }
        val hashCache = mutableMapOf<String, String>()
        PhoneDownloadDiagnostics.log(
            "StorageMigration",
            "phase=checking source=${journal.source} target=${journal.target}",
        )
        val validityCache = mutableMapOf<String, Boolean>()
        val sourceFiles = managedFiles(sourceRoot, hashCache, checkActive)
        val targetFiles = allFiles(finalTargetRoot, hashCache, checkActive)
        val reconciliation =
            reconcileFiles(
                sourceFiles = sourceFiles.filterNot { file -> isPhoneOfflineStorageMutableDataPath(file.relativePath) },
                targetFiles = targetFiles.filterNot { file -> isPhoneOfflineStorageMutableDataPath(file.relativePath) },
                targetRoot = finalTargetRoot,
                reconciler =
                    PhoneOfflineStorageReconciler { kind, file ->
                        validityCache.getOrPut(file.absolutePath) {
                            reconciler.isValid(kind, file)
                        }
                    },
            )
        val mutableReconciliation =
            reconcilePhoneOfflineMutableData(
                sourceFiles = sourceFiles,
                targetFiles =
                    targetFiles.map { entry ->
                        PhoneOfflineStorageFile(
                            relativePath = entry.relativePath,
                            file = File(finalTargetRoot, entry.relativePath),
                            sizeBytes = entry.sizeBytes,
                            sha256 = entry.sha256,
                        )
                    },
                sourceLocation = journal.source,
                targetLocation = journal.target,
                migrationId = File(journal.stagingRootPath).name.removePrefix(".GlanceMap-migration-"),
            )
        PhoneDownloadDiagnostics.log(
            "StorageMigration",
            "RouteLibrary sourceRouteCount=${mutableReconciliation.sourceRouteCount} " +
                "targetRouteCount=${mutableReconciliation.targetRouteCount} " +
                "mergedRouteCount=${mutableReconciliation.mergedRouteCount} " +
                "sourceWins=${mutableReconciliation.sourceWinsCount} " +
                "targetOnly=${mutableReconciliation.targetOnlyRouteCount} " +
                "orphanedDropped=${mutableReconciliation.orphanedRoutesDropped} " +
                "selected=${mutableReconciliation.selectedRouteId != null}",
        )
        PhoneDownloadDiagnostics.log(
            "StorageMigration",
            "MissionPlan sourcePresent=${mutableReconciliation.missionSourcePresent} " +
                "targetPresent=${mutableReconciliation.missionTargetPresent} " +
                "identical=${mutableReconciliation.missionIdentical} " +
                "conflictPreserved=${mutableReconciliation.missionConflictPreserved} " +
                "activeSourceChosen=${mutableReconciliation.missionActiveSourceChosen}",
        )
        val reconciledFiles =
            (
                reconciliation.files +
                    mutableReconciliation.files.map { semanticFile ->
                        ReconciledFile(
                            entry =
                                FileEntry(
                                    relativePath = semanticFile.relativePath,
                                    sizeBytes =
                                        semanticFile.bytes?.size?.toLong()
                                            ?: checkNotNull(semanticFile.source).sizeBytes,
                                    sha256 =
                                        semanticFile.bytes?.let(::sha256)
                                            ?: checkNotNull(semanticFile.source).sha256,
                                ),
                            source = semanticFile.source,
                            bytes = semanticFile.bytes,
                            decision = semanticFile.decision,
                        )
                    }
            ).sortedBy { file -> file.entry.relativePath }
        val expectedFiles = reconciledFiles.map(ReconciledFile::entry)
        // Files already on the target with the same content are adopted at the switch (moved out of
        // the backup of the old target) instead of being copied into staging a second time.
        val adoptedPaths = phoneOfflineStorageAdoptedPaths(expectedFiles, targetFiles)
        val copyPlan = reconciledFiles.filterNot { file -> file.entry.relativePath in adoptedPaths }
        val copyEntries = copyPlan.map(ReconciledFile::entry)
        PhoneDownloadDiagnostics.log(
            "StorageMigration",
            "plan files=${expectedFiles.size} adopted=${adoptedPaths.size} " +
                "adoptedBytes=${
                    expectedFiles.filter { it.relativePath in adoptedPaths }.sumOf(FileEntry::sizeBytes)
                } " +
                "copy=${copyEntries.size} copyBytes=${copyEntries.sumOf(FileEntry::sizeBytes)}",
        )
        val targetParent = finalTargetRoot.parentFile
        if (targetParent == null || (!targetParent.exists() && !targetParent.mkdirs())) {
            return failure(
                journal,
                PhoneOfflineStorageMigrationError.SWITCH_FAILED,
                text(R.string.storage_migration_the_selected_storage_directory_cannot_be_created),
            )
        }
        if (!pruneStaging(File(journal.stagingRootPath), expectedFiles)) {
            return failure(
                journal,
                PhoneOfflineStorageMigrationError.COPY_FAILED,
                text(R.string.storage_migration_obsolete_migration_staging_files_could_not_be),
            )
        }
        val stagedFiles =
            copyEntries.filter { entry -> matches(File(stagingRoot, entry.relativePath), entry, checkActive) }
        val spaceRequirement =
            phoneOfflineStorageMigrationSpaceRequirement(
                expectedFiles = copyEntries,
                stagedFiles = stagedFiles,
            )
        val availableBytes = availableSpace(targetParent)
        PhoneDownloadDiagnostics.log(
            "StorageMigration",
            "phase=${journal.phase.name.lowercase()} staged=${spaceRequirement.stagedBytes} " +
                "remaining=${spaceRequirement.remainingBytes} required=${spaceRequirement.requiredSpaceBytes} " +
                "available=$availableBytes",
        )
        if (availableBytes < spaceRequirement.requiredSpaceBytes &&
            journal.phase == PhoneOfflineStorageMigrationPhase.COPYING
        ) {
            return failure(
                journal,
                PhoneOfflineStorageMigrationError.INSUFFICIENT_SPACE,
                text(
                    R.string.storage_migration_not_enough_free_space_value_bytes_required,
                ).format(spaceRequirement.requiredSpaceBytes) +
                    text(R.string.storage_migration_for_the_remaining_files_value_available).format(availableBytes),
            )
        }

        return try {
            if (journal.phase == PhoneOfflineStorageMigrationPhase.VERIFYING &&
                !stagingHoldsCopyPlan(allFiles(stagingRoot, checkActive = checkActive), copyEntries, expectedFiles)
            ) {
                // A failed verification keeps its semantic phase in the journal, but a retry
                // must recopy entries which did not pass the manifest check.
                journal = journal.copy(phase = PhoneOfflineStorageMigrationPhase.COPYING)
                writeJournal(journalFile(), journal)
                if (availableBytes < spaceRequirement.requiredSpaceBytes) {
                    return failure(
                        journal,
                        PhoneOfflineStorageMigrationError.INSUFFICIENT_SPACE,
                        text(
                            R.string.storage_migration_not_enough_free_space_value_bytes_required,
                        ).format(spaceRequirement.requiredSpaceBytes) +
                            text(
                                R.string.storage_migration_for_the_remaining_files_value_available,
                            ).format(availableBytes),
                    )
                }
            }
            if (journal.phase == PhoneOfflineStorageMigrationPhase.COPYING) {
                writeJournal(journalFile(), journal)
                if (!stagingRoot.exists() && !stagingRoot.mkdirs()) {
                    return failure(
                        journal,
                        PhoneOfflineStorageMigrationError.COPY_FAILED,
                        text(R.string.storage_migration_the_migration_staging_directory_cannot_be_created),
                    )
                }
                onProgress(
                    PhoneOfflineStorageMigrationProgress(
                        phase = PhoneOfflineStorageMigrationPhase.COPYING,
                        source = journal.source,
                        target = journal.target,
                        copiedFiles = stagedFiles.size,
                        totalFiles = copyEntries.size,
                        requiredSpaceBytes = spaceRequirement.requiredSpaceBytes,
                        availableSpaceBytes = availableBytes,
                        copiedBytes = spaceRequirement.stagedBytes,
                        totalBytes = spaceRequirement.totalBytes,
                    ),
                )
                var copiedFiles = stagedFiles.size
                var copiedBytes = spaceRequirement.stagedBytes
                val verifiedStagedFiles = stagedFiles.associateBy(FileEntry::relativePath).toMutableMap()
                copyPlan.forEach { reconciledFile ->
                    currentCoroutineContext().ensureActive()
                    val entry = reconciledFile.entry
                    val stagingFile = File(stagingRoot, entry.relativePath)
                    val wasAlreadyStaged = entry.relativePath in verifiedStagedFiles
                    if (!wasAlreadyStaged) {
                        if (reconciledFile.bytes != null) {
                            writeBytes(reconciledFile.bytes, stagingFile)
                        } else {
                            copyPhoneOfflineStorageFile(
                                checkNotNull(reconciledFile.source).file,
                                stagingFile,
                            ) { bytes ->
                                onProgress(
                                    PhoneOfflineStorageMigrationProgress(
                                        phase = PhoneOfflineStorageMigrationPhase.COPYING,
                                        source = journal.source,
                                        target = journal.target,
                                        copiedFiles = copiedFiles,
                                        totalFiles = copyEntries.size,
                                        requiredSpaceBytes =
                                            (spaceRequirement.totalBytes - copiedBytes - bytes).coerceAtLeast(0L),
                                        availableSpaceBytes = availableBytes,
                                        copiedBytes = copiedBytes + bytes,
                                        totalBytes = spaceRequirement.totalBytes,
                                    ),
                                )
                            }
                        }
                        if (!matches(stagingFile, entry, checkActive)) {
                            return failure(
                                journal,
                                PhoneOfflineStorageMigrationError.COPY_FAILED,
                                text(
                                    R.string.storage_migration_the_copied_file_could_not_be_verified,
                                ).format(entry.relativePath),
                            )
                        }
                        copiedFiles += 1
                        copiedBytes += entry.sizeBytes
                        verifiedStagedFiles[entry.relativePath] = entry
                    }
                    val currentSpaceRequirement =
                        phoneOfflineStorageMigrationSpaceRequirement(
                            expectedFiles = copyEntries,
                            stagedFiles = verifiedStagedFiles.values.toList(),
                        )
                    onProgress(
                        PhoneOfflineStorageMigrationProgress(
                            phase = PhoneOfflineStorageMigrationPhase.COPYING,
                            source = journal.source,
                            target = journal.target,
                            copiedFiles = copiedFiles,
                            totalFiles = copyEntries.size,
                            requiredSpaceBytes = currentSpaceRequirement.requiredSpaceBytes,
                            availableSpaceBytes = availableSpace(targetParent),
                            copiedBytes = copiedBytes,
                            totalBytes = spaceRequirement.totalBytes,
                        ),
                    )
                }
                journal = journal.copy(phase = PhoneOfflineStorageMigrationPhase.VERIFYING)
                writeJournal(journalFile(), journal)
            }

            onProgress(
                PhoneOfflineStorageMigrationProgress(
                    phase = PhoneOfflineStorageMigrationPhase.VERIFYING,
                    source = journal.source,
                    target = journal.target,
                    copiedFiles = copyEntries.size,
                    totalFiles = copyEntries.size,
                    requiredSpaceBytes = 0L,
                    availableSpaceBytes = availableSpace(targetParent),
                    copiedBytes = spaceRequirement.totalBytes,
                    totalBytes = spaceRequirement.totalBytes,
                ),
            )
            val verified = allFiles(stagingRoot, checkActive = checkActive)
            if (!stagingHoldsCopyPlan(verified, copyEntries, expectedFiles)) {
                return failure(
                    journal,
                    PhoneOfflineStorageMigrationError.VERIFY_FAILED,
                    text(R.string.storage_migration_the_staged_glancemap_data_did_not_pass),
                )
            }

            if (journal.manifestPath == null) {
                journal =
                    journal.copy(
                        manifestPath =
                            File(
                                targetParent,
                                ".GlanceMap-migration-${UUID.randomUUID()}.manifest",
                            ).absolutePath,
                    )
            }
            writeManifest(File(checkNotNull(journal.manifestPath)), expectedFiles)
            writeJournal(journalFile(), journal)
            onProgress(
                PhoneOfflineStorageMigrationProgress(
                    phase = PhoneOfflineStorageMigrationPhase.SWITCHING,
                    source = journal.source,
                    target = journal.target,
                    copiedFiles = copyEntries.size,
                    totalFiles = copyEntries.size,
                    requiredSpaceBytes = 0L,
                    availableSpaceBytes = availableSpace(targetParent),
                    copiedBytes = spaceRequirement.totalBytes,
                    totalBytes = spaceRequirement.totalBytes,
                ),
            )
            checkActive()
            val switchingJournal = journal.copy(phase = PhoneOfflineStorageMigrationPhase.SWITCHING)
            writeJournal(journalFile(), switchingJournal)
            journal = switchingJournal
            promoteVerifiedStaging(
                journal = switchingJournal,
                expectedFiles = expectedFiles,
                onProgress = onProgress,
                // Copied files were hashed in staging and adopted ones while checking, then only renamed.
                contentVerified = true,
                reusedFiles =
                    reconciledFiles.count { file ->
                        file.decision in
                            setOf(
                                PhoneOfflineStorageReconciliationDecision.KEEP_TARGET_ONLY,
                                PhoneOfflineStorageReconciliationDecision.REUSE_TARGET_IDENTICAL,
                                PhoneOfflineStorageReconciliationDecision.KEEP_TARGET_VALID,
                                PhoneOfflineStorageReconciliationDecision.KEEP_TARGET_INVALID,
                                PhoneOfflineStorageReconciliationDecision.KEEP_LARGER_ROUTING_PARTIAL,
                                PhoneOfflineStorageReconciliationDecision.PRESERVE_TARGET_CONFLICT,
                            )
                    },
                copiedFiles =
                    reconciledFiles.count { file ->
                        file.decision in
                            setOf(
                                PhoneOfflineStorageReconciliationDecision.COPY_SOURCE,
                                PhoneOfflineStorageReconciliationDecision.REPLACE_INVALID_TARGET,
                            )
                    },
                replacedFiles =
                    reconciledFiles.count { file ->
                        file.decision == PhoneOfflineStorageReconciliationDecision.REPLACE_INVALID_TARGET
                    },
            )
        } catch (error: kotlinx.coroutines.CancellationException) {
            throw error
        } catch (error: Exception) {
            failure(
                journal = journal,
                error = PhoneOfflineStorageMigrationError.COPY_FAILED,
                message = error.message ?: text(R.string.storage_migration_the_glancemap_data_move_failed),
            )
        }
    }

    @Suppress("CyclomaticComplexMethod", "LongMethod") // Recovery enumerates each crash-visible root combination.
    private suspend fun recoverInterruptedSwitch(
        journal: PhoneOfflineStorageMigrationJournal,
        onProgress: suspend (PhoneOfflineStorageMigrationProgress) -> Unit,
    ): PhoneOfflineStorageMigrationResult {
        val finalTargetRoot = File(journal.targetRootPath)
        val stagingRoot = File(journal.stagingRootPath)
        val backupRoot = File(journal.backupRootPath)
        val expectedFiles = journal.manifestPath?.let { readManifest(File(it)) }
        PhoneDownloadDiagnostics.log(
            "StorageMigration",
            "recover phase=${journal.phase.name.lowercase()} target=${finalTargetRoot.isDirectory} " +
                "staging=${stagingRoot.exists()} backup=${backupRoot.exists()} " +
                "manifest=${expectedFiles != null}",
        )
        if (expectedFiles == null) {
            return recoverLegacySwitch(journal)
        }

        val finalValid = matchesRoot(finalTargetRoot, expectedFiles)
        // Staging holds only copied files; the rest are adopted from the old target at promotion.
        val adoptionRoot = if (backupRoot.isDirectory) backupRoot else finalTargetRoot
        val stagingValid = stagingCanBePromoted(stagingRoot, adoptionRoot, expectedFiles)
        return when {
            finalValid && !stagingRoot.exists() -> {
                PhoneDownloadDiagnostics.log("StorageMigration", "recovery action=finish_cleanup")
                val cleanupJournal = journal.copy(phase = PhoneOfflineStorageMigrationPhase.CLEANUP)
                writeJournal(journalFile(), cleanupJournal)
                finishCleanup(cleanupJournal, expectedFiles.size, expectedFiles = expectedFiles)
            }
            finalValid && stagingValid -> {
                PhoneDownloadDiagnostics.log("StorageMigration", "recovery action=discard_verified_duplicate")
                if (stagingRoot.exists() && !stagingRoot.deleteRecursively()) {
                    failure(
                        journal,
                        PhoneOfflineStorageMigrationError.CLEANUP_FAILED,
                        text(R.string.storage_migration_the_duplicate_migration_staging_directory_could_not),
                    )
                } else {
                    val cleanupJournal = journal.copy(phase = PhoneOfflineStorageMigrationPhase.CLEANUP)
                    writeJournal(journalFile(), cleanupJournal)
                    finishCleanup(cleanupJournal, expectedFiles.size, expectedFiles = expectedFiles)
                }
            }
            stagingValid -> {
                PhoneDownloadDiagnostics.log("StorageMigration", "recovery action=promote_verified_staging")
                promoteVerifiedStaging(
                    journal = journal,
                    expectedFiles = expectedFiles,
                    onProgress = onProgress,
                )
            }
            finalTargetRoot.isDirectory && !stagingRoot.exists() && backupRoot.isDirectory -> {
                PhoneDownloadDiagnostics.log("StorageMigration", "recovery action=finish_adoption")
                finishAdoption(journal, expectedFiles)
            }
            !finalTargetRoot.exists() && backupRoot.exists() -> {
                PhoneDownloadDiagnostics.warn("StorageMigration", "recovery action=restore_backup")
                restoreBackupForRetry(journal, finalTargetRoot, stagingRoot, backupRoot)
            }
            finalValid -> {
                PhoneDownloadDiagnostics.log("StorageMigration", "recovery action=discard_invalid_staging")
                if (stagingRoot.exists() && !stagingRoot.deleteRecursively()) {
                    failure(
                        journal,
                        PhoneOfflineStorageMigrationError.CLEANUP_FAILED,
                        text(R.string.storage_migration_the_invalid_migration_staging_directory_could_not),
                    )
                } else {
                    val cleanupJournal = journal.copy(phase = PhoneOfflineStorageMigrationPhase.CLEANUP)
                    writeJournal(journalFile(), cleanupJournal)
                    finishCleanup(cleanupJournal, expectedFiles.size, expectedFiles = expectedFiles)
                }
            }
            else ->
                failure(
                    journal,
                    PhoneOfflineStorageMigrationError.VERIFY_FAILED,
                    text(R.string.storage_migration_the_migration_staging_data_is_incomplete_and),
                    recoveryPhase = PhoneOfflineStorageMigrationPhase.COPYING,
                )
        }
    }

    @Suppress("CyclomaticComplexMethod", "LongMethod") // Legacy journals need an explicit crash-state decision table.
    private fun recoverLegacySwitch(
        journal: PhoneOfflineStorageMigrationJournal,
    ): PhoneOfflineStorageMigrationResult {
        val finalTargetRoot = File(journal.targetRootPath)
        val stagingRoot = File(journal.stagingRootPath)
        val backupRoot = File(journal.backupRootPath)
        return when {
            finalTargetRoot.isDirectory && !stagingRoot.exists() && backupRoot.isDirectory -> {
                PhoneDownloadDiagnostics.log("StorageMigration", "legacy recovery action=finish_cleanup")
                val cleanupJournal = journal.copy(phase = PhoneOfflineStorageMigrationPhase.CLEANUP)
                writeJournal(journalFile(), cleanupJournal)
                finishCleanup(cleanupJournal, allFiles(finalTargetRoot).size)
            }
            journal.phase == PhoneOfflineStorageMigrationPhase.CLEANUP &&
                finalTargetRoot.isDirectory &&
                !stagingRoot.exists() &&
                !backupRoot.exists() -> {
                PhoneDownloadDiagnostics.warn(
                    "StorageMigration",
                    "legacy recovery action=finish_cleanup_without_manifest",
                )
                finishCleanup(journal, allFiles(finalTargetRoot).size)
            }
            finalTargetRoot.isDirectory && stagingRoot.exists() && !backupRoot.exists() -> {
                PhoneDownloadDiagnostics.warn("StorageMigration", "legacy recovery action=discard_unverified_staging")
                if (!stagingRoot.deleteRecursively()) {
                    failure(
                        journal,
                        PhoneOfflineStorageMigrationError.CLEANUP_FAILED,
                        text(R.string.storage_migration_the_unverified_migration_staging_directory_could_not),
                    )
                } else {
                    failure(
                        journal,
                        PhoneOfflineStorageMigrationError.SWITCH_FAILED,
                        text(R.string.storage_migration_the_unverified_migration_was_kept_inactive_and),
                        recoveryPhase = PhoneOfflineStorageMigrationPhase.COPYING,
                    )
                }
            }
            !finalTargetRoot.exists() && backupRoot.exists() -> {
                if (!backupRoot.renameTo(finalTargetRoot)) {
                    failure(
                        journal,
                        PhoneOfflineStorageMigrationError.SWITCH_FAILED,
                        text(R.string.storage_migration_the_previous_target_directory_could_not_be),
                    )
                } else {
                    stagingRoot.deleteRecursively()
                    failure(
                        journal,
                        PhoneOfflineStorageMigrationError.SWITCH_FAILED,
                        text(R.string.storage_migration_the_migration_was_restored_safely_and_can),
                        recoveryPhase = PhoneOfflineStorageMigrationPhase.COPYING,
                    )
                }
            }
            !finalTargetRoot.exists() && !backupRoot.exists() -> {
                PhoneDownloadDiagnostics.warn("StorageMigration", "legacy recovery action=restart_copy")
                if (stagingRoot.exists() && !stagingRoot.deleteRecursively()) {
                    failure(
                        journal,
                        PhoneOfflineStorageMigrationError.CLEANUP_FAILED,
                        text(R.string.storage_migration_the_unverified_migration_staging_directory_could_not),
                    )
                } else {
                    failure(
                        journal,
                        PhoneOfflineStorageMigrationError.SWITCH_FAILED,
                        text(R.string.storage_migration_the_incomplete_migration_was_kept_inactive_and),
                        recoveryPhase = PhoneOfflineStorageMigrationPhase.COPYING,
                    )
                }
            }
            else ->
                failure(
                    journal,
                    PhoneOfflineStorageMigrationError.SWITCH_FAILED,
                    text(R.string.storage_migration_the_interrupted_storage_switch_cannot_be_verified),
                )
        }
    }

    @Suppress("ReturnCount") // Each failure preserves a distinct on-disk recovery phase.
    private fun restoreBackupForRetry(
        journal: PhoneOfflineStorageMigrationJournal,
        finalTargetRoot: File,
        stagingRoot: File,
        backupRoot: File,
    ): PhoneOfflineStorageMigrationResult.Failure {
        if (!backupRoot.renameTo(finalTargetRoot)) {
            return failure(
                journal,
                PhoneOfflineStorageMigrationError.SWITCH_FAILED,
                text(R.string.storage_migration_the_previous_target_directory_could_not_be),
            )
        }
        if (stagingRoot.exists() && !stagingRoot.deleteRecursively()) {
            return failure(
                journal,
                PhoneOfflineStorageMigrationError.CLEANUP_FAILED,
                text(R.string.storage_migration_the_invalid_migration_staging_directory_could_not),
            )
        }
        val retryJournal = journal.copy(phase = PhoneOfflineStorageMigrationPhase.COPYING)
        writeJournal(journalFile(), retryJournal)
        return PhoneOfflineStorageMigrationResult.Failure(
            PhoneOfflineStorageMigrationError.SWITCH_FAILED,
            text(R.string.storage_migration_the_incomplete_migration_was_rolled_back_safely),
        )
    }

    @Suppress("ReturnCount") // Each switch failure leaves the rollback journal actionable.
    private suspend fun promoteVerifiedStaging(
        journal: PhoneOfflineStorageMigrationJournal,
        expectedFiles: List<FileEntry>,
        onProgress: suspend (PhoneOfflineStorageMigrationProgress) -> Unit,
        contentVerified: Boolean = false,
        reusedFiles: Int = 0,
        copiedFiles: Int = expectedFiles.size,
        replacedFiles: Int = 0,
    ): PhoneOfflineStorageMigrationResult {
        val stagingRoot = File(journal.stagingRootPath)
        val finalTargetRoot = File(journal.targetRootPath)
        val backupRoot = File(journal.backupRootPath)
        if (finalTargetRoot.exists() && !backupRoot.exists() && !finalTargetRoot.renameTo(backupRoot)) {
            return failure(
                journal,
                PhoneOfflineStorageMigrationError.SWITCH_FAILED,
                text(R.string.storage_migration_the_existing_target_directory_could_not_be),
            )
        }
        if (finalTargetRoot.exists() && backupRoot.exists()) {
            return failure(
                journal,
                PhoneOfflineStorageMigrationError.SWITCH_FAILED,
                text(R.string.storage_migration_the_existing_target_directory_could_not_be_2),
            )
        }
        if (!stagingRoot.renameTo(finalTargetRoot)) {
            if (backupRoot.exists() && !finalTargetRoot.exists()) backupRoot.renameTo(finalTargetRoot)
            return failure(
                journal,
                PhoneOfflineStorageMigrationError.SWITCH_FAILED,
                text(R.string.storage_migration_the_verified_glancemap_directory_could_not_be),
            )
        }
        if (!adoptFromBackup(finalTargetRoot, backupRoot, expectedFiles)) {
            // Every original file is still in the backup or the new tree; recovery finishes the adoption.
            return failure(
                journal,
                PhoneOfflineStorageMigrationError.SWITCH_FAILED,
                text(R.string.storage_migration_the_verified_glancemap_directory_could_not_be),
            )
        }
        val cleanupJournal = journal.copy(phase = PhoneOfflineStorageMigrationPhase.CLEANUP)
        writeJournal(journalFile(), cleanupJournal)
        onProgress(
            PhoneOfflineStorageMigrationProgress(
                phase = PhoneOfflineStorageMigrationPhase.CLEANUP,
                source = journal.source,
                target = journal.target,
                copiedFiles = expectedFiles.size,
                totalFiles = expectedFiles.size,
                requiredSpaceBytes = 0L,
                availableSpaceBytes = finalTargetRoot.parentFile?.let(availableSpace) ?: 0L,
            ),
        )
        return finishCleanup(
            journal = cleanupJournal,
            movedFiles = expectedFiles.size,
            reusedFiles = reusedFiles,
            copiedFiles = copiedFiles,
            replacedFiles = replacedFiles,
            expectedFiles = expectedFiles,
            contentVerified = contentVerified,
        )
    }

    /** Completes a switch interrupted while unchanged files were moving from the backup into place. */
    private fun finishAdoption(
        journal: PhoneOfflineStorageMigrationJournal,
        expectedFiles: List<FileEntry>,
    ): PhoneOfflineStorageMigrationResult {
        val finalTargetRoot = File(journal.targetRootPath)
        if (!adoptFromBackup(finalTargetRoot, File(journal.backupRootPath), expectedFiles) ||
            !matchesRoot(finalTargetRoot, expectedFiles)
        ) {
            // Keep the switching phase: the backup must never be re-scanned as source data or deleted here.
            return failure(
                journal,
                PhoneOfflineStorageMigrationError.SWITCH_FAILED,
                text(R.string.storage_migration_the_verified_glancemap_directory_could_not_be),
                recoveryPhase = PhoneOfflineStorageMigrationPhase.SWITCHING,
            )
        }
        val cleanupJournal = journal.copy(phase = PhoneOfflineStorageMigrationPhase.CLEANUP)
        writeJournal(journalFile(), cleanupJournal)
        return finishCleanup(cleanupJournal, expectedFiles.size, expectedFiles = expectedFiles)
    }

    private fun sourceRoot(journal: PhoneOfflineStorageMigrationJournal): File = File(journal.sourceRootPath)

    private fun journalFile(): File = fixedJournalFile ?: checkNotNull(storage).migrationJournalFile()

    private fun setActiveLocation(target: PhoneOfflineStorageLocation) {
        storage?.setLocation(fixedTargetLocation ?: target)
    }

    @Suppress("ReturnCount") // Cleanup failures must preserve the exact retry state.
    private fun finishCleanup(
        journal: PhoneOfflineStorageMigrationJournal,
        movedFiles: Int,
        reusedFiles: Int = 0,
        copiedFiles: Int = movedFiles,
        replacedFiles: Int = 0,
        expectedFiles: List<FileEntry>? = null,
        contentVerified: Boolean = false,
    ): PhoneOfflineStorageMigrationResult {
        val finalTargetRoot = File(journal.targetRootPath)
        val finalTreeValid =
            when {
                expectedFiles == null -> true
                // Same-volume renames keep content, so a tree hashed earlier in this run needs only its layout checked.
                contentVerified -> matchesRootLayout(finalTargetRoot, expectedFiles)
                else -> matchesRoot(finalTargetRoot, expectedFiles)
            }
        if (!finalTreeValid) {
            return failure(
                journal,
                PhoneOfflineStorageMigrationError.VERIFY_FAILED,
                text(R.string.storage_migration_the_active_glancemap_directory_did_not_pass),
                recoveryPhase = PhoneOfflineStorageMigrationPhase.CLEANUP,
            )
        }
        setActiveLocation(journal.target)
        if (!deleteManagedData(sourceRoot(journal)) || !deleteMigrationBackup(File(journal.backupRootPath))) {
            return failure(
                journal,
                PhoneOfflineStorageMigrationError.CLEANUP_FAILED,
                text(R.string.storage_migration_the_new_storage_is_active_but_the),
            )
        }
        if (journal.manifestPath != null && !deleteMigrationManifest(File(journal.manifestPath))) {
            return failure(
                journal,
                PhoneOfflineStorageMigrationError.CLEANUP_FAILED,
                text(R.string.storage_migration_the_migration_manifest_could_not_be_removed),
            )
        }
        journalFile().delete()
        return PhoneOfflineStorageMigrationResult.Success(
            source = journal.source,
            target = journal.target,
            movedFiles = movedFiles,
            reusedFiles = reusedFiles,
            copiedFiles = copiedFiles,
            replacedFiles = replacedFiles,
        )
    }

    private fun failure(
        journal: PhoneOfflineStorageMigrationJournal,
        error: PhoneOfflineStorageMigrationError,
        message: String,
        recoveryPhase: PhoneOfflineStorageMigrationPhase? = null,
    ): PhoneOfflineStorageMigrationResult.Failure {
        val phase =
            recoveryPhase
                ?: when (error) {
                    PhoneOfflineStorageMigrationError.CLEANUP_FAILED -> PhoneOfflineStorageMigrationPhase.CLEANUP
                    PhoneOfflineStorageMigrationError.VERIFY_FAILED ->
                        if (journal.phase == PhoneOfflineStorageMigrationPhase.COPYING) {
                            PhoneOfflineStorageMigrationPhase.COPYING
                        } else {
                            PhoneOfflineStorageMigrationPhase.VERIFYING
                        }
                    PhoneOfflineStorageMigrationError.SWITCH_FAILED -> PhoneOfflineStorageMigrationPhase.SWITCHING
                    else ->
                        when (journal.phase) {
                            PhoneOfflineStorageMigrationPhase.SWITCHING -> PhoneOfflineStorageMigrationPhase.SWITCHING
                            PhoneOfflineStorageMigrationPhase.CLEANUP -> PhoneOfflineStorageMigrationPhase.CLEANUP
                            else -> PhoneOfflineStorageMigrationPhase.COPYING
                        }
                }
        writeJournal(
            journalFile(),
            journal.copy(phase = phase),
        )
        return PhoneOfflineStorageMigrationResult.Failure(error, message)
    }

    @Suppress("TooManyFunctions") // Journal, hash, copy, and cleanup helpers are one transaction boundary.
    private companion object {
        fun managedFiles(
            root: File,
            hashCache: MutableMap<String, String> = mutableMapOf(),
            checkActive: () -> Unit = {},
        ): List<PhoneOfflineStorageFile> =
            migrationDirectoryNames
                .asSequence()
                .map { name -> File(root, name) }
                .flatMap { directory -> directory.walkTopDown().filter(File::isFile) }
                .map { file ->
                    PhoneOfflineStorageFile(
                        relativePath = file.relativeTo(root).invariantSeparatorsPath,
                        file = file,
                        sizeBytes = file.length(),
                        sha256 =
                            hashCache.getOrPut(file.absolutePath) { hashPhoneOfflineStorageFile(file, checkActive) },
                    )
                }.sortedBy(PhoneOfflineStorageFile::relativePath)
                .toList()

        fun allFiles(
            root: File,
            hashCache: MutableMap<String, String> = mutableMapOf(),
            checkActive: () -> Unit = {},
        ): List<FileEntry> =
            if (!root.exists()) {
                emptyList()
            } else {
                root
                    .walkTopDown()
                    .filter(File::isFile)
                    .map { file ->
                        FileEntry(
                            relativePath = file.relativeTo(root).invariantSeparatorsPath,
                            sizeBytes = file.length(),
                            sha256 =
                                hashCache.getOrPut(file.absolutePath) {
                                    hashPhoneOfflineStorageFile(file, checkActive)
                                },
                        )
                    }.sortedBy(FileEntry::relativePath)
                    .toList()
            }

        fun matches(
            file: File,
            expected: FileEntry,
            checkActive: () -> Unit = {},
        ): Boolean =
            file.isFile &&
                file.length() == expected.sizeBytes &&
                runCatching { hashPhoneOfflineStorageFile(file, checkActive) == expected.sha256 }
                    .onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }
                    .getOrDefault(false)

        fun matchesRoot(
            root: File,
            expected: List<FileEntry>,
            checkActive: () -> Unit = {},
        ): Boolean = root.isDirectory && allFiles(root, checkActive = checkActive) == expected

        /** The tree holds exactly the manifest's paths, each with its recorded size. */
        fun matchesRootLayout(
            root: File,
            expected: List<FileEntry>,
        ): Boolean =
            root.isDirectory &&
                root
                    .walkTopDown()
                    .filter(File::isFile)
                    .map { file -> file.relativeTo(root).invariantSeparatorsPath to file.length() }
                    .sortedBy { (path, _) -> path }
                    .toList() ==
                expected.map { entry -> entry.relativePath to entry.sizeBytes }.sortedBy { (path, _) -> path }

        fun pruneStaging(
            root: File,
            expected: List<FileEntry>,
        ): Boolean {
            if (!root.exists()) return true
            val expectedPaths = expected.mapTo(hashSetOf(), FileEntry::relativePath)
            return root
                .walkTopDown()
                .filter(File::isFile)
                .toList()
                .filterNot { file -> file.relativeTo(root).invariantSeparatorsPath in expectedPaths }
                .all(File::delete)
        }

        /** Staging is ready when it holds the whole copy plan and nothing outside the manifest. */
        fun stagingHoldsCopyPlan(
            staged: List<FileEntry>,
            copyEntries: List<FileEntry>,
            expectedFiles: List<FileEntry>,
        ): Boolean {
            val expected = expectedFiles.toHashSet()
            val stagedSet = staged.toHashSet()
            return staged.all { entry -> entry in expected } && copyEntries.all { entry -> entry in stagedSet }
        }

        /** Every manifest file is either staged or still present, unchanged, in [adoptionRoot]. */
        @Suppress("ReturnCount") // Keeps the existing early exits unchanged.
        fun stagingCanBePromoted(
            stagingRoot: File,
            adoptionRoot: File,
            expectedFiles: List<FileEntry>,
        ): Boolean {
            if (!stagingRoot.isDirectory) return false
            val staged = allFiles(stagingRoot)
            val expected = expectedFiles.toHashSet()
            if (!staged.all { entry -> entry in expected }) return false
            val stagedPaths = staged.mapTo(hashSetOf(), FileEntry::relativePath)
            return expectedFiles
                .filterNot { entry -> entry.relativePath in stagedPaths }
                .all { entry -> matches(File(adoptionRoot, entry.relativePath), entry) }
        }

        /**
         * Moves manifest files missing from the promoted tree out of the old target's backup. Both
         * trees are on the same volume, so each move is a rename and keeps the content hashed earlier.
         */
        fun adoptFromBackup(
            finalTargetRoot: File,
            backupRoot: File,
            expectedFiles: List<FileEntry>,
        ): Boolean =
            expectedFiles.all { entry ->
                val destination = File(finalTargetRoot, entry.relativePath)
                val original = File(backupRoot, entry.relativePath)
                when {
                    destination.isFile -> true
                    !original.isFile || original.length() != entry.sizeBytes -> false
                    else -> {
                        destination.parentFile?.mkdirs()
                        original.renameTo(destination)
                    }
                }
            }

        fun writeBytes(
            bytes: ByteArray,
            target: File,
        ) {
            target.parentFile?.mkdirs()
            val temporary = File(target.parentFile, ".${target.name}.part")
            FileOutputStream(temporary).use { output -> output.write(bytes) }
            if (target.exists()) target.delete()
            check(temporary.renameTo(target)) { "Could not promote ${target.name}." }
        }

        fun sha256(bytes: ByteArray): String =
            MessageDigest
                .getInstance("SHA-256")
                .digest(bytes)
                .joinToString("") { byte -> "%02x".format(byte) }

        fun deleteManagedData(root: File): Boolean =
            migrationDirectoryNames.all { name ->
                val directory = File(root, name)
                !directory.exists() || directory.deleteRecursively()
            }

        fun deleteMigrationBackup(root: File): Boolean = !root.exists() || root.deleteRecursively()

        fun deleteMigrationManifest(file: File): Boolean = !file.exists() || file.delete()

        fun writeManifest(
            file: File,
            entries: List<FileEntry>,
        ) {
            file.parentFile?.mkdirs()
            val temporary = File(file.parentFile, "${file.name}.tmp")
            val properties =
                Properties().apply {
                    setProperty("count", entries.size.toString())
                    entries.forEachIndexed { index, entry ->
                        setProperty("entry.$index.path", entry.relativePath)
                        setProperty("entry.$index.size", entry.sizeBytes.toString())
                        setProperty("entry.$index.sha256", entry.sha256)
                    }
                }
            FileOutputStream(temporary).use { output ->
                properties.store(output, "GlanceMap storage migration manifest")
            }
            if (file.exists()) file.delete()
            check(temporary.renameTo(file)) { "Could not persist the storage migration manifest." }
        }

        fun readManifest(file: File): List<FileEntry>? =
            runCatching {
                if (!file.isFile) return@runCatching null
                val properties = Properties()
                file.inputStream().use(properties::load)
                val count = properties.getProperty("count")?.toIntOrNull() ?: return@runCatching null
                if (count < 0) return@runCatching null
                (0 until count)
                    .map { index ->
                        FileEntry(
                            relativePath = requireNotNull(properties.getProperty("entry.$index.path")),
                            sizeBytes = requireNotNull(properties.getProperty("entry.$index.size")).toLong(),
                            sha256 = requireNotNull(properties.getProperty("entry.$index.sha256")),
                        )
                    }.sortedBy(FileEntry::relativePath)
            }.getOrNull()

        fun writeJournal(
            file: File,
            journal: PhoneOfflineStorageMigrationJournal,
        ) {
            file.parentFile?.mkdirs()
            val temporary = File(file.parentFile, "${file.name}.tmp")
            val properties =
                Properties().apply {
                    setProperty("source", journal.source.name)
                    setProperty("target", journal.target.name)
                    setProperty("sourceRoot", journal.sourceRootPath)
                    setProperty("targetRoot", journal.targetRootPath)
                    setProperty("stagingRoot", journal.stagingRootPath)
                    setProperty("backupRoot", journal.backupRootPath)
                    setProperty("phase", journal.phase.name)
                    journal.manifestPath?.let { path -> setProperty("manifestPath", path) }
                }
            FileOutputStream(temporary).use { output -> properties.store(output, "GlanceMap storage migration") }
            if (file.exists()) file.delete()
            check(temporary.renameTo(file)) { "Could not persist the storage migration journal." }
        }

        fun readJournal(file: File): PhoneOfflineStorageMigrationJournal? =
            runCatching {
                if (!file.isFile) return@runCatching null
                val properties = Properties()
                file.inputStream().use(properties::load)
                PhoneOfflineStorageMigrationJournal(
                    source = PhoneOfflineStorageLocation.valueOf(properties.getProperty("source")),
                    target = PhoneOfflineStorageLocation.valueOf(properties.getProperty("target")),
                    sourceRootPath = properties.getProperty("sourceRoot"),
                    targetRootPath = properties.getProperty("targetRoot"),
                    stagingRootPath = properties.getProperty("stagingRoot"),
                    backupRootPath = properties.getProperty("backupRoot"),
                    phase = PhoneOfflineStorageMigrationPhase.valueOf(properties.getProperty("phase")),
                    manifestPath = properties.getProperty("manifestPath"),
                )
            }.getOrNull()

        @Suppress("LongMethod") // Reconciliation must be assembled in one deterministic relative-path pass.
        private fun reconcileFiles(
            sourceFiles: List<PhoneOfflineStorageFile>,
            targetFiles: List<FileEntry>,
            targetRoot: File,
            reconciler: PhoneOfflineStorageReconciler,
        ): ReconciliationSummary {
            val sourceByPath = sourceFiles.associateBy(PhoneOfflineStorageFile::relativePath)
            val targetByPath =
                targetFiles.associate { entry ->
                    entry.relativePath to
                        PhoneOfflineStorageFile(
                            relativePath = entry.relativePath,
                            file = File(targetRoot, entry.relativePath),
                            sizeBytes = entry.sizeBytes,
                            sha256 = entry.sha256,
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
            val reconciled = mutableListOf<ReconciledFile>()
            (sourceByPath.keys + targetByPath.keys)
                .sorted()
                .filterNot { path ->
                    phoneOfflineStorageAssetKind(path) == PhoneOfflineStorageAssetKind.ROUTING_PARTIAL &&
                        routingFinalPathForPartial(path) in validRoutingFinalPaths
                }.forEach { path ->
                    val source = sourceByPath[path]
                    val target = targetByPath[path]
                    val result = reconciler.reconcile(source, target)
                    PhoneDownloadDiagnostics.log(
                        "StorageMigration",
                        "decision=${result.decision.name.lowercase()} " +
                            "preserveSourceConflict=${result.preserveSourceConflict} file=$path",
                    )
                    reconciled +=
                        ReconciledFile(
                            entry =
                                FileEntry(
                                    result.selected.relativePath,
                                    result.selected.sizeBytes,
                                    result.selected.sha256,
                                ),
                            source = result.selected,
                            decision = result.decision,
                        )
                    if (result.preserveSourceConflict && source != null) {
                        reconciled +=
                            ReconciledFile(
                                entry =
                                    FileEntry(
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
            return ReconciliationSummary(
                files = reconciled.sortedBy { file -> file.entry.relativePath },
                reusedFiles =
                    reconciled.count { file ->
                        file.decision in
                            setOf(
                                PhoneOfflineStorageReconciliationDecision.KEEP_TARGET_ONLY,
                                PhoneOfflineStorageReconciliationDecision.REUSE_TARGET_IDENTICAL,
                                PhoneOfflineStorageReconciliationDecision.KEEP_TARGET_VALID,
                                PhoneOfflineStorageReconciliationDecision.KEEP_TARGET_INVALID,
                                PhoneOfflineStorageReconciliationDecision.KEEP_LARGER_ROUTING_PARTIAL,
                                PhoneOfflineStorageReconciliationDecision.PRESERVE_TARGET_CONFLICT,
                            )
                    },
                copiedFiles =
                    reconciled.count { file ->
                        file.decision in
                            setOf(
                                PhoneOfflineStorageReconciliationDecision.COPY_SOURCE,
                                PhoneOfflineStorageReconciliationDecision.REPLACE_INVALID_TARGET,
                            )
                    },
                replacedFiles =
                    reconciled.count { file ->
                        file.decision == PhoneOfflineStorageReconciliationDecision.REPLACE_INVALID_TARGET
                    },
            )
        }

        private fun routingFinalPathForPartial(path: String): String? =
            when {
                path.endsWith(".rd5.tmp", ignoreCase = true) -> path.removeSuffix(".tmp")
                path.endsWith(".rd5.import.part", ignoreCase = true) -> path.removeSuffix(".import.part")
                else -> null
            }

        private val migrationDirectoryNames =
            PHONE_OFFLINE_MANAGED_DIRECTORY_NAMES + PHONE_OFFLINE_MIGRATION_CONFLICT_DIRECTORY_NAME

        private data class ReconciledFile(
            val entry: FileEntry,
            val source: PhoneOfflineStorageFile?,
            val bytes: ByteArray? = null,
            val decision: PhoneOfflineStorageReconciliationDecision,
        ) {
            init {
                require(source != null || bytes != null)
            }
        }

        private data class ReconciliationSummary(
            val files: List<ReconciledFile>,
            val reusedFiles: Int,
            val copiedFiles: Int,
            val replacedFiles: Int,
        )
    }
}
